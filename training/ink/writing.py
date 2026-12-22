"""Line OCR experiment with bidirectional context and a visual skip branch.

This model is independent from the compact model. It has a new seed, optimizer
and run directory. The input/output interface is identical after ONNX export.
"""
import cv2, numpy as np
import torch
from torch import nn
from inknet import SYMBOLS, INDEX, block, Context
from examples import Lines as TextLines, COMMON, FONTS, fit_h, trim, render, lettercase
from pen import stroke, PATHS

class InkNet(nn.Module):
    def __init__(self,width=128):
        super().__init__()
        self.stem=nn.Sequential(
            block(1,20,3,(2,2)),
            block(20,32,3,(2,1)),
            block(32,48,3,(2,2)),
            block(48,64,3,(2,1)),
            block(64,width,(2,3),1,(0,1)),
            Context(width,1),Context(width,2),nn.Dropout2d(.10))
        self.rec=nn.LSTM(width,width,batch_first=True,bidirectional=True)
        self.head=nn.Sequential(nn.Dropout(.10),nn.Linear(width*3,len(SYMBOLS)))
    def forward(self,x):
        z=self.stem(x).squeeze(2).transpose(1,2).contiguous()
        r,_=self.rec(z)
        return self.head(torch.cat((z,2.0*r),dim=-1))

# Short generic study phrases; no transcribed user examples or pseudo labels.
SCHOOL="""задача|задачи|повторение|перевести|словарь|диалог|новые слова|придумать|ответы на вопросы|пересказ|выразительно|в тетради|разобрать|домашняя|упражнения|работа над ошибками|до конца|до слов|по выбору|подготовка|работа по теме|источники|прочесть|выучить слова|подчеркнуть|образец|доделать работу|читательский дневник|описание|таблица|доказать|номера|листок|сочинение|закончить|стихотворение|график|формулы|приготовить|решать|проверить|тетрадь|проект|вопрос|определения|сообщение|переписать|дневник|подготовиться|к пятнице|на вторник|к четвергу|на следующем уроке|на понедельник|на среду|к среде|на завтра|домашнее|словарный диктант|по учебнику|конспект|повторить все|в учебнике|план текста|раздел|карта|письменно|устно|история|экзамен|работа|параграфы|исправить|новая тема|термины|прочитать текст|на дом|по желанию|правила|научиться|повторить теорию|ответить письменно|(устно)|(письменно)|(правило)|(чтение)|(прочитать)|(решить)|(ответить)|(наизусть)""".split('|')
LATIN="""what|where|your|write|his|her|family|house|they|there|like|time|my|about|their|was|she|has|has got|is|it|you|yourself|book|read|how|this|do|does|a|an|name|english|story|word|new|text|questions|question|number|verb|grammar|and|under|to|he|we|yes|no|learn|translate|unit|workbook|example|today|lesson|tell|are|can|answer|exercise|page|words|sentences|school|week|for|home|mother|past|simple|present|my friend|notebook|student|project|evening|be|in|out|teacher|test|speaking|vocabulary|topic|the|of|second|green|red|long|look|rules|summer|play|sport|when|who|whose|health|people|help|make|use|up|with|on|music|or|listen|give|short|day|have|fun|please|why|animals|by|nature|homework|friends|from|birthday|good|weekend|go|get|complete|say|because|can|think|did|many|words|newspaper|monday|tuesday|wednesday|thursday|friday|saturday|sunday""".split('|')

