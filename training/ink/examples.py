"""Generate line crops locally from labeled notebook words, digits and printed templates."""
from functools import lru_cache
from pathlib import Path
import cv2,gzip,math,mmap,random,struct
import numpy as np
from PIL import Image,ImageFont,ImageDraw
from inknet import SYMBOLS,INDEX
cv2.setNumThreads(1)
def trim(a,q=36):
    bbox=cv2.boundingRect((a>q).astype(np.uint8))
    x,y,w,h=bbox
    return a[y:y+h,x:x+w] if w and h else a
class Words:
    def __init__(self,name):
        with open(name+'.ink','rb') as f:self.data=mmap.mmap(f.fileno(),0,access=mmap.ACCESS_READ)
        self.items=[]
        off=0
        while off<len(self.data):
            w,n=struct.unpack_from('<HH',self.data,off);off+=4
            s=self.data[off:off+n].decode('utf-8');off+=n
            if all(c in INDEX for c in s):self.items.append((off,w,s))
            off+=26*w
        if off!=len(self.data):raise ValueError('incomplete cache')
    def item(self,index):
        off,w,s=self.items[index]
        return s,np.frombuffer(self.data,np.uint8,26*w,off).reshape(26,w)
    def __len__(self):return len(self.items)
def fit_h(a,h):
    return cv2.resize(a,(max(1,round(a.shape[1]*h/a.shape[0])),h),interpolation=cv2.INTER_AREA if h<a.shape[0] else cv2.INTER_LINEAR)
class Digits:
    def __init__(self,mode):
        path='mnist/'+('train' if mode=='train' else 't10k')
        with gzip.open(path+'-images-idx3-ubyte.gz') as f:self.digits=np.frombuffer(f.read(),np.uint8,offset=16).reshape((-1,28,28))
        with gzip.open(path+'-labels-idx1-ubyte.gz') as f:labels=np.frombuffer(f.read(),np.uint8,offset=8)
        self.ids=[np.nonzero(labels==i)[0].tolist() for i in range(10)]
        if mode!='train':
            self.ids=[a[::2] if mode=='val' else a[1::2] for a in self.ids]
    def get(self,c,rng,thickness):
        im=self.digits[rng.choice(self.ids[int(c)])]
        if thickness>1:
            thinner=cv2.erode(im,np.ones((thickness,thickness),np.uint8))
            if thinner.max()>100:im=thinner
        return trim(im)
FONTS=tuple(sorted(Path('fonts').glob('*.ttf')))
@lru_cache(maxsize=24)
def face(i):
    return ImageFont.truetype(str(FONTS[i]),44,layout_engine=ImageFont.Layout.BASIC)
@lru_cache(maxsize=18000)
def render(i,s,pen=0):
    font=face(i)
    x,y,x1,y1=font.getbbox(s)
    im=Image.new('L',(max(1,x1-x)+6,max(1,y1-y)+6))
    ImageDraw.Draw(im).text((3-x,3-y),s,font=font,fill=255,stroke_width=pen)
    return trim(np.asarray(im))
COMMON='упражнение|вопросы|задание|страница|упр|стр|параграф|домашнее задание|ответы|письменно|работа|устно|учебник|рабочая тетрадь|тетрадь|повторить|пересказать|учить|правило|подготовить|выучить|прочитать|читать|чтение|решить|записать|глава|слова|рассказ|текст|доделать|перевод|на завтра|конспект|рисунок|составить|план|таблица|решение|наизусть|рис|написать|вариант|контрольная|пятница|понедельник|вторник|среда|четверг|ответить|до|после|выписать|пример|по теме|домашняя работа|английский язык|математика|русский язык|алгебра|геометрия|музыка|физика|химия|биология|география|история|литература|обществознание|информатика|технология|изо|физкультура|окружающий мир|немецкий язык|workbook|homework|unit|exercise|page|question|text|read|learn|translate|new words|yes|no|school|english|past simple|you|have|book|write|word|is|it|does|has|make|are|there|the|this|they|my|a'.split('|')
def lettercase(s,r):
    return s.upper() if r<0.08 else s.capitalize() if r<0.28 else s
