"""Small single-character classifier for a second opinion on small, separated digits."""
import cv2, math, random
import numpy as np
from torch import nn
from examples import Words, Digits, FONTS, trim, render
from pen import PATHS, stroke

# '?' includes fragments, ordinary letters, punctuation and empty space.
LABELS='?0123456789устрз№§()!-,./+='
LETTER_VARIANTS={'у':'ууУyY','с':'сСcC','т':'тТТtT','р':'рРpP','з':'зЗ'}
OTHER='абвгдежийклмнпфхцчшщъыьэюяABEFGHIKLMNUVWXZabdefghijklmnosvwxz'
class GlyphNet(nn.Module):
    def __init__(self):
        super().__init__()
        def block(a,b,k=3,stride=1,pad=1):
            return nn.Sequential(nn.Conv2d(a,b,k,stride=stride,padding=pad,bias=False),
                                 nn.BatchNorm2d(b),nn.ReLU())
        self.layers=nn.Sequential(block(1,16,5,2,2),block(16,24,3,2),block(24,40),
                                  block(40,56,3,2),block(56,64),nn.Flatten(),
                                  nn.Dropout(.18),nn.Linear(64*4*4,len(LABELS)))
    def forward(self,x):return self.layers(x)

class Glyphs:
    def __init__(self,split,seed):
        self.r=random.Random(seed)
        self.np=np.random.default_rng(seed)
        self.mnist=Digits(split)
        self.words=Words(split)
        self.chars={}
        self.noise=[]
        for i,(_,w,s) in enumerate(self.words.items):
            if len(s)==1 and s in LABELS[1:] and 2<w<56:self.chars.setdefault(s,[]).append(i)
            elif (len(s)>=3 and w>38) or (len(s)==1 and s in OTHER):self.noise.append(i)
    def clean(self,c,source='mix'):
        r=self.r
        if c=='?':
            if r.random()<.54:return render(r.randrange(len(FONTS)),r.choice(OTHER),int(r.random()<.10))
            if r.random()<.08:return np.zeros((23,13),np.uint8)
            _,img=self.words.item(r.choice(self.noise))
            if img.shape[1]>29:
                w=r.randint(9,27)
                x=r.randint(0,img.shape[1]-w)
                img=img[:,x:x+w]
            return trim(img)
        if source=='mnist' or (source=='mix' and c.isdigit() and r.random()<.38):
            return self.mnist.get(c,r,1 if source=='mnist' else r.choice([1,1,1,2,2,3]))
        if c in self.chars and len(self.chars[c])>=8 and r.random()<.12:
            _,v=self.words.item(r.choice(self.chars[c]))
            return trim(v)
        if c in PATHS and r.random()<.54:
            return stroke(c,r,r.randint(2,8),r.uniform(.7,1.22),r.uniform(-.13,.25))
        letter=r.choice(LETTER_VARIANTS[c]) if c in LETTER_VARIANTS else c
        return render(r.randrange(len(FONTS)),letter,int(r.random()<.08))
    def distort(self,v,level):
        r=self.r
        h,w=v.shape
        if level>=2 and r.random()<.13 and min(w,h)>10:
            # Partial gaps from whiteboard glare or chalk that skipped a piece of a stroke.
            v=v.copy()
            if r.random()<.5:
                x=r.randrange(w);gap=r.randint(1,max(1,w//7))
                v[:,x:x+gap]=(v[:,x:x+gap]*r.uniform(0,.35)).astype(np.uint8)
            else:
                y=r.randrange(h);gap=r.randint(1,max(1,h//9))
                v[y:y+gap]=(v[y:y+gap]*r.uniform(0,.35)).astype(np.uint8)
        height=r.uniform(20,27) if level else 24.
        width=max(2,min(26,height*w/h*(r.uniform(.71,1.32) if level else 1.)))
        if level and r.random()<.27:
            width=r.uniform(12,21)
        angle=r.uniform(-.14,.14) if level else 0
        shear=r.uniform(-.18,.18) if level else 0
        dx=r.uniform(-1.7,1.7) if level else 0
        dy=r.uniform(-1.7,1.7) if level else 0
        a,b=width/w,height/h
        m=np.array([[a,(shear-angle)*b,15.5+dx-.5*(a*(w-1)+(shear-angle)*b*(h-1))],
                    [angle*a,b,15.5+dy-.5*(angle*a*(w-1)+b*(h-1))]],np.float32)
        z=cv2.warpAffine(v,m,(32,32),flags=cv2.INTER_LINEAR)
        if level:
            q=r.random()
            if q<.18:z=cv2.dilate(z,np.ones(r.choice([(2,1),(1,2),(2,2)]),np.uint8))
            elif q<.29:
                t=cv2.erode(z,np.ones(r.choice([(2,1),(1,2)]),np.uint8))
                z=cv2.addWeighted(z,.28,t,.72,0)
            if r.random()<.22:z=cv2.GaussianBlur(z,(3,3),r.uniform(.4,1.06))
            if level>=2 and r.random()<.14:
                x=r.choice((1,29))
                y=r.randint(1,29)
                cv2.line(z,(x,y),(x+r.randint(-2,2),y+r.randint(-15,15)),r.randint(66,242),r.randint(1,2))
            z=cv2.convertScaleAbs(z,alpha=r.uniform(.48,1.5),beta=r.uniform(-6,15))
            if r.random()<.12:
                z=cv2.add(z,self.np.integers(0,29,(32,32),np.uint8))
        return z
    def batch(self,count,level=2,source="mix"):
        r=self.r
        a=np.zeros((count,1,32,32),np.uint8)
        labels=np.zeros(count,np.int64)
        for i in range(count):
            u=r.random()
            if source=='mnist' or u<.55:c=r.choice(LABELS[1:11])
            elif u<.74:c=r.choice(LABELS[11:16])
            elif u<.90:c=r.choice(LABELS[16:])
            else:c='?'
            v=self.clean(c,source)
            a[i,0]=self.distort(v,level)
            labels[i]=LABELS.index(c)
        return a,labels
