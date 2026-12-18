#!/bin/bash
set -eu
cd "$(dirname "$0")"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK r27c}"
: "${LLAMA_DIR:?Set LLAMA_DIR to absolute path to llama.cpp b5046}"
for abi in arm64-v8a x86_64; do
  dir=build/native/$abi
  cmake -S app/src/main/cpp -B "$dir" -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI=$abi -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_static -DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON -DLLAMA_DIR="$LLAMA_DIR" -DCMAKE_BUILD_TYPE=Release
  cmake --build "$dir" -j3 --target doska
  out=app/src/main/jniLibs/$abi
  mkdir -p "$out"
  "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip "$dir/libdoska.so" -o "$out/libdoska.so"
done
