#!/usr/bin/env bash
# 编译主代码和验收测试到 out/。只用 JDK 自带的 javac，不需要 Maven，也不下载任何依赖。
set -euo pipefail
cd "$(dirname "$0")"
if ! command -v javac >/dev/null 2>&1; then
  echo "找不到 javac，请先安装 JDK 17 或更高版本" >&2
  exit 1
fi
rm -rf out
mkdir -p out
javac -encoding UTF-8 -d out src/notesqa/*.java test/notesqa/*.java
echo "编译完成：$(pwd)/out"
