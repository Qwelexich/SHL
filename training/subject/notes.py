from data import digest,norm,CATEGORIES
keys=set()
for line in open('data/all.tsv'):
   keys.add(digest(norm(line.strip().split('\t',4)[-1])))
with open('data/notes.tsv','w') as f:
    for i,line in enumerate(open('subject/notes.txt')):
        y,*notes=line.strip().split('|')
        assert int(y)==i
        for note in notes:
            key=digest(norm(note))
            if key in keys:raise ValueError('duplicate: '+note)
            keys.add(key)
            print('eval','hand','independent' if i<19 else 'control',i,note,sep='\t',file=f)
    assert i==len(CATEGORIES)-1
