#!/usr/bin/env bash
# Run from any path. Does not read existing weights during training.
set -euo pipefail
model=${2:-}
if [[ -n "$model" && "$model" != /* ]]; then model="$PWD/$model"; fi
cd "$(dirname "$0")"
app=../app/src/main/java/ru/doska
mkdir -p data models bin work
export OPENBLAS_NUM_THREADS=1
run_local(){ python3 laptop.py "$@"; }
compile_java(){
    javac -J-XX:ActiveProcessorCount=1 -encoding utf8 -d bin subject/*.java "$app"/{SchoolFeatures,SubjectNet,Suggestion,Parser}.java
}
if [[ ${1:-} == predict ]]; then
    compile_java
    exec java -XX:ActiveProcessorCount=1 -Xmx192m -cp bin ru.doska.Eval "${model:-../app/src/main/assets/subject.dsk}"
fi
case "${1:-train}" in
  train|compact|both|test) ;;
  *) echo "Use train, compact, both, test or predict" >&2; exit 2;;
esac
compile_java
if [[ ${1:-train} != test ]]; then
    if [[ ! -s data/raw.jsonl.gz ]]; then
        curl -fLsS --retry 4 -C - 'https://huggingface.co/datasets/its5Q/resh-edu/resolve/8e33ca032d167849647a048e6259ef21397e9a6c/raw.jsonl.gz' -o data/raw.jsonl.gz.part
        echo '739a9f2c9e981391b9841c2b0ddefda9047c6c8d4be85ddb901c3ed256198a80  data/raw.jsonl.gz.part' | sha256sum --check
        mv data/raw.jsonl.gz.part data/raw.jsonl.gz
    fi
    for cmd in count prepare train check pack; do
        flags=()
        if [[ $cmd == train ]]; then flags=(-ffast-math); fi
        run_local g++ -std=c++17 -Wall -march=native -O3 "${flags[@]}" "subject/$cmd.cpp" -o "bin/$cmd"
    done
    run_local python3 subject/data.py |tee work/data.log
    run_local python3 subject/augment.py |tee work/augment.log
    run_local python3 subject/notes.py
    run_local java -XX:ActiveProcessorCount=2 -Xmx640m -cp bin ru.doska.Encode data/all.tsv data/all.bin
    run_local bin/count data/all.bin data/all.counts
    train_subject(){
        local name="$1" size="$2" hidden="$3"
        run_local bin/prepare data/all.counts data/all.bin "data/$name.csr" "$size"
        run_local bin/check "data/$name.csr"
        run_local bin/train "data/$name.csr" "models/$name" "$hidden" 2 0.1 0.007 1.2 0.004 0.25 0.55 1 1 1.5 | tee "work/$name.log"
        run_local bin/pack "models/$name.f32" "models/$name.dsk" 4
        run_local java -XX:ActiveProcessorCount=1 -Xmx224m -cp bin ru.doska.Eval "models/$name.dsk" data/all.tsv val "models/$name.qval.tsv"
        python3 subject/report.py "models/$name.qval.tsv" "models/$name.val.tsv" verbose | tee "work/$name.val.log"
    }
    if [[ ${1:-train} != train ]]; then train_subject compact 80000 128; fi
    if [[ ${1:-train} != compact ]]; then train_subject full 1953104 768; fi
fi
for name in compact full;do
    [[ -s "models/$name.dsk" ]] || continue
    for part in test eval; do
        if [[ $part == test ]]; then input=all; n=14158; else input=notes; n=126; fi
        run_local java -XX:ActiveProcessorCount=1 -Xmx224m -cp bin ru.doska.Compare "models/$name.dsk" "data/$input.tsv" "$part" "models/$name.$part.tsv" "$n" | tee "work/$name.$part.log"
        python3 subject/report.py "models/$name.$part.tsv" |tee "work/$name.$part.metrics"
    done
done
