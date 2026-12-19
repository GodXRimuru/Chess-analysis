#!/usr/bin/env bash
set -euo pipefail

NDK="${ANDROID_NDK_ROOT:?ANDROID_NDK_ROOT must point to the Android NDK}"
OUT="${1:-./out}"
API_LEVEL="${ANDROID_API_LEVEL:-29}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

mkdir -p "$OUT"
curl --fail --location --silent --show-error \
  https://github.com/official-stockfish/Stockfish/archive/refs/heads/master.tar.gz \
  --output "$WORK/stockfish.tar.gz"
tar -xzf "$WORK/stockfish.tar.gz" -C "$WORK"
SRC="$(find "$WORK" -mindepth 1 -maxdepth 1 -type d -name 'Stockfish-*' -print -quit)"
if [[ -z "$SRC" || ! -d "$SRC/src" ]]; then
  echo "Could not find Stockfish source in the downloaded archive." >&2
  exit 1
fi

make -C "$SRC/src" net
mapfile -t NETS < <(find "$SRC/src" -maxdepth 1 -type f -name '*.nnue' -print | sort)
if (( ${#NETS[@]} == 0 )); then
  echo "Stockfish network download produced no .nnue files." >&2
  exit 1
fi

TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
CXX="$TC/bin/aarch64-linux-android${API_LEVEL}-clang++"
STRIP="$TC/bin/llvm-strip"
if [[ ! -x "$CXX" ]]; then
  echo "Android NDK compiler not found: $CXX" >&2
  exit 1
fi

BIG="${NETS[0]}"
SMALL="${NETS[1]:-}"

# Run the UCI smoke test with a native build because CI runners cannot execute
# the arm64 Android binary directly.
make -C "$SRC/src" -j"$(nproc)" build
printf 'uci\nquit\n' | "$SRC/src/stockfish" > "$WORK/uci.log"
grep -q '^uciok$' "$WORK/uci.log"
echo "Native UCI smoke test passed."
make -C "$SRC/src" clean

ARGS=(
  build
  ARCH=armv8
  COMP=clang
  CXX="$CXX"
  STRIP="$STRIP"
  EVALFILE="$BIG"
)
if [[ -n "$SMALL" ]]; then
  ARGS+=(EVALFILE_SMALL="$SMALL")
fi
make -C "$SRC/src" -j"$(nproc)" "${ARGS[@]}"

install -m 755 "$SRC/src/stockfish" "$OUT/stockfish"
file "$OUT/stockfish"
echo "UCI smoke test: native Stockfish build reported uciok; arm64 binary is cross-compiled."
