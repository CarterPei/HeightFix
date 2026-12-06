#!/usr/bin/env bash
# ============================================================================
#  HeightFix 一键构建脚本（合并版：单一 jar 承载正 / 反两个方向）
#
#  与旧脚本的差异：
#    * 源码树里同时含 com.hexieheightfix.* 与 com.kuayueheightfix.*，一次编译、一个 jar；
#    * 产物固定命名 HeightFix-1.0.0-alpha.jar（不再从 mod_id/version 拼）；
#    * Mixin 配置改用 neoforge.mods.toml 的 [[mixins]] 声明（NeoForge 21.1 的唯一入口），
#      打包后逐项校验：toml 声明的配置在 jar 内存在、配置里列的 mixin 类在 jar 内存在。
#
#  用法：
#    ./build.sh               # 构建
#    ./build.sh --install     # 构建并复制到测试实例的 mods 目录
#
#  可用环境变量覆盖：
#    JDK         JDK 路径（默认 /d/.minecraft/runtime/java-runtime-delta）
#    MC_DIR      .minecraft 目录（默认 /d/.minecraft）
#    INSTANCE    版本实例名（默认 1.21.1-NeoForge_TEST）
#    NEO_VER     NeoForge 版本（默认 21.1.268）
# ============================================================================
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJ"
JDK="${JDK:-/d/.minecraft/runtime/java-runtime-delta}"
MC_DIR="${MC_DIR:-/d/.minecraft}"
INSTANCE="${INSTANCE:-$MC_DIR/versions/1.21.1-NeoForge_TEST}"
NEO_VER="${NEO_VER:-21.1.268}"
NEO_LIB="$MC_DIR/libraries/net/neoforged/neoforge/$NEO_VER"
BUILD="$PROJ/build"
TOOLS="$BUILD/tools"
LIBDIR="$BUILD/libs"
OUT="$BUILD/classes"
ARTIFACT="HeightFix-1.0.0-alpha.jar"

INSTALL=0
[ "${1:-}" = "--install" ] && INSTALL=1

say() { printf '\n\033[1;36m>> %s\033[0m\n' "$*"; }
die() { printf '\n\033[1;31m!! %s\033[0m\n' "$*" >&2; exit 1; }

# ---------------------------------------------------------------- 0. 前置检查
say "Checking environment"
[ -x "$JDK/bin/javac" ] || die "JDK not found: $JDK/bin/javac (override with JDK=...)"
[ -f "$NEO_LIB/neoforge-$NEO_VER-universal.jar" ] || die "NeoForge $NEO_VER not found (override with NEO_VER=...)"
"$JDK/bin/java" -version 2>&1 | head -1
echo "Project: $PROJ"

mkdir -p "$BUILD" "$TOOLS" "$LIBDIR" "$OUT" "$BUILD/arg" "$BUILD/resources"

# ------------------------------------------------------- 1. 依赖 jar（ASCII 名）
say "Preparing dependency jars"
MODS="$INSTANCE/mods"
[ -d "$MODS" ] || die "mods directory not found: $MODS"

copy_mod() { # $1=output name $2=keyword
  local out="$LIBDIR/$1"
  [ -f "$out" ] && { echo "  exists: $1"; return; }
  local hit
  hit="$(find "$MODS" -maxdepth 1 -name "*.jar" -iname "*$2*" | head -1)"
  [ -n "$hit" ] || die "no jar in mods matching *$2*"
  cp "$hit" "$out"
  echo "  $1  <-  $(basename "$hit")"
}
copy_mod create.jar    "create-1.21.1-6"
copy_mod hexie.jar     "Hexie-1.21.1"
copy_mod kuayue.jar    "kuayue-1.0"
copy_mod kasuga_lib.jar "kasuga_lib-"
copy_mod railways.jar  "railways-0.3"

# ------------------------- 1.5 MixinExtras（NeoForge 以 jarjar 内嵌，编译期解出来）
say "Preparing MixinExtras"
MX="$LIBDIR/mixinextras.jar"
if [ -f "$MX" ]; then
  echo "  exists: mixinextras.jar"
else
  MX_ENTRY="$(unzip -Z1 "$NEO_LIB/neoforge-$NEO_VER-universal.jar" | grep -i 'jarjar/mixinextras.*\.jar$' | head -1 || true)"
  [ -n "$MX_ENTRY" ] || die "NeoForge universal jar 内未找到 mixinextras（无法使用 @WrapOperation）"
  rm -rf "$TOOLS/mx"; mkdir -p "$TOOLS/mx"
  unzip -o -q "$NEO_LIB/neoforge-$NEO_VER-universal.jar" "$MX_ENTRY" -d "$TOOLS/mx"
  cp "$TOOLS/mx/$MX_ENTRY" "$MX"
  echo "  mixinextras.jar <- $MX_ENTRY"
fi

# ---------------- 1.6 CreateMod 库（catnip: Pair / Couple，仅编译期需要）
say "Preparing CreateMod libs (catnip)"
CM="$LIBDIR/createmod.jar"
if [ -f "$CM" ]; then
  echo "  exists: createmod.jar"
