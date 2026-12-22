#!/bin/bash
set -euo pipefail
mkdir -p mnist
cd mnist
for name in train-images-idx3-ubyte train-labels-idx1-ubyte t10k-images-idx3-ubyte t10k-labels-idx1-ubyte; do
 if [ ! -s "$name.gz" ]; then
   curl -fsSL --retry 4 --connect-timeout 20 --speed-limit 1024 --speed-time 90 -C - "https://ossci-datasets.s3.amazonaws.com/mnist/$name.gz" -o "$name.gz.part"
   mv "$name.gz.part" "$name.gz"
 fi
done
md5sum -c <<'HASH'
f68b3c2dcbeaaa9fbdd348bbdeb94873  train-images-idx3-ubyte.gz
d53e105ee54ea40749a09fcbcd1e9432  train-labels-idx1-ubyte.gz
9fb629c4189551a2d022fa330f9573f3  t10k-images-idx3-ubyte.gz
ec29112dd5afa0611ce80d1b7f02629c  t10k-labels-idx1-ubyte.gz
HASH
