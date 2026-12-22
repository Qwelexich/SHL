"""Export a local OCR checkpoint to ONNX; verify it at several dynamic widths."""
import sys,argparse,hashlib
from pathlib import Path
import numpy as np
import torch,onnx,onnxruntime as ort
from learn import InkNet,SYMBOLS,digest,validation,measure
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('checkpoint')
    parser.add_argument('folder')
    parser.add_argument('--reference',action='store_true')
    parser.add_argument('--context',action='store_true')
    parser.add_argument('--test',action='store_true')
    args=parser.parse_args()
    state=torch.load(args.checkpoint,weights_only=True,map_location='cpu')
    if state['trial'] or state['symbols']!=SYMBOLS or state.get('context',False)!=args.context:raise ValueError('not a compatible trained InkNet')
    model=InkNet(state['channels'])
    model.load_state_dict(state['model']);model.eval()
    if digest(model)==state['initial']:raise ValueError('untrained model')
    print('step',state['step'],'validation CER',state['cer'],'initial',state['initial'],'final',digest(model))
    if args.test:
        cer,acc,scores=measure(model,'cpu',list(validation('test',iterations=30,count=32)))
        print('held out synthetic mixes, CER and exact per group:',scores,flush=True)
        model.eval()
    folder=Path(args.folder);folder.mkdir(parents=True,exist_ok=True)
    stem='refs' if args.reference else 'ink'
    file=folder/(stem+'.onnx')
    with torch.inference_mode():
        demo=torch.zeros(1,1,32,144)
        torch.onnx.export(model,demo,str(file),input_names=['ink'],output_names=['logits'],
            opset_version=17,do_constant_folding=True,dynamic_axes={'ink':{0:'batch',3:'width'},'logits':{0:'batch',1:'time'}})
        onnx.checker.check_model(str(file))
        options=ort.SessionOptions();options.intra_op_num_threads=1;options.inter_op_num_threads=1
        sess=ort.InferenceSession(str(file),options,providers=['CPUExecutionProvider'])
        torch.manual_seed(127)
        for width in [48,96,144,240,512,768]:
            data=torch.rand(2,1,32,width)
            ref=model(data).numpy()
            result=sess.run(['logits'],{'ink':data.numpy()})[0]
            print('width',width,'error',float(np.abs(result-ref).max()),flush=True)
            np.testing.assert_allclose(ref,result,atol=.0004,rtol=.0001)
    (folder/(stem+'.txt')).write_text(SYMBOLS+'\n',encoding='utf-8')
    print(file.name,file.stat().st_size,hashlib.sha256(file.read_bytes()).hexdigest())
if __name__=='__main__':main()
