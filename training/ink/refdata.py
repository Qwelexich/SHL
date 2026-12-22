"""Homework-reference reading. Every numeral is labeled, unrelated words become '?'.
A fresh, independent network reads common textbook/page and exercise notation.
"""
import cv2,numpy as np,random
import torch
from torch import nn
from inknet import InkNet as General
from examples import Lines as TextLines,FONTS,COMMON,render,fit_h,trim
from pen import stroke,PATHS
SYMBOLS='_0123456789,-wupnbdritg?'
INDEX={c:i for i,c in enumerate(SYMBOLS)}
class InkNet(General):
    def __init__(self,width=80):
        super().__init__(width)
        self.cnn[-1]=nn.Conv2d(width,len(SYMBOLS),1)
def greedy(seq):
    old=0;chars=[]
    for i in seq:
        if i>0 and i!=old:chars.append(SYMBOLS[i])
        old=i
    return ''.join(chars)
MARKS={
    'w':['р.т.','р.т','РТ','Р.Т.','р т','Р. Т.','P.T.','Рт'],
    'u':['у','у.','у','у','У','У.','упр','упр.','Упр.','y','ex.','упр.'],
    'p':['с.','с','стр','стр.','стр.','стр','c.','С.','Стр.','стр.','стр','cтр'],
    'n':['№','№','N','№','No.'],
    'b':['уч.','уч','Уч.','учебн.','учебник'],
    'd':['д/з','Д/з','Д/З','д.з.','Д.З.','д.з','ДЗ','дз'],
    'r':['рис.','рис','Рис.','рис.','Рис'],
    'i':['тетрадь','Тетрадь','Тетр.','тетр.','в тетради'],
    't':['(чтение)','чтение','читать','(читать)','Чтение'],
    'g':['§','§','п.','§','§'],
}
class Lines(TextLines):
    def __init__(self,split,seed):
        super().__init__(split,seed)
        self.lone={}
        for i,(_,w,s) in enumerate(self.words.items):
            if s in ('у','с','р','т','з','д','стр.','стр','№','§','с.','упр.') or (len(s)==1 and s.isdigit()):
                self.lone.setdefault(s,[]).append(i)
    def ref(self,level,mode,width):
        r=self.r
        def num():return str(r.randint(1,r.choice((9,18,32,55,110,220,380))))
        def pages():
            a=num()
            if r.random()<.19:return a+'-'+str(int(a)+r.randint(1,7))
            return a
        def group():
            n=num()
            if r.random()<.59:return n
            count=r.choice([2,2,2,3,3,4])
            if r.random()<.5:
                return ','.join(str(int(n)+k) for k in range(count))
            return ','.join([n]+[num() for i in range(count-1)])
        def homework():
            q=r.random()
            if q<.24:s=r.choice(['u','p','n','g','r',''])+group()
            elif q<.44:s=r.choice(['','d','w','b','i'])+'p'+pages()
            elif q<.72:
                s=r.choice(['','','d','w','i','b'])+r.choice(['u','u','n',''])+group()+'p'+pages()
            elif q<.88:s=r.choice(['','d','w','b'])+'p'+pages()+r.choice(['u','n'])+group()
            elif q<.96:s=r.choice(['','d','b'])+'g'+pages()+r.choice(['','n','u'])+num()
            else:s='r'+r.choice(['n',''])+group()
            if r.random()<.15:s+=r.choice(['?','?','t'])
            return s
        if mode=='words':return '?'
        if mode=='digits':return group() if r.random()<.7 else pages()
        if mode=='print':return homework()
        if level==0:
            return r.choice([num(),num(),r.choice(['u','p','n','g'])+num(),pages(),group()[:5].rstrip(','),'?'])
        if r.random()<.13:return '?'
        if r.random()<.20:return r.choice(['w','i','d','b','u','p','g','r','n',''])+num()
        if width<155:return r.choice([group(),r.choice(['u','n','p','g',''])+pages()])
        return homework()
    def unknown(self,idx):
        r=self.r
        if r.random()<.63:
            s,v=self.words.item(r.choice(self.short))
            if len(s)>=3 and s.isalpha():return v
        return render(idx,r.choice(COMMON))
    def compose(self,tokens,level):
        r=self.r
        idx=r.randrange(len(FONTS))
        penwidth=r.randint(2,7)
        slant=r.uniform(-.13,.29)
        stretch=r.uniform(.65,1.08)
        pen=int(r.random()<.12)
        hand=r.random()
        parts=[];left=1
        def add(v,size,base,spacing=0):
            nonlocal left
            scaled=fit_h(v,max(2,size))
            if scaled.shape[1]>300:scaled=cv2.resize(scaled,(300,scaled.shape[0]))
            left+=spacing
            y=max(0,min(54-size,base-size+r.randint(-2,2)))
            parts.append((left,y,scaled))
            left+=scaled.shape[1]+r.randint(0,4)
        for k,c in enumerate(tokens):
            if c.isdigit():
                kind=hand if r.random()<.63 else r.random()
                if kind<.36:
                    v=self.digits.get(c,r,r.choice([1,2,2,3,3]))
                    if v.shape[1]>v.shape[0]*1.05:v=render(idx,c)
                elif kind<.72:v=stroke(c,r,penwidth,stretch,slant)
                elif kind<.78 and len(self.lone.get(c,()))>=10:
                    _,v=self.words.item(r.choice(self.lone[c]))
                else:v=render(idx,c,pen)
                target=r.randint(22,29)
                if c=='1' and r.random()<.25:v=cv2.resize(v,(max(3,v.shape[1]//2),v.shape[0]))
                add(v,target,35)
            elif c in ',–-':
                if c==',':v=stroke(',',r,penwidth,stretch,slant);add(v,r.randint(5,10),39)
                else:add(stroke('-',r,penwidth,stretch,slant),r.randint(2,4),26)
            elif c=='?':
                add(self.unknown(idx),r.randint(20,30),36,r.randint(3,8))
            else:
                token=r.choice(MARKS[c])
                space=r.randint(3,12) if k else 0
                low=token.replace(' ','').lower()
                if low in self.lone and r.random()<.16:
                    _,v=self.words.item(r.choice(self.lone[low]))
                    add(v,r.randint(22,31),37,space)
                elif r.random()<.50 and all(t in PATHS for t in low):
                    left+=space
                    for letter in low:
                        size=r.randint(15,22)
                        base=35
                        if letter in 'ур':size=r.randint(27,39);base=r.randint(41,49)
                        if letter=='.':size=r.randint(3,5);base=36
                        add(stroke(letter,r,penwidth,stretch,slant),size,base)
                else:
                    v=render(idx,token,pen)
                    desc=c in 'upwir'
                    add(v,r.randint(23,34) if desc else r.randint(18,30),40 if desc else 35,space)
                left+=r.randint(0,7)
                if k+1<len(tokens) and tokens[k+1].isdigit() and r.random()<.09:
                    add(stroke('.',r,penwidth,stretch,slant),r.randint(3,5),36)
            if k+1<len(tokens) and c.isdigit() and tokens[k+1] in 'upnbgr' and r.random()<.50:
                add(stroke(',',r,penwidth,stretch,slant),r.randint(5,9),39)
        if r.random()<.09 and tokens!='?':add(render(idx,r.choice(['!','.'])),r.choice([5,22]),35,3)
        canvas=np.zeros((54,left+3),np.uint8)
        for x,y,v in parts:canvas[y:y+v.shape[0],x:x+v.shape[1]]=v
        return trim(canvas)
    def sample(self,width,mode='mix',level=2):
        r=self.r
        tokens=self.ref(level,mode,width)
        while len(tokens)>min(width//8,24):tokens=self.ref(level,mode,width)
        v=self.compose(tokens,level)
        if level>0 and r.random()<.52:
            sy=r.uniform(.42,.85)
            v=cv2.resize(v,(max(5,int(v.shape[1]*sy)),max(5,int(v.shape[0]*sy))),interpolation=cv2.INTER_AREA)
        if level>=2 and r.random()<.15:
            # Thin strokes with partial glare, as seen on dry-erase surfaces.
            x=r.randrange(v.shape[1]);w=r.randrange(1,max(2,v.shape[1]//5))
            v=v.copy()
            v[:,x:x+w]=(v[:,x:x+w]*r.uniform(.10,.55)).astype(np.uint8)
        return tokens,self.augment(tokens,v,width,level)
    def batch(self,count,width,mode='mix',level=2):
        a=np.zeros((count,1,32,width),np.uint8)
        targets=[];sizes=[];labels=[]
        for i in range(count):
            s,v=self.sample(width,mode,level);a[i,0]=v
            targets.extend(INDEX[c] for c in s);sizes.append(len(s));labels.append(s)
        return a,np.array(targets,np.int64),np.array(sizes,np.int64),labels
