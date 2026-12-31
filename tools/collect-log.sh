#!/usr/bin/env bash
# 收集 HeightFix 相关的实验日志：./tools/collect-log.sh [实例日志目录]
# 默认读取 D:/.minecraft/versions/1.21.1-NeoForge_TEST/logs/latest.log
set -uo pipefail

LOG_DIR="${1:-/d/.minecraft/versions/1.21.1-NeoForge_TEST/logs}"
LOG="$LOG_DIR/latest.log"
[ -f "$LOG" ] || { echo "找不到 $LOG" >&2; exit 1; }

echo "===== 日志：$LOG ($(wc -l < "$LOG") 行) ====="

echo
echo "===== 1. 桥接/反向模块注入 ====="
grep -n -E "HeightFix/Bridge|HeightFix/Reverse\] Mixin" "$LOG" | head -40

echo
echo "===== 2. 桥接运行时判定（首次命中才打印） ====="
grep -n -E "HeightFix/Bridge\] (材质表|轨面高度|转向架|轨面高度已由)" "$LOG" | head -20

echo
echo "===== 3. Hexie 运动层失败 / 约束失败 ====="
grep -n -E "ConstraintFailure|will retry geometry update|route must be rebound|No route|not allowed" "$LOG" | head -20

echo
echo "===== 4. 迁移相关 ====="
grep -n -E "TrainRelocation|relocate|迁移|ShadowRealm|no shadow train" "$LOG" | head -20

echo
echo "===== 5. 时刻表 / 自动驾驶链路（1.2.2+） ====="
grep -n -E "HeightFix/Diag\] (时刻表|路线预览|规划|导航启动|观察输入|自动路线)" "$LOG" | tail -60

echo
echo "===== 6. 任何 Mixin 错误 / 崩溃 ====="
grep -n -E "Mixin apply failed|MixinApplyError|MixinTransformerError|Exception in thread|FATAL" "$LOG" | head -20

echo
echo "===== 7. HeightFix 配置生效值 ====="
grep -n -E "HeightFix/Reverse\] (参数|桥接)" "$LOG" | head -10

echo
echo "（以上为摘要；需要完整上下文请直接发 latest.log）"
