"""Train a compact OCR network from randomized initialization, without teacher labels."""
import argparse,hashlib,math,os,random,sys,time,json
import numpy as np
from pathlib import Path
import torch
from torch.nn import functional as F
REFERENCE='--reference' in sys.argv
CONTEXT='--context' in sys.argv
if REFERENCE and CONTEXT:raise ValueError("choose a single recognizer")
if REFERENCE:
    from refdata import InkNet,greedy,SYMBOLS,Lines
elif CONTEXT:
    from inknet import greedy,SYMBOLS
    from writing import InkNet,Lines
else:
    from inknet import InkNet,greedy,SYMBOLS
    from examples import Lines
torch.set_num_threads(1)
torch.set_num_interop_threads(1)
def distance(a,b):
    if a==b:return 0
    prev=list(range(len(b)+1))
    for i,c in enumerate(a):
        row=[i+1]
        for j,d in enumerate(b):
            row.append(min(row[-1]+1,prev[j+1]+1,prev[j]+int(c!=d)))
        prev=row
    return prev[-1]
def input_tensor(images,device):
    x=torch.from_numpy(images).to(device=device,dtype=torch.float32)
    return (x/255.).contiguous(memory_format=torch.channels_last if device=='cpu' else torch.contiguous_format)
def digest(model):
    h=hashlib.sha256()
    for key,v in model.named_parameters():
        h.update(key.encode());h.update(v.detach().cpu().contiguous().numpy().tobytes())
    return h.hexdigest()
def validation(split='val',iterations=6,count=32):
    data=Lines(split,377 if split=='val' else 907)
    for mode in ('words','digits','print'):
        batches=[]
        for i in range(iterations):
            width=[112,144,192][i%3]
            a,_,_,s=data.batch(count,width,mode,1)
            batches.append((a,s))
        yield mode,batches
@torch.inference_mode()
def measure(model,device,sets,verbose=False):
    model.eval()
    out={};errors=chars=exact=n=0
    for name,batches in sets:
        err=length=matches=total=0
        for a,s in batches:
            logits=model(input_tensor(a,device))
            preds=logits.argmax(-1).cpu().numpy()
            for truth,seq in zip(s,preds):
                pred=greedy(seq)
                err+=distance(truth,pred);length+=len(truth)
                matches+=truth==pred;total+=1
                if verbose and total<=4:print(' sample',name,repr(truth),repr(pred))
        out[name]=(round(err/length,5),round(matches/total,5))
        errors+=err;chars+=length;exact+=matches;n+=total
    model.train()
    return errors/chars,exact/n,out
