from examples import Words
import numpy as np,onnxruntime as rt,sys,struct
options=rt.SessionOptions()
options.intra_op_num_threads=1;options.inter_op_num_threads=1
model=rt.InferenceSession(sys.argv[1],options,providers=['CPUExecutionProvider'])
for split in ['val','test']:
    data=Words(split)
    ix=sorted(range(len(data)),key=lambda i:data.items[i][1])
    with open('../work/'+split+'.bin','wb') as f:
        for i in range(0,len(ix),32):
            batch=[data.item(j) for j in ix[i:i+32]]
            width=max(56,(batch[-1][1].shape[1]+23)//8*8)
            x=np.zeros((len(batch),1,32,width),np.float32)
            for k,(_,image) in enumerate(batch):x[k,0,3:29,8:8+image.shape[1]]=image/255.
            z=model.run(None,{'ink':x})[0]
            for (s,_),seq in zip(batch,z):
                b=s.encode()
                f.write(struct.pack('>HI',len(b),seq.size)+b+seq.astype('>f4').tobytes())
