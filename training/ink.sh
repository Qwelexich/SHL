#!/usr/bin/env bash
# Requires the local Python training environment described in ink/README.md.
set -euo pipefail
cd "$(dirname "$0")/ink"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1 OPENBLAS_NUM_THREADS=1
compute(){ python3 ../laptop.py python3 -u "$@"; }
stage=${1:-all}
case "$stage" in
  data|text|compact|numbers|glyphs|export|all) ;;
  *) echo "Use data, text, compact, numbers, glyphs, export or all"; exit 2;;
esac
if [[ $stage == all || $stage == data ]];then
    bash fetch.sh images
    bash digits.sh
    bash fonts.sh
    (cd fonts && sha256sum --check ../fonts.sha256)
    compute crop.py val train test
fi
if [[ $stage == compact ]];then
    compute learn.py --name doska-ink --steps 20000 --device "${DEVICE:-cpu}" "${@:2}"
elif [[ $stage == all || $stage == text ]];then
    compute learn.py --context --name doska-context --seed 316599 --channels 128 --batch 40 --steps 32000 --device "${DEVICE:-cpu}" "${@:2}"
fi
if [[ $stage == all || $stage == numbers ]];then
    compute learn.py --name doska-refs --reference --channels 80 --steps 12000 --seed 87213 --device "${DEVICE:-cpu}" "${@:2}"
fi
if [[ $stage == all || $stage == glyphs ]];then
    compute glyph_learn.py --name doska-glyph --steps 5400 --batch 96 --seed 32639 "${@:2}"
fi
if [[ $stage == all || $stage == export ]];then
    dest=../models/ocr
    compute export.py runs/doska-context-best.pt "$dest" --context --test
    compute verify.py "$dest/ink.onnx" test
    compute export.py runs/doska-refs-best.pt "$dest" --reference --test
    compute glyph_export.py runs/doska-glyph-best.pt "$dest" --test
    compute letter_model.py "$dest/letters.txt"
fi