class Lines(TextLines):
    def __init__(self,split,seed):
        super().__init__(split,seed)
        self.split=split
        self.normal=[i for i in self.valid if self.words.items[i][2].isalpha() and
                     len(self.words.items[i][2])>=3]
        self.markers=['у','с','р','т','з','стр','стр.','д','упр','с.','№','§','у.']
    def mixed(self,text,idx):
        r=self.r
        thick=r.randint(2,7)
        slant=r.uniform(-.16,.22)
        scale=r.uniform(.76,1.08)
        pen=int(r.random()<.08)
        canvas=[];x=1
        i=0
        while i<len(text):
            c=text[i];i+=1
            base=35
            if c==' ':
                x+=r.randint(5,13);continue
            if c.isdigit():
                p=r.random()
                if p<.44:v=stroke(c,r,thick,scale,slant)
                elif p<.76:v=self.digits.get(c,r,r.choice([1,1,2,2,3]))
                else:v=render(idx,c,pen)
                target=r.randint(20,28)
                if c=='0' and r.random()<.2:target=r.randint(13,20)
            elif c in ',.:-/()!?':
                target={'.':3,',':7,':':15,'-':3}.get(c,r.randint(18,30))
                if c in PATHS and r.random()<.65:v=stroke(c,r,thick,scale,slant)
                else:v=render(idx,c,pen)
                if c=='-':base=25
                elif c==',':base=39
            elif c in PATHS and r.random()<.4:
                v=stroke(c,r,thick,scale,slant)
                if c in 'ур':target=r.randint(27,39);base=r.randint(41,49)
                else:target=r.randint(16,25)
            else:
                start=i-1
                while i<len(text) and text[i].isalpha():i+=1
                word=text[start:i]
                v=render(idx,lettercase(word,r.random()),pen)
                target=r.randint(18,26)
                if any(c in word for c in 'урдфgjyp'):base+=5;target+=4
            v=fit_h(v,target)
            if v.shape[1]>310:v=cv2.resize(v,(310,target))
            y=max(0,min(52-target,base-target+r.randint(-2,2)))
            canvas.append((x,y,v))
            x+=v.shape[1]+r.randint(0,4)
        img=np.zeros((52,x+2),np.uint8)
        for x,y,v in canvas:img[y:y+v.shape[0],x:x+v.shape[1]]=v
        return trim(img)
    def numbers(self):
        r=self.r
        a=r.randint(1,r.choice((9,35,69,250)))
        b=r.randint(1,r.choice((12,60,220)))
        c=r.randint(1,88)
        group=r.choice([str(a),str(a),f'{a},{b}',f'{a}, {a+1}',f'{a},{b},{c}',f'{a}-{a+r.randint(1,8)}'])
        p=r.choice(('стр.','с.','с','стр','стр. ','с. ','стр.'))
        u=r.choice(('у','у.','упр.','у ','упр. ','№','№ '))
        head=r.choice(('р.т. ','р.т ','р т ','уч. ','д/з ','д/з: ','тетрадь, ','','учебник ','',''))
        body=r.choice((u+group,group,p+group,u+str(a)+', '+p+str(b),
                       p+str(b)+' '+u+str(a),u+group+' '+p+str(c),'§ '+group,
                       'рис. №'+str(b),'§'+str(a)+' п.'+str(c),f'{a}, {b}'))
        if r.random()<.18:body+=r.choice(('!','.',' (устно)',' (чтение)',' (решить)',' (письменно)'))
        if r.random()<.24:return body
        return head+body
    def sample(self,width,mode='mix',level=2):
        # Same validation generator as the smaller network, in the same order.
        if self.split!='train' or mode!='mix':return super().sample(width,mode,level)
        r=self.r
        budget=min(28,width//9)
        idx=r.randrange(len(FONTS))
        prob=r.random()
        if prob<.50:
            ids=self.short if level==0 else (self.normal if r.random()<.6 else self.valid)
            i=r.choice(ids)
            s,v=self.words.item(i)
            if level>=2 and width>=160 and r.random()<.26:
                s2,im=self.words.item(r.choice(self.short))
                if len(s)+1+len(s2)<=budget:
                    s+=' '+s2;v=np.concatenate([v,np.zeros((26,r.randint(5,15)),np.uint8),im],axis=1)
            if r.random()<.14 and not (set(s)-set(SYMBOLS[1:])):
                v=self.rendered(s,idx,0)
        elif prob<.79:
            s=self.numbers()
            if len(s)>budget:s=self.number(width<145)
            s=s[:budget].strip()
            k=r.random()
            if k<.58:v=self.mixed(s,idx)
            elif k<.8:v=self.number_crop(s,idx)
            else:v=self.rendered(s,idx,int(r.random()<.08))
        else:
            if prob<.86:s=r.choice(SCHOOL)
            elif prob<.945:
                s=' '.join(r.choices(LATIN,k=r.choice((1,1,2,2,3,4))))
            else:s=r.choice(COMMON)
            s=s[:budget].strip()
            v=self.rendered(s,idx,int(r.random()<.08))
        if not s or set(s)-set(INDEX):raise ValueError('unsupported label')
        if level>=2 and r.random()<.28:
            sy=r.uniform(.50,.90)
            v=cv2.resize(v,(max(3,int(v.shape[1]*sy)),max(4,int(v.shape[0]*sy))),interpolation=cv2.INTER_AREA)
        if level>=2 and r.random()<.09:
            v=v.copy()
            x=r.randrange(v.shape[1]);q=x+r.randint(1,max(2,v.shape[1]//8))
            v[:,x:q]=(v[:,x:q]*r.uniform(.12,.58)).astype(np.uint8)
        return s,self.augment(s,v,width,level)
