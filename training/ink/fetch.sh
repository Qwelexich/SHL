#!/bin/bash
set -euo pipefail
url=https://huggingface.co/datasets/ai-forever/school_notebooks_RU/resolve/a10cd26104f054dc116a9dbc4a29c34b494eb9ae
file(){
 if [ ! -e "$1" ];then
    curl -fL --speed-limit 1024 --speed-time 140 --connect-timeout 30 --retry 5 -sS -C - "$url/$1" -o "$1.part"
    echo "$2  $1.part" | sha256sum --check
    mv "$1.part" "$1"
 else echo "$2  $1" | sha256sum --check; fi
}
file annotations_val.json 58906cc9cdad2514597a20ec9dfb2ff9663f14e65f67f7c2af6b8706ccd398e7
file annotations_train.json 9436135b4fed7ee05e04d4ae32b9edfb46dd75fae7d022726ac23d1bf42aeee6
file annotations_test.json 5f79f099af410328ce563a424faac3c69170fcd42f89d9d0c65f02a3ffc46018
if [ "${1:-}" = 'images' ]; then
 file images.zip 1c9158f66c9d26412d1e1118dd3bc2d1f9eac1eacc3553b95567d7db65bdb9dc
fi