class Lines:
    def __init__(self,split,seed):
        self.words=Words(split);self.digits=Digits(split)
        self.r=random.Random(seed);self.np=np.random.default_rng(seed)
        self.short=[i for i,(_,w,s) in enumerate(self.words.items) if 1<=len(s)<=6 and w<=130]
        self.valid=[i for i,(_,w,s) in enumerate(self.words.items) if 1<=len(s)<=14 and w<=258]
    def number(self,short=False):
        r=self.r
        a=r.randint(1,r.choice([15,29,60,130,320]))
        b=a+1 if r.random()<.5 else r.randint(1,95)
        nums=r.choice([str(a),str(a),str(a),str(a),f'{a},{b}',f'{a}-{b}',f'{a},{b},{b+1}'])
        start=r.choice(['','', 'с.','стр.','у','упр.','№','§','у.','с','стр','№','§','рис.','стр.','упр.'])
        if short:return r.choice([nums[:4],start+str(a),str(a),str(a),str(b)])
        if r.random()<.46:return start+nums
        pre=r.choice(['','р.т. ','р.т. ','д/з ','тетрадь ','уч. ','д.з. ',''])
        part=r.choice([f'у{a} стр.{b}',f'упр.{a},с.{b}',f'у{a},стр.{b}',f'с.{a} ({b})',
                       f'стр.{a} №{b}',f'§{a} упр.{b}',f'№{a},{b}',f'с.{a}-{a+1}',f'упр.{a}!'])
        return pre+part
    def rendered(self,text,idx,pen):
        return fit_h(render(idx,lettercase(text,self.r.random()),pen),26)
    def number_crop(self,text,idx):
        r=self.r
        if r.random()<.30:
            return self.rendered(text,idx,1 if r.random()<.06 else 0)
        thick=r.choice([1,2,2,2,3,3])
        pen=r.choice([0,0,0,1])
        parts=[];left=1;k=0
        while k<len(text):
            c=text[k];k+=1
            if c==' ':left+=r.randint(5,12);continue
            if c.isdigit():
                digit=self.digits.get(c,r,thick)
                target=r.randint(20,26)
                width=max(5,min(23,round(digit.shape[1]*target/digit.shape[0]*r.uniform(.74,1.08))))
                v=cv2.resize(digit,(width,target))
                top=30-target+r.randint(-2,1)
            elif c in ',.:-/()!?':
                height={'.':3,',':6,':':13,'-':3}.get(c,22)
                v=fit_h(render(idx,c,pen),height)
                top=28-height-(7 if c=='-' else 0)
            else:
                start=k-1
                while k<len(text) and text[k].isalpha():k+=1
                seq=text[start:k]
                v=self.rendered(seq,idx,pen)
                target=r.randint(17,24)
                v=fit_h(v,target);top=30-target
            parts.append((left,max(0,top),v));left+=v.shape[1]+r.randint(0,3)
        canvas=np.zeros((34,left+2),np.uint8)
        for x,y,v in parts:canvas[y:y+v.shape[0],x:x+v.shape[1]]=v
        return trim(canvas)
    def sample(self,width,mode='mix',level=2):
        r=self.r
        short=width<=116 or level<1
        idx=r.randrange(len(FONTS))
        u=r.random()
        if mode=='digits' or (mode=='mix' and u<(.40 if level==0 else .30)):
            text=self.number(short)
            if len(text)>width//9:text=text[:width//9].rstrip()
            image=self.number_crop(text,idx)
        elif mode=='print' or (mode=='mix' and u<(.65 if level==0 else .52)):
            text=r.choice(COMMON)
            if r.random()<.25 and len(text)<8:text+=' '+str(r.randint(1,150))
            if r.random()<.07:text=''.join(r.choice(SYMBOLS[1:]) for i in range(r.randint(2,7))).strip()
            if not text:text='33'
            text=text[:width//9].rstrip()
            image=self.rendered(text,idx,1 if r.random()<.12 else 0)
        else:
            text,image=self.words.item(r.choice(self.short if short else self.valid))
            if level>=2 and width>=190 and len(text)<=6 and r.random()<.36:
                s2,im2=self.words.item(r.choice(self.short))
                text+=' '+s2
                image=np.concatenate([image,np.zeros((26,r.randint(6,16)),np.uint8),im2],axis=1)
        return text,self.augment(text,image,width,level)
    def augment(self,text,image,width,level):
        r=self.r
        h,w=image.shape
        height=r.uniform(21,27) if level==0 else r.uniform(18,28)
        a=height/h
        target=min(max(w*a*r.uniform(.72,1.18),len(text)*7.5),width-10)
        sx=target/w
        shift=r.uniform(-.22,.22) if level else r.uniform(-.1,.1)
        left=(width-target)*r.uniform(.08,.75)
        top=(32-height)*r.uniform(.08,.92)
        tilt=r.uniform(-3.3,3.3)/max(1,w) if level else 0.
        matrix=np.array([[sx,shift*a,left-shift*height/2],[tilt,a,top-tilt*w/2]],np.float32)
        v=cv2.warpAffine(image,matrix,(width,32),flags=cv2.INTER_LINEAR)
        if level:
            u=r.random()
            if u<.12:v=cv2.dilate(v,np.ones(r.choice([(2,1),(1,2),(2,2)]),np.uint8))
            elif u<.19:
                thin=cv2.erode(v,np.ones(r.choice([(1,2),(2,1)]),np.uint8))
                v=cv2.addWeighted(v,.34,thin,.66,0)
            if r.random()<.20:v=cv2.GaussianBlur(v,(3,3),r.uniform(.45,1.12))
            if level>1 and r.random()<.14:
                y=r.randint(0,31)
                cv2.line(v,(0,y),(width-1,y+r.randint(-5,5)),r.randint(12,85),1)
            if level>1 and r.random()<.12:
                for _ in range(r.randint(1,4)):
                    x,y=r.randrange(width),r.randrange(32)
                    cv2.circle(v,(x,y),r.randint(0,1),r.randint(32,140),-1)
            # Contrast, exposure and background variation.
            v=cv2.convertScaleAbs(v,alpha=r.uniform(.48,1.27),beta=r.uniform(-8,23))
            if r.random()<.28:
                noise=self.np.integers(0,r.randint(6,31),v.shape,dtype=np.uint8)
                v=cv2.add(noise,v)
        return v
    def batch(self,count,width,mode='mix',level=2):
        inputs=np.zeros((count,1,32,width),np.uint8)
        labels=[];lengths=[];strings=[]
        for i in range(count):
            s,v=self.sample(width,mode,level)
            inputs[i,0]=v
            labels.extend(INDEX[c] for c in s)
            lengths.append(len(s));strings.append(s)
        return inputs,np.asarray(labels,np.int64),np.asarray(lengths,np.int64),strings
