"""Measure recognition on unmodified held-out words, one crop per word, with aspect padding."""
from pathlib import Path
import cv2,numpy as np,sys,json
from examples import Words
from learn import distance
from inknet import greedy
import onnxruntime as rt
def check(path,split='val'):
    data=Words(split)
    options=rt.SessionOptions()
    options.intra_op_num_threads=1;options.inter_op_num_threads=1
    model=rt.InferenceSession(path,options,providers=['CPUExecutionProvider'])
    total=exact=err=chars=0
    bywidth=sorted(range(len(data)),key=lambda i:data.items[i][1])
    for i in range(0,len(data),32):
        batch=[data.item(j) for j in bywidth[i:i+32]]
        width=max(56,(batch[-1][1].shape[1]+23)//8*8)
        x=np.zeros((len(batch),1,32,width),np.float32)
        for k,(_,image) in enumerate(batch):x[k,0,3:29,8:8+image.shape[1]]=image/255.
        z=model.run(None,{'ink':x})[0]
        for (s,_),seq in zip(batch,z.argmax(-1)):
            text=greedy(seq)
            err+=distance(s,text);chars+=len(s);total+=1;exact+=text==s
    print(split,'crops',total,'exact',exact,round(exact/total,6),'CER',round(err/chars,6),'edits',err,'chars',chars)
if __name__=='__main__':check(*sys.argv[1:])
