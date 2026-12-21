#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ECJ_JAR:?Set ECJ_JAR to Eclipse compiler 3.37.0 jar}"
mkdir -p build/test-classes
java -jar "$ECJ_JAR" -8 -proc:none -encoding UTF-8 -d build/test-classes src/me/kamrandev/rangelab/{Core,BleProbe,AudioProbe,AdaptivePolicy,RangeSummary}.java tests/Checks.java $(find tests/doubles -name '*.java' | sort)
java -cp build/test-classes me.kamrandev.rangelab.Checks build/chime.pcm
python3 - <<'PY'
import wave
from pathlib import Path
pcm=Path('build/chime.pcm').read_bytes()
assert len(pcm)==192000
with wave.open('build/RangeLab-2min.wav','wb') as f:
 f.setnchannels(1);f.setsampwidth(2);f.setframerate(24000);f.writeframes(pcm*30)
with wave.open('build/RangeLab-2min.wav','rb') as f:
 assert f.getnframes()==2880000 and f.getframerate()==24000
print('Two-minute original audio file verified.')
PY
