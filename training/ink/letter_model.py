"""Fit letter transitions and word frequencies on training labels only."""
from collections import Counter
import re,sys
from examples import Words, COMMON
from writing import SCHOOL,LATIN
def main(dest):
    labels=Counter()
    for _,_,label in Words('train').items:
        labels.update(re.findall('[а-я]{2,}|[a-z]{2,}', label.lower()))
    for phrase in COMMON+SCHOOL+LATIN:
        for word in re.findall('[а-я]{2,}|[a-z]{2,}',phrase):
            labels[word]+=40
    transitions=Counter()
    for word,count in labels.items():
        w='^^'+word+'$'
        for i in range(len(w)-2):transitions[w[i:i+3]]+=count
    with open(dest,'w',encoding='utf8') as f:
        for key,n in sorted(transitions.items()):
            if n>=2:print('t',key,n,file=f)
        for word,n in sorted(labels.items()):
            if n>=3 and len(word)>=4:print('w',word,n,file=f)
if __name__=='__main__':main(sys.argv[1])
