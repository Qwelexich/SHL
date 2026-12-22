"""Add short homework templates and noisy *training-only* snippets. No teacher model."""
from data import digest,norm,CATEGORIES
from pathlib import Path
import collections,json,random,re
p=Path('data')
rng=random.Random(9386)
lookalike=dict(zip('аеоурсхквнтзбч','aeoypcxkвht364'))
lookalike.update(dict(zip('aeoypcxk', 'аеоурсхк')))
def noise(t):
    chars=list(t)
    for _ in range(max(1,round(len(t)/20))):
        i=rng.randrange(len(chars));c=chars[i].lower()
        if c in lookalike and rng.random()<.77:chars[i]=lookalike[c]
        elif i>0 and rng.random()<.2:chars[i],chars[i-1]=chars[i-1],chars[i]
        elif c.isalpha():chars[i]=''
    return ''.join(chars)
def template(s):
    a,b=rng.randrange(1,89),rng.randrange(1,26)
    return rng.choice([f'Д/з: {s} стр. {a}',f'§ {b}. {s}',f'№ {a} {s}',f'На завтра: {s}',
                       f'Повторить {s} с. {a}',f'{s} упр. {b}',f'Р. т. {s} стр. {a} упр. {b}',
                       f'{s} (письменно)',f'{s} к пятнице, стр. {a}',f'Задание {a}. {s}'])
ids={};groups=json.load(open(p/'group_index.json'))
for g,(part,lessons) in groups.items():
    for lesson in lessons:
        assert ids.setdefault(lesson,part)==part
seen=set();pool=[]
counter=collections.Counter()
with open(p/'all.tsv','w') as f:
    for line in open(p/'real.tsv'):
        part,group,k,label,s=line.rstrip('\n').split('\t')
        assert groups[group][0]==part
        key=digest(norm(s));assert key not in seen;seen.add(key)
        f.write(line)
        if part=='train' and k in ('title','topic','question') and 6<=len(s)<=110:
            pool.append((group,int(label),k,s))
    def add(g,k,y,s):
        s=' '.join(s.split());key=digest(norm(s))
        if not s or key in seen:return
        seen.add(key);counter[k]+=1
        print('train',g,k,y,s,sep='\t',file=f)
    for group,y,k,s in pool:
        if k!='question' or rng.random()<.35:
            add(group,'noise',y,template(noise(s)))
    for i,line in enumerate(open('subject/seeds.txt')):
        label,*topics=line.strip().split('|')
        assert i==int(label)
        for t in topics:
            add('manual','seed',i,t)
            for _ in range(10 if i!=19 else 18):
                add('manual','seed',i,template(t if rng.random()<.62 else noise(t)))
    assert i==len(CATEGORIES)-1
    for _ in range(340):
        a,b=rng.randint(1,230),rng.randint(2,89)
        add('manual','short',19,rng.choice([f'Р. Т. упр {a}, cтр {b}',f'§ {a}, № {b}',f'{a}, {b}',f'с. {a}–{a+1}',f'№ {a}, {b}']))
print('additional train only',counter,'total unique',len(seen),'lesson IDs',len(ids))
