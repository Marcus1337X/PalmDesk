#!/usr/bin/env bash
set -euo pipefail
ndk="${ANDROID_NDK_HOME:?}"
mkdir -p native
if [[ ! -d native/fr ]]; then
  git clone --branch 3.34.2 --depth 1 https://github.com/FreeRDP/FreeRDP.git native/fr
fi
test "$(git -C native/fr rev-parse HEAD)" = f7bb5b712d625c4213db35ec2b3d2688cf971ff7
for patch in "$PWD"/patches/*.patch; do
  if ! git -C native/fr apply --reverse --check "$patch" 2>/dev/null; then
    git -C native/fr apply "$patch"
  fi
done
sed -i 's/make -j SHLIB/make -j4 SHLIB/g' native/fr/client/Android/cmake/ExternalOpenSSL.cmake
opts=native/fr/client/Android/cmake/ExternalFreeRDP.cmake
if ! grep -q WITH_RDPEUDP "$opts"; then
  sed -i '/^set(FREERDP_EXTRA_CMAKE_ARGS/a\    -DWITH_RDPEUDP:BOOL=ON' "$opts"
fi
cmake -S native/fr/client/Android/Studio/freeRDPCore/src/main/cpp -B native/out \
  --toolchain "$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release -GNinja \
  -DWITH_OPENH264=OFF -DWITH_FFMPEG=OFF -DWITH_WEBP=OFF -DWITH_JPEG=OFF \
  -DWITH_PNG=OFF -DWITH_OPUS=OFF -DWITH_CJSON=OFF
cmake --build native/out --parallel 4
dst=app/src/main/jniLibs/arm64-v8a
mkdir -p "$dst"
find native/out -name 'libfreerdp-android.so' -exec cp {} "$dst/" \;
find native -path '*/arm64-v8a/lib/*.so' -maxdepth 16 -exec cp {} "$dst/" \;
cp "$ndk"/toolchains/llvm/prebuilt/*/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so "$dst/"
ls -l "$dst"
test -f "$dst/libfreerdp3.so"
