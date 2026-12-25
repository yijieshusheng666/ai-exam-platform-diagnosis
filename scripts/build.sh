#!/usr/bin/env bash
# 一键构建：前端打包 → 复制到后端静态资源 → 后端打包为可执行 jar
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FRONTEND="$ROOT/frontend"
BACKEND="$ROOT/backend"
STATIC="$BACKEND/src/main/resources/static"

echo "==> 1/3 构建前端"
cd "$FRONTEND"
npm install --no-audit --no-fund
npm run build

echo "==> 2/3 复制前端产物到后端静态资源目录"
rm -rf "$STATIC"
mkdir -p "$STATIC"
cp -r "$FRONTEND/dist/." "$STATIC/"

echo "==> 3/3 打包后端"
cd "$BACKEND"
mvn -B clean package

echo
echo "构建完成：$BACKEND/target/ai-exam-platform-1.0.0.jar"
echo "启动：java -jar target/ai-exam-platform-1.0.0.jar"
echo "访问：http://localhost:8080/"
