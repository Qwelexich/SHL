"""Resh lessons -> examples; deterministic grouping, deduplication and leakage checks."""
import collections, gzip, hashlib, html, json, os, random, re, sys, unicodedata
from pathlib import Path
CATEGORIES=['Математика','Алгебра','Геометрия','Русский язык','Литература','Английский язык','Физика','Химия','Биология','История','География','Обществознание','Информатика','Окружающий мир','Музыка','ИЗО','Технология','Физкультура','Немецкий язык','Другое']
LABELS={s:i for i,s in enumerate(CATEGORIES)}
LABELS.update({'Физическая культура':17,'Изобразительное искусство':15,'Алгебра и начала математического анализа':1,
               'Литературное чтение':4,'Технология (мальчики)':16,'Технология (девочки)':16,
               'Право':11,'Экономика':11,'Россия в мире':9})
VERIFIED='739a9f2c9e981391b9841c2b0ddefda9047c6c8d4be85ddb901c3ed256198a80'
def digest(s):
    return hashlib.blake2b(s.encode('utf8'),digest_size=12).hexdigest()
def norm(s):
    return re.sub(r'[^а-яa-z0-9ёäöüß]+',' ',s.lower().replace('ё','е')).strip()
tags=re.compile(r'<[^>]*>')
linebreak=re.compile(r'</(?:p|li|h\d|div|tr)>|<br\s*/?>',re.I)
spaces=re.compile(r'\s+')
chapter=re.compile(r'^(?:(?:урок|тема|занятие|упражнение|задание)\s*(?:№\s*)?\d+(?:[.\s–\-/]+\d+)?\s*[.\s№:–\-)]*|тема урока[: ]+|\d{1,2}[).]\s+)',re.I)
bad=re.compile(r'http[s]?[:/]|@|www\.|\.ru\b|\d{9}|\b(автор[аы]?|учитель|издательств[оа]|разработчик|электронн[ыо]\w* ресурс|[а-я]+фгос|методическ\w+ рекомендац|список литератур|планируемые результат|на данном уроке|на этом уроке|результаты обучения|цели и задачи урока|в конце урока|цель урока|урок №|тип урока|тему урока|основная литература|библиограф\w+|перечень вопросов)\b',re.I)
subnames=re.compile(r'\b(?:'+ '|'.join(map(re.escape,sorted(LABELS,key=len,reverse=True)))+r')\b',re.I)
def clean(s,blocks=False):
    if not isinstance(s,str): return ''
    # Strip embedded graphics and formatting, keeping paragraph boundaries.
    if len(s)>50000:s=re.sub(r'<(?:img|svg|image)\b[^>]*>', ' ', s,flags=re.I)
    if blocks:s=linebreak.sub('\n',s)
    s=html.unescape(tags.sub(' ',s)).replace('\xad','').replace('\u200b','').replace('\u0301','')
    return unicodedata.normalize('NFC',s)
def tidy(s):
    s=chapter.sub('',spaces.sub(' ',s).strip()).strip(' «»–-:;')
    return re.sub(r' +([,.;?!:])',r'\1',s).strip()
def allowed(s):
    return 4<=len(s)<=225 and not bad.search(s) and not re.search('[a-zA-Z0-9+/]{35,}',s) and sum(x.isalpha() for x in s)>=4 and not subnames.search(s)
def fragments(s):
    for line in clean(s,True).splitlines():
        if len(line)>2000:continue
        for sent in re.split(r'(?<=[.!?;])\s+(?=[А-ЯЁA-Z0-9])',line):
            s1=tidy(sent)
            if len(s1)<10 or bad.search(s1):continue
            if len(s1)<=185:yield s1
            else:
                words=s1.split()
                for k in range(0,len(words),18):
                    yield ' '.join(words[k:k+18])
def lesson(d):
    t=tidy(clean(d['title']))
    yield 'title',t
    for ex in d.get('excercises',[]):
        if not isinstance(ex,dict):continue
        title=tidy(clean(ex.get('title')))
        question=tidy(clean(ex.get('question')))
        text=tidy(clean(ex.get('text')))
        yield 'topic',title
        yield 'question',question
        if text and len(text)>12: yield 'question',text[:200].rsplit(' ',1)[0] if len(text)>200 else text
    yield from (('excerpt',s) for s in fragments(d.get('summary')))
def main():
    source=Path('data/raw.jsonl.gz')
    assert hashlib.file_digest(source.open('rb'),'sha256').hexdigest()==VERIFIED
    path=Path('data')
    groups=collections.defaultdict(list);docs={}
    for line in gzip.open(source,'rt',encoding='utf8'):
        d=json.loads(line)
        if d['subject'] not in LABELS:continue
        y=LABELS[d['subject']]
        title=norm(tidy(clean(d['title'])))
        group=digest(str(y)+' '+title)
        if group not in docs: groups[y].append(group)
        docs.setdefault(group,[]).append(str(d['id']))
    splits={}
    for y,ls in sorted(groups.items()):
        ls=sorted(ls)
        for i,k in enumerate(ls):
            splits[k]='test' if i%10==0 else 'val' if i%10==1 else 'train'
    seen={}; banned=set();r=random.Random(741)
    count=0
    for line in gzip.open(source,'rt',encoding='utf8'):
        d=json.loads(line)
        if d['subject'] not in LABELS:continue
        y=LABELS[d['subject']]
        group=digest(str(y)+' '+norm(tidy(clean(d['title']))))
        partition=splits[group]
        exs=[];short=[]
        for kind,s in lesson(d):
            if not allowed(s):continue
            if kind=='excerpt':exs.append((kind,s))
            else:short.append((kind,s))
        r.shuffle(exs)
        for kind,s in short+exs[:90]:
            key=digest(norm(s))
            if key in seen:
                if seen[key][3]!=y:banned.add(key)
                continue
            seen[key]=(partition,group,kind,y,s)
        count+=1
    print('lessons',count,'groups',len(splits),'unique',len(seen),'conflicts',len(banned))
    with (path/'group_index.json').open('w') as f:json.dump({k:[splits[k],ids] for k,ids in docs.items()},f)
    with (path/'real.tsv').open('w') as f:
        cnt=collections.Counter();kinds=collections.Counter()
        for key,row in seen.items():
            if key in banned:continue
            part,g,k,y,s=row
            if part!='train' and k=='excerpt' and int(key[:4],16)%4:continue
            cnt[(y,part)]+=1;kinds[(part,k)]+=1
            print(part,g,k,y,s,sep='\t',file=f)
    for i,c in enumerate(CATEGORIES):print(c,*[cnt[(i,p)] for p in ['train','val','test']])
    print(kinds)
    assert not (set(k for k in splits if splits[k]=='test')&set(k for k in splits if splits[k]=='train'))
if __name__=='__main__':main()
