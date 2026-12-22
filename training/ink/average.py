"""Interpolate two checkpoints of the same training run after ONNX export."""
import argparse, onnx, numpy as np
from onnx import numpy_helper as nh
def average(a,b,weight,out):
    if not 0 <= weight <= 1: raise ValueError('weight outside [0,1]')
    x,y=onnx.load(a),onnx.load(b)
    if x.graph.node != y.graph.node: raise ValueError('different computation graphs')
    params={t.name:t for t in y.graph.initializer}
    for t in x.graph.initializer:
        u=params.pop(t.name)
        s,r=nh.to_array(t),nh.to_array(u)
        if s.shape!=r.shape or s.dtype!=r.dtype:raise ValueError(t.name)
        if np.issubdtype(s.dtype,np.floating):
            t.CopyFrom(nh.from_array(((1-weight)*s+weight*r).astype(s.dtype),t.name))
        elif not np.array_equal(s,r):raise ValueError(t.name)
    if params:raise ValueError('extra parameters')
    onnx.checker.check_model(x)
    onnx.save(x,out)
if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('first');p.add_argument('second');p.add_argument('weight',type=float);p.add_argument('out')
    args=p.parse_args()
    average(args.first,args.second,args.weight,args.out)
