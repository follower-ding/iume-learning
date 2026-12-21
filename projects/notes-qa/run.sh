#!/usr/bin/env bash
# 启动本机服务。用法：./run.sh [--port 端口] [--notes 目录] [--drafter offline|misleading]
# 默认端口 8765，只监听 127.0.0.1。
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -d out ]; then
  ./build.sh
fi
exec java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out notesqa.Main "$@"