else
  CM_ENTRY="$(unzip -Z1 "$LIBDIR/create.jar" | grep -i 'jarjar/ponder.*\.jar$' | head -1 || true)"
  [ -n "$CM_ENTRY" ] || die "create.jar 内未找到 jarjar/ponder（无法取得 catnip 的 Pair/Couple）"
  rm -rf "$TOOLS/cm"; mkdir -p "$TOOLS/cm"
  unzip -o -q "$LIBDIR/create.jar" "$CM_ENTRY" -d "$TOOLS/cm"
  cp "$TOOLS/cm/$CM_ENTRY" "$CM"
  echo "  createmod.jar <- $CM_ENTRY"
fi

# --------------------------------- 2. 可读名 MC jar（若不存在则现场生成一次）
MAPPED="$TOOLS/mc-remapped.jar"
if [ ! -f "$MAPPED" ]; then
  say "Generating readable-name MC jar (first run, ~30s)"
  MANIFEST_URL="https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
  version_jar="$INSTANCE/1.21.1-NeoForge_TEST.jar"
  [ -f "$version_jar" ] || die "vanilla jar not found: $version_jar"

  if [ ! -f "$TOOLS/client_mappings.txt" ]; then
    echo "  downloading official 1.21.1 mappings..."
    python3 - "$MANIFEST_URL" "$TOOLS/client_mappings.txt" <<'PY'
import json, sys, urllib.request
manifest, out = sys.argv[1], sys.argv[2]
d = json.load(urllib.request.urlopen(manifest, timeout=60))
v = next(x for x in d["versions"] if x["id"] == "1.21.1")
vd = json.load(urllib.request.urlopen(v["url"], timeout=60))
url = vd["downloads"]["client_mappings"]["url"]
urllib.request.urlretrieve(url, out)
print("  mappings saved:", out)
PY
  fi

  ARRT="$(find "$MC_DIR/libraries/net/neoforged/AutoRenamingTool" -name "*-all.jar" | sort | tail -1)"
  [ -n "$ARRT" ] || die "AutoRenamingTool not found"
  "$JDK/bin/java" -jar "$ARRT" \
      --input "$version_jar" --output "$MAPPED" \
      --map "$TOOLS/client_mappings.txt" --reverse > "$BUILD/arrt.log" 2>&1 \
    || die "remap failed, see $BUILD/arrt.log"
  echo "  generated $MAPPED"
else
  echo "  reusing $MAPPED"
fi

# ----------------------------------------------------------- 3. 生成 classpath
say "Generating classpath"
python3 - "$PROJ" "$MC_DIR" "$NEO_VER" <<'PY'
import glob, os, sys
proj, mc_dir, neo_ver = sys.argv[1], sys.argv[2], sys.argv[3]
cp = [proj + '/build/tools/mc-remapped.jar']
nb = f'{mc_dir}/libraries/net/neoforged/neoforge/{neo_ver}'
cp.append(f'{nb}/neoforge-{neo_ver}-client.jar')
cp.append(f'{nb}/neoforge-{neo_ver}-universal.jar')
for j in glob.glob(f'{mc_dir}/libraries/**/*.jar', recursive=True):
    p = j.replace('\\', '/')
    if '/net/neoforged/neoforge/' in p and f'/{neo_ver}/' not in p:
        continue
    if p not in cp:
        cp.append(p)
for j in sorted(glob.glob(f'{proj}/build/libs/*.jar')):
    p = j.replace('\\', '/')
    name = os.path.basename(p).lower()
    # 排除自身构建产物（旧版本 jar / 合并前后两个 modId 的产物），避免旧类混入 classpath
    if name.startswith('heightfix-') or name.startswith('kuayueheightfix-'):
        continue
    if p not in cp:
        cp.append(p)

lines = ['-cp', '"' + ';'.join(cp) + '"', '-d', '"' + proj + '/build/classes"']
srcs = sorted(glob.glob(f'{proj}/src/main/java/**/*.java', recursive=True))
lines += ['"' + os.path.abspath(s).replace('\\', '/') + '"' for s in srcs]
open(f'{proj}/build/arg/javac.args', 'w', encoding='utf-8').write('\n'.join(lines))
print(f'  classpath entries: {len(cp)}')
print(f'  source files: {len(srcs)}')
PY

# ------------------------------------------------------------------ 4. 编译
say "Compiling"
rm -rf "$OUT"; mkdir -p "$OUT"
"$JDK/bin/javac" -encoding UTF-8 --release 21 -nowarn @build/arg/javac.args
echo "  class files: $(find "$OUT" -name '*.class' | wc -l)"

# ------------------------------------------- 5. 资源 + 生成 mods.toml（替换占位符）
say "Processing resources and mods.toml"
rm -rf "$BUILD/resources"; mkdir -p "$BUILD/resources"
cp -r src/main/resources/. "$BUILD/resources/"

