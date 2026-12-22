"""Train an independent comparison model. Only checkpoints from this run can be resumed."""
import argparse, math, sys, time
from pathlib import Path
import numpy as np
import torch
from torch.nn import functional as F
from learn import digest, input_tensor, write
from glyphs import GlyphNet, Glyphs, LABELS

def validation(split):
    d=Glyphs(split,9412 if split=='val' else 89725)
    batches=12 if split=='val' else 60
    return {src:[d.batch(128,2 if src=='mix' else 0,src) for _ in range(batches)] for src in ['mix','mnist']}

@torch.inference_mode()
def measure(model,sets):
    model.eval()
    out={}
    for key,batches in sets.items():
        total=correct=digits=hits=extra=0
        for a,b in batches:
            guess=model(input_tensor(a,'cpu')).argmax(1).numpy()
            numeric=(b>=1)&(b<=10)
            equal=guess==b
            correct+=equal.sum().item();total+=len(b)
            hits+=np.sum(numeric&equal).item();digits+=np.sum(numeric).item()
            extra+=np.sum(~numeric&(guess>=1)&(guess<=10)).item()
        out[key]={'exact':round(correct/total,6),'digits':round(hits/max(1,digits),6),
                  'false_digits':extra,'non_numeric':total-digits,'n':total}
    model.train()
    return out

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--name',default='doska-glyph')
    parser.add_argument('--steps',type=int,default=5400)
    parser.add_argument('--batch',type=int,default=96)
    parser.add_argument('--seed',type=int,default=32639)
    parser.add_argument('--resume',action='store_true')
    parser.add_argument('--until',type=int)
    args=parser.parse_args()
    if args.steps<=0 or args.batch<2:raise ValueError('bad settings')
    print(args)
    torch.manual_seed(args.seed)
    net=GlyphNet().to(memory_format=torch.channels_last)
    initial=digest(net)
    print('random_init',initial,'parameters',sum(p.numel() for p in net.parameters()),flush=True)
    opt=torch.optim.AdamW(net.parameters(),lr=.0022,weight_decay=.01)
    data=Glyphs('train',args.seed)
    valid=validation('val')
    start=0;best=-1
    out=Path('runs')
    out.mkdir(exist_ok=True)
    path=out/(args.name+'.pt');top=out/(args.name+'-best.pt')
    if args.resume:
        state=torch.load(path,map_location='cpu',weights_only=True)
        if state['labels']!=LABELS or state['initial']!=initial or state['total']!=args.steps or state['batch']!=args.batch:
            raise ValueError('incompatible training run')
        net.load_state_dict(state['model']);opt.load_state_dict(state['opt'])
        best=state['best'];start=state['step']
        torch.set_rng_state(state['rng']);data.r.setstate(state['py_rng'])
        data.np.bit_generator.state=state['np_rng']
        print('resume from local step',start)
    elif path.exists():raise FileExistsError('use --resume or a new name')
    begin=time.monotonic();last=begin;losses=[];prev=start
    end=min(args.until or args.steps,args.steps)
    for step in range(start+1,end+1):
        a,b=data.batch(args.batch,level=1 if step<=500 else 2)
        lr=.0022*min(1.,step/150)*(.05+.95*.5*(1+math.cos(math.pi*max(0.,step/args.steps-.1)/.9)))
        for g in opt.param_groups:g['lr']=lr
        logits=net(input_tensor(a,'cpu'))
        loss=F.cross_entropy(logits,torch.from_numpy(b),label_smoothing=.018)
        if not torch.isfinite(loss):raise ArithmeticError('diverged')
        opt.zero_grad(set_to_none=True);loss.backward()
        torch.nn.utils.clip_grad_norm_(net.parameters(),3.)
        opt.step()
        losses.append(loss.item())
        if step%100==0 or step==end:
            now=time.monotonic()
            print('step',step,'lr',round(lr,6),'loss',round(sum(losses)/len(losses),5),
                  'examples/s',round(args.batch*(step-prev)/(now-last),1),'s',round(now-begin,1),flush=True)
            last=now;prev=step;losses=[]
        if step%200==0 or step==end:
            scores=measure(net,valid)
            print('validation',step,scores,flush=True)
            quality=scores['mix']['exact']
            payload={'model':net.state_dict(),'step':step,'initial':initial,'labels':LABELS,
                     'best':max(quality,best),'total':args.steps,'batch':args.batch}
            if quality>best:
                best=quality;write(top,payload)
            payload.update(opt=opt.state_dict(),rng=torch.get_rng_state(),py_rng=data.r.getstate(),
                           np_rng=data.np.bit_generator.state)
            write(path,payload)
    print('final',digest(net),'best_val',best)
if __name__=='__main__':main()