def write(path,payload):
    tmp=str(path)+'.new'
    torch.save(payload,tmp)
    os.replace(tmp,path)
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--reference',action='store_true',help='Train the separate number and marker reader')
    parser.add_argument('--context',action='store_true',help='Train the CNN + bidirectional LSTM line recognizer')
    parser.add_argument('--steps',type=int,default=20000)
    parser.add_argument('--until',type=int,default=None,help='Stop at a checkpoint and continue later with --resume')
    parser.add_argument('--batch',type=int,default=48)
    parser.add_argument('--channels',type=int,default=96)
    parser.add_argument('--device',choices=['cpu','cuda'],default='cpu')
    parser.add_argument('--name',default='ink')
    parser.add_argument('--seed',type=int,default=51319)
    parser.add_argument('--resume',action='store_true')
    parser.add_argument('--check-every',type=int,default=400)
    parser.add_argument('--trial',action='store_true',help='Use procedural digits and fonts for engine testing')
    args=parser.parse_args()
    if args.batch<2 or args.steps<1 or args.check_every<=0:raise ValueError('bad settings')
    print(args,flush=True)
    device=args.device;seed=args.seed
    torch.manual_seed(seed);np.random.seed(seed);random.seed(seed)
    if device=='cuda':
        print(torch.cuda.get_device_name(0),torch.cuda.get_arch_list(),flush=True)
        torch.backends.cudnn.benchmark=False
        torch.backends.cudnn.deterministic=True
    data=Lines('val' if args.trial else 'train',seed)
    valid=list(validation(iterations=3 if args.trial else 6))
    net=InkNet(args.channels)
    with torch.no_grad():(net.head if CONTEXT else net.cnn)[-1].bias[0]=1.25
    initial=digest(net)
    print('random_init',initial,'parameters',sum(p.numel() for p in net.parameters()),'words',len(data.words),flush=True)
    net.to(device)
    if device=='cpu':net.to(memory_format=torch.channels_last)
    opt=torch.optim.AdamW(net.parameters(),lr=0.0015,weight_decay=.008)
    total=args.steps;step=0;best=1e6
    folder=Path('runs');folder.mkdir(exist_ok=True)
    path=folder/(args.name+'.pt');top=folder/(args.name+'-best.pt')
    if args.resume:
        # Resume our own interrupted run only; reject other initializations and trial snapshots.
        state=torch.load(path,map_location='cpu',weights_only=True)
        if state['initial']!=initial or state['symbols']!=SYMBOLS or state['trial']!=args.trial or state['nwords']!=len(data.words):
            raise ValueError('incompatible training run')
        net.load_state_dict(state['model']);opt.load_state_dict(state['opt'])
        step=state['step'];best=state['best']
        torch.set_rng_state(state['rng']);data.r.setstate(state['py_rng'])
        data.np.bit_generator.state=state['np_rng']
        if device=='cuda' and state.get('cuda_rng') is not None:torch.cuda.set_rng_state(state['cuda_rng'])
        print('resume from local step',step,flush=True)
    elif path.exists():raise FileExistsError('use a new run name or --resume')
    elapsed=time.monotonic();last=elapsed;laststep=step;losses=[]
    net.train()
    end=min(args.until or total,total)
    for step in range(step+1,end+1):
        level=0 if step<=600 else 1 if step<=2000 else 2
        width=data.r.choice([96,112,128] if level==0 else [112,128,144,176,208])
        if REFERENCE and level>0:
            width=data.r.choice([128,160,192,224,256])
        elif CONTEXT and level>0:
            width=data.r.choice([120,144,160,192,208,240])
        mode='mix' if not args.trial else ('digits' if step%2==0 else 'print')
        a,labels,lengths,_=data.batch(args.batch,width,mode,level)
        x=input_tensor(a,device)
        # One cycle with a long low-rate tail.
        lr=.0021*min(1.,.18+step/350.)*(.06+.94*(1.+math.cos(math.pi*max(0.,step/total-.12)/.88))/2.)
        if CONTEXT:lr*=.81
        for g in opt.param_groups:g['lr']=lr
        z=net(x).log_softmax(-1).transpose(0,1)
        # Running the dynamic program on the CPU avoids forcing equal-length targets on old GPUs.
        targets=torch.from_numpy(labels);size=torch.from_numpy(lengths)
        loss=F.ctc_loss(z.cpu(),targets,torch.full((args.batch,),z.shape[0]),size,zero_infinity=False)
        if not math.isfinite(loss.item()):raise ValueError('invalid CTC loss')
        opt.zero_grad(set_to_none=True);loss.backward()
        torch.nn.utils.clip_grad_norm_(net.parameters(),5.)
        opt.step()
        losses.append(loss.item())
        if step%50==0 or step==end:
            now=time.monotonic()
            print('step',step,'lr',round(lr,6),'loss',round(np.mean(losses).item(),4),'examples/s',round(args.batch*(step-laststep)/(now-last),1),'s',round(now-elapsed,1),flush=True)
            last=now;laststep=step;losses=[]
        check=step%args.check_every==0 or step==end
        if check:
            cer,acc,score=measure(net,device,valid,verbose=step==end)
            print('validation',step,'cer',round(cer,5),'exact',round(acc,5),score,flush=True)
            if cer<best:
                best=cer
                write(top,dict(model=net.state_dict(),initial=initial,symbols=SYMBOLS,channels=args.channels,step=step,cer=cer,trial=args.trial,context=CONTEXT))
        if check or step%200==0:
            write(path,dict(model=net.state_dict(),opt=opt.state_dict(),initial=initial,step=step,best=best,
                symbols=SYMBOLS,trial=args.trial,nwords=len(data.words),rng=torch.get_rng_state(),py_rng=data.r.getstate(),
                np_rng=data.np.bit_generator.state,cuda_rng=torch.cuda.get_rng_state() if device=='cuda' else None))
    print('final',digest(net),'best_val_cer',best,flush=True)
if __name__=='__main__':main()
