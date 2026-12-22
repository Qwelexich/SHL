"""Variable-width, single-channel recognizer. All modules start with random weights."""
import torch
from torch import nn
SYMBOLS='_0123456789.,-:№§/()!?+ абвгдежзийклмнопрстуфхцчшщъыьэюяabcdefghijklmnopqrstuvwxyz'
INDEX={c:i for i,c in enumerate(SYMBOLS)}
def block(a,b,k=3,stride=1,pad=1):
    return nn.Sequential(nn.Conv2d(a,b,k,stride=stride,padding=pad,bias=False),nn.BatchNorm2d(b),nn.ReLU())
class Context(nn.Module):
    def __init__(self,width,dilation):
        super().__init__()
        self.part=nn.Sequential(nn.Conv2d(width,width,(1,3),padding=(0,dilation),dilation=(1,dilation),bias=False),nn.BatchNorm2d(width))
        self.relu=nn.ReLU()
    def forward(self,x):
        return self.relu(x+self.part(x))
class InkNet(nn.Module):
    def __init__(self,width=96):
        super().__init__()
        self.cnn=nn.Sequential(
            block(1,16,3,(2,2)), # 16 x (W/2)
            block(16,24,3,(2,1)),
            block(24,40,3,(2,2)), # 4 x (W/4)
            block(40,56,3,(2,1)),
            block(56,width,(2,3),1,(0,1)), # 1 x (W/4)
            Context(width,1),Context(width,2),Context(width,1),
            nn.Dropout2d(0.1),nn.Conv2d(width,len(SYMBOLS),1))
    def forward(self,x):
        return self.cnn(x).squeeze(2).transpose(1,2)
def greedy(seq):
    old=0;chars=[]
    for i in seq:
        if i>0 and i!=old:chars.append(SYMBOLS[i])
        old=i
    return ''.join(chars).strip()
if __name__=='__main__':
    import time
    torch.set_num_threads(1)
    torch.manual_seed(785)
    for channels in [64,96]:
        model=InkNet(channels).to(memory_format=torch.channels_last)
        n=48;data=torch.rand(n,1,32,144).contiguous(memory_format=torch.channels_last)
        opt=torch.optim.AdamW(model.parameters(),lr=1e-3)
        labels=torch.randint(1,len(SYMBOLS),(n,7))
        def step():
            z=model(data).log_softmax(-1).transpose(0,1)
            loss=nn.functional.ctc_loss(z,labels,torch.full((n,),z.shape[0]),torch.full((n,),7),zero_infinity=True)
            opt.zero_grad(set_to_none=True);loss.backward();opt.step()
        for _ in range(3):step()
        start=time.monotonic()
        for _ in range(40):step()
        print('parameters',sum(x.numel() for x in model.parameters()),'examples/s',round(40*n/(time.monotonic()-start),1),flush=True)
