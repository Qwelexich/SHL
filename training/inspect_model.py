"""Read only structural metadata by default; --sha256 streams the whole file."""
import argparse,hashlib,struct
from pathlib import Path
def describe(path,with_hash):
    nbytes=path.stat().st_size
    with path.open('rb') as f:
        header=f.read(64)
        if len(header)!=64:raise ValueError('incomplete header')
        if header[:4]==b'DSN1':
            _,n,d,c=struct.unpack_from('<4I',header)
            start=16
            bits=32
            expected=start+n*12+(n+1+c)*d*4
            fmt='DSN1 (FP32)'
        elif header[:4]==b'DSK1':
            _,version,bits,n,d,c,encoder,stride,p=struct.unpack_from('<9I',header)
            if version!=1 or bits not in (4,8) or encoder!=1 or p!=16 or stride!=4+d*bits//8:
                raise ValueError('unsupported Android layout')
            start=64+(1+(1<<p))*4
            expected=start+n*12+(1+c)*d*4+n*stride
            fmt='DSK1 (Android)'
        else:raise ValueError('unknown format')
        if c!=20 or d%8 or not 8<=d<=2048 or nbytes!=expected:
            raise ValueError('size and shape mismatch')
        print(path.name,fmt)
        print(f'{n:,} features, width {d}, {c} outputs, {nbytes:,} bytes')
        print(f'parameters = ({n:,} + 1 + {c}) x {d} = {(n+1+c)*d:,}')
        if with_hash:
            f.seek(0)
            print('sha256',hashlib.file_digest(f,'sha256').hexdigest())
if __name__=='__main__':
    arg=argparse.ArgumentParser()
    arg.add_argument('paths',type=Path,nargs='+')
    arg.add_argument('--sha256',action='store_true')
    x=arg.parse_args()
    for path in x.paths:describe(path,x.sha256)
