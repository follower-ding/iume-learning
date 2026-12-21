#!/usr/bin/env bash
# 跑固定验收用例。全部通过退出码 0，有失败退出码 1。
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -d out ]; then
  ./build.sh
fi
exec java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out notesqa.AcceptanceTest ../../notes
