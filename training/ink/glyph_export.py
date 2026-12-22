"""Offline ONNX export and parity check of the optional glyph reader."""
import argparse,hashlib
from pathlib import Path
import numpy as np
import torch,onnx,onnxruntime as ort
from learn import digest
from glyphs import GlyphNet,LABELS
from glyph_learn import validation,measure
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('checkpoint')
    parser.add_argument('folder')
    parser.add_argument('--test',action='store_true')
    args=parser.parse_args()
    state=torch.load(args.checkpoint,weights_only=True,map_location='cpu')
    if state['labels']!=LABELS:raise ValueError('wrong labels')
    net=GlyphNet()
    net.load_state_dict(state['model']);net.eval()
    if digest(net)==state['initial']:raise ValueError('untrained model')
    print('step',state['step'],'validation exact',state['best'],'initial',state['initial'],'final',digest(net))
    if args.test:
        print('held out glyph mixes',measure(net,validation('test')),flush=True)
        net.eval()
    folder=Path(args.folder);folder.mkdir(parents=True,exist_ok=True)
    file=folder/'glyphs.onnx'
    with torch.inference_mode():
        demo=torch.zeros(1,1,32,32)
        torch.onnx.export(net,demo,str(file),input_names=['ink'],output_names=['logits'],
            opset_version=17,do_constant_folding=True,dynamic_axes={'ink':{0:'batch'},'logits':{0:'batch'}})
        onnx.checker.check_model(str(file))
        options=ort.SessionOptions();options.intra_op_num_threads=1;options.inter_op_num_threads=1
        sess=ort.InferenceSession(str(file),options,providers=['CPUExecutionProvider'])
        torch.manual_seed(126)
        for n in [1,8,32,64]:
            data=torch.rand(n,1,32,32)
            ref=net(data).numpy()
            result=sess.run(['logits'],{'ink':data.numpy()})[0]
            print('size',n,'error',float(np.abs(result-ref).max()),flush=True)
            np.testing.assert_allclose(ref,result,atol=.0004,rtol=.0001)
    (folder/'glyphs.txt').write_text(LABELS+'\n',encoding='utf-8')
    print(file.name,file.stat().st_size,hashlib.sha256(file.read_bytes()).hexdigest())
if __name__=='__main__':main()
