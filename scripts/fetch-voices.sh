#!/bin/sh
# Fetches the offline voices and speech engine Voice mode needs (about 250 MB after shrinking, not kept in git):
#   - sherpa-onnx 1.12.23 AAR (2.x dropped the built-in espeak pronunciation these voices need) (Apache-2.0): the on-device speech engine
#   - Piper neural voices (MIT), via sherpa-onnx's converted copies for English and Hindi, and converted here for Telugu:
#       en  female Amy, male Ryan        hi  female Priyamvada, male Pratham        te  female Padmavathi, male Venkatesh
#   - espeak-ng data (GPL-3.0 data files used for pronunciation)
# Needs curl, tar and Docker (Telugu voices are converted with a small Python image). Safe to re-run.
set -e
cd "$(dirname "$0")/.."
A=app/src/main/assets/voices; C=voice-cache; B=https://github.com/k2-fsa/sherpa-onnx/releases/download
mkdir -p app/libs "$A" "$C"
[ -f app/libs/sherpa-onnx-1.12.23.aar ] || curl -fL -o app/libs/sherpa-onnx-1.12.23.aar $B/v1.12.23/sherpa-onnx-1.12.23.aar
get() { # <sherpa archive name> <voice dir> <onnx file inside>
  [ -f "$A/$2/model.onnx" ] && return
  [ -d "$C/$1" ] || { curl -fL -o "$C/$1.tar.bz2" $B/tts-models/$1.tar.bz2; tar -xjf "$C/$1.tar.bz2" -C "$C"; }
  mkdir -p "$A/$2"; cp "$C/$1/$3" "$A/$2/model.onnx"; cp "$C/$1/tokens.txt" "$A/$2/tokens.txt"
  [ -d "$A/espeak-ng-data" ] || cp -r "$C/$1/espeak-ng-data" "$A/espeak-ng-data"
}
get vits-piper-en_US-amy-medium en-f en_US-amy-medium.onnx
get vits-piper-en_US-ryan-medium en-m en_US-ryan-medium.onnx
get vits-piper-hi_IN-priyamvada-medium hi-f hi_IN-priyamvada-medium.onnx
get vits-piper-hi_IN-pratham-medium hi-m hi_IN-pratham-medium.onnx
H=https://huggingface.co/rhasspy/piper-voices/resolve/main/te/te_IN
for v in padmavathi:te-f venkatesh:te-m; do
  name=${v%%:*}; dir=${v##*:}
  [ -f "$A/$dir/model.onnx" ] && continue
  mkdir -p "$C/te-$name" "$A/$dir"
  curl -fL -o "$C/te-$name/m.onnx" $H/$name/medium/te_IN-$name-medium.onnx
  curl -fL -o "$C/te-$name/m.onnx.json" $H/$name/medium/te_IN-$name-medium.onnx.json
  MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd):/w" -w /w python:3.11-slim sh -c \
    "pip install -q onnx && python scripts/convert_piper.py $C/te-$name/m.onnx $A/$dir"
done
# Halve every voice: float16 weights, cast back to float32 on load (scripts/shrink_voice.py). Already-shrunk files are skipped.
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd):/w" -w /w python:3.11-slim sh -c \
  "pip install -q onnx numpy && for d in en-f en-m hi-f hi-m te-f te-m; do python scripts/shrink_voice.py $A/\$d/model.onnx; done"
echo "Voices ready in $A"
