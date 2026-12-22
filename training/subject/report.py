"""Report accuracy, macro-F1 and selective classification quality for held-out rows."""
import sys
import numpy as np
from data import CATEGORIES
def read(path):
    z=np.loadtxt(path,delimiter='\t',ndmin=2)
    assert z.shape[1]==25 and np.isfinite(z).all()
    return z[:,:5].astype(int).T,z[:,5:]
def metrics(y,p):
    mat=np.bincount(y*20+p,minlength=400).reshape((20,20))
    denom=mat.sum(axis=0)+mat.sum(axis=1)
    f=np.diag(mat)*2/np.maximum(denom,1)
    return (p==y).mean(),f[mat.sum(axis=1)>0].mean(),mat
def softmax(z):
    p=np.exp(z-z.max(axis=1,keepdims=True))
    return p/p.sum(axis=1,keepdims=True)
def main():
    (idx,parts,k,y,n),z=read(sys.argv[1])
    prob=softmax(z)
    p=z.argmax(axis=1)
    correct=p==y
    confidence=prob.max(axis=1)
    margin=2*confidence-np.sort(prob,axis=1)[:,-2:].sum(axis=1)
    a,f,mat=metrics(y,p)
    print(f'n={len(y)} acc={a:.5f} macro_f1={f:.5f} mean_features={n.mean():.1f}')
    for i,kind in enumerate(['title','topic','question','excerpt','seed','short','noise','hand','control']):
        m=k==i
        if not m.any():continue
        a,f,_=metrics(y[m],p[m])
        print(f'{kind} n={m.sum()} acc={a:.5f} macro_f1={f:.5f}')
    for v in (.35,.4,.45,.5,.55,.60,.65,.70,.75,.80,.85,.90):
        m=(confidence>=v)&(p!=19)&(n>0)&(margin>=.15)
        if m.any():print(f'cut={v:.2f} coverage={m.mean():.4f} precision={correct[m].mean():.4f} correct={correct[m].sum()}/{m.sum()}')
    if len(sys.argv)>2:
        (_,_,_,y2,_),z2=read(sys.argv[2])
        assert (y==y2).all() and z.shape==z2.shape
        print(f'agreement={(p==z2.argmax(axis=1)).mean():.6f} mean_difference={np.abs(z-z2).mean():.6f}')
    if len(sys.argv)>3:
        for i,row in enumerate(mat):
            if row.sum()==0:continue
            bad=row.copy();bad[i]=0
            print(f'{CATEGORIES[i]} {row[i]}/{row.sum()} {CATEGORIES[bad.argmax()]} {bad.max()}')
if __name__=='__main__':main()
