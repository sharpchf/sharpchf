#!/usr/bin/env bash
# 部署到腾讯云。不改动 80 端口上已有的「RK3588 数据看板」，本系统监听 8080。
set -euo pipefail
HOST="${1:-ubuntu@101.34.89.163}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/frontend"
npm install
npm run build
cd "$ROOT/backend"
mvn -q -DskipTests package
ssh "$HOST" "mkdir -p /opt/idc/data /opt/idc/files"
scp "$ROOT/backend/target/idc-1.0.0.jar" "$HOST:/opt/idc/idc.jar"
scp "$ROOT/deploy/idc.service" "$HOST:/etc/systemd/system/idc.service"
ssh "$HOST" "systemctl daemon-reload && systemctl enable idc && systemctl restart idc"
echo "已部署。请在安全组放行 8080，浏览器访问 http://101.34.89.163:8080/"