python3 - "$PROJ" "$BUILD/resources/META-INF/neoforge.mods.toml" <<'PY'
import re, sys
proj, toml_path = sys.argv[1], sys.argv[2]
props = {}
for line in open(f'{proj}/gradle.properties', encoding='utf-8'):
    line = line.strip()
    if line and not line.startswith('#') and '=' in line:
        k, v = line.split('=', 1)
        props[k.strip()] = v.strip()
text = open(toml_path, encoding='utf-8').read()
def sub(m):
    key = m.group(1)
    if key not in props:
        raise SystemExit(f'mods.toml references undefined property: {key}')
    return props[key]
text = re.sub(r'\$\{([a-zA-Z0-9_]+)\}', sub, text)
open(toml_path, 'w', encoding='utf-8', newline='\n').write(text)
left = re.findall(r'\$\{[a-zA-Z0-9_]+\}', text)
print('  placeholders replaced, remaining:', len(left))
PY

# -------------------------------------------------------------------- 6. 打包
say "Packaging"
JAR_PATH="$LIBDIR/$ARTIFACT"

# 说明：NeoForge 21.1 只从 neoforge.mods.toml 的 [[mixins]] 读 mixin 配置
# （ModFileParser.getMixinConfigs → LoadingModList.addMixinConfigs）。
# MANIFEST 的 MixinConfigs 属性在本版本不会被读取，这里保留一份仅为跨加载器兼容，
# 真正生效的是 toml —— 所以下面的校验以 toml 为准。
cat > "$BUILD/MANIFEST.MF" <<EOF
Manifest-Version: 1.0
MixinConfigs: heightfix-hexie.mixins.json,heightfix-kuayue.mixins.json

EOF

rm -f "$JAR_PATH"
"$JDK/bin/jar" --create --file "$JAR_PATH" \
    --manifest "$BUILD/MANIFEST.MF" \
    -C "$OUT" . -C "$BUILD/resources" .
echo "  output: $JAR_PATH  ($(du -h "$JAR_PATH" | cut -f1))"

# --------------------------------------------------------- 7. 打包后结构自校验
say "Verifying packaged jar"
python3 - "$JAR_PATH" <<'PY'
import json, re, sys, zipfile

jar_path = sys.argv[1]
zf = zipfile.ZipFile(jar_path)
names = zf.namelist()
problems = []

# 7.1 唯一 modId，且版本符合预期
toml = zf.read('META-INF/neoforge.mods.toml').decode('utf-8')
mod_ids = re.findall(r'^modId\s*=\s*"([^"]+)"', toml, re.M)
if mod_ids != ['heightfix']:
    problems.append(f'mods.toml 里的 modId 应只有 heightfix，实际 {mod_ids}')
if 'version="1.0.0-alpha"' not in toml.replace(' ', ''):
    problems.append('mods.toml 的 version 不是 1.0.0-alpha')

# 7.2 [[mixins]] 声明的配置必须存在，且其中列出的类必须已编译进 jar
configs = re.findall(r'^\s*config\s*=\s*"([^"]+)"', toml, re.M)
if not configs:
    problems.append('mods.toml 缺少 [[mixins]] 声明（mixin 将不会加载）')
for cfg in configs:
    if cfg not in names:
        problems.append(f'jar 内缺少 mixin 配置 {cfg}')
        continue
    data = json.loads(zf.read(cfg).decode('utf-8'))
    pkg = data['package'].replace('.', '/')
    for m in data['mixins']:
        path = f'{pkg}/{m}.class'
        if path not in names:
            problems.append(f'{cfg} 声明的 {m} 未编译进 jar（缺 {path}）')
    plugin = data.get('plugin')
    if plugin and plugin.replace('.', '/') + '.class' not in names:
        problems.append(f'{cfg} 的 plugin 类缺失: {plugin}')
    print(f'  {cfg}: {len(data["mixins"])} 个 mixin, plugin={plugin}')

# 7.3 两侧包都在、无残留旧 modId 资源
for need in ['com/hexieheightfix/HexieHeightFix.class',
             'com/kuayueheightfix/KuayueHeightFix.class']:
    if need not in names:
        problems.append(f'jar 内缺少 {need}')
stale = [n for n in names if n in ('hexieheightfix.mixins.json', 'kuayueheightfix.mixins.json')]
if stale:
    problems.append(f'存在旧 mixin 配置名: {stale}')
if problems:
    print('  FAILED:')
    for p in problems:
        print('   -', p)
    sys.exit(1)
print(f'  OK: modId=heightfix, 配置={configs}, 条目={len(names)}')
PY

if [ "$INSTALL" = "1" ]; then
  say "Installing to test instance"
  # 合并后只允许存在一个 jar：先清掉旧的单方向产物，避免重复加载
  rm -f "$MODS/heightfix-1.0.2-alpha.jar" "$MODS/kuayueheightfix-1.0.1-alpha.jar"
  cp "$JAR_PATH" "$MODS/$ARTIFACT"
  echo "  copied to $MODS/$ARTIFACT"
fi

say "Done"
