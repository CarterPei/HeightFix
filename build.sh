#!/usr/bin/env bash
# 用法：./build.sh [--install]
# 可覆盖：JDK / MC_DIR / INSTANCE / NEO_VER
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
cd "$PROJ"
JDK="${JDK:-/d/.minecraft/runtime/java-runtime-delta}"
MC_DIR="${MC_DIR:-/d/.minecraft}"
# 开发实例：HeightFix_Test；可用 INSTANCE=... 临时覆盖
INSTANCE="${INSTANCE:-$MC_DIR/versions/1.21.1-NeoForge_HeightFix_Test}"
NEO_VER="${NEO_VER:-21.1.268}"
NEO_LIB="$MC_DIR/libraries/net/neoforged/neoforge/$NEO_VER"
BUILD="$PROJ/build"
TOOLS="$BUILD/tools"
LIBDIR="$BUILD/libs"
OUT="$BUILD/classes"
MOD_VER="$(sed -n 's/^mod_version=//p' gradle.properties | head -1 | tr -d '\r\n')"
[ -n "$MOD_VER" ] || { echo "gradle.properties 缺少 mod_version" >&2; exit 1; }
# mod_version 写入 neoforge.mods.toml，NeoForge 只接受合法版本号；不合法会让整个游戏在 mod 加载阶段 FATAL。
# 带空格/非法字符的文件名需求放到 mod_artifact（只用于产物名）。
case "$MOD_VER" in
  ''|*[!0-9A-Za-z._-]*) echo "gradle.properties: mod_version 含非法字符（只允许字母数字 . _ -；文件名请用 mod_artifact）: $MOD_VER" >&2; exit 1 ;;
esac
MOD_ARTIFACT="$(sed -n 's/^mod_artifact=//p' gradle.properties | head -1 | tr -d '\r\n')"
[ -n "$MOD_ARTIFACT" ] || MOD_ARTIFACT="HeightFix-$MOD_VER"
ARTIFACT="$MOD_ARTIFACT.jar"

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

# 源 jar 更新时自动刷新（避免沿用旧 Hexie 版本的缓存 jar）
copy_mod() { # $1=output name $2=keyword
  local out="$LIBDIR/$1"
  local hit
  # 排除名字里带 aero 的衍生物（如 aerocopycats-*.jar 也含 "copycats-" 子串）
  hit="$(find "$MODS" -maxdepth 1 -name "*.jar" -iname "*$2*" ! -iname "*aero*" | head -1)"
  [ -n "$hit" ] || die "no jar in mods matching *$2*"
  if [ -f "$out" ] && cmp -s "$hit" "$out"; then
    echo "  up to date: $1"
    return
  fi
  cp "$hit" "$out"
  echo "  $1  <-  $(basename "$hit")"
}
copy_mod create.jar    "create-1.21.1-6"
hexie="$(find "$MODS" -maxdepth 1 -iname '*hexie-server-edition*.jar' -print -quit)"
if [ -n "$hexie" ]; then
  cp "$hexie" "$LIBDIR/hexie.jar"
else
  copy_mod hexie.jar "Hexie-1.21.1"
fi
# 旧版使用字符串目标。新版仅编译期需要 API，可从 libs 或环境变量补齐测试实例未安装的版本。
compile_api() {
  local out="$LIBDIR/$1" src="$3"
  if [ -z "$src" ]; then
    src="$(find "$MODS" "$PROJ/libs" -maxdepth 1 -iname "$2" -print -quit)"
  fi
  if [ -n "$src" ] && ! cmp -s "$src" "$out"; then cp "$src" "$out"; fi
  [ -s "$out" ] || die "missing compile API: $2 (place in libs/)"
}
compile_api kuayue2.jar '*kuayue-2.*.jar' "${KUAYUE2_JAR:-}"
compile_api lattice.jar '*lattice-1.*.jar' "${LATTICE_JAR:-}"
copy_mod copycats.jar "copycats-"

# 1.4 Hexie 1.2.3 内嵌模块 hexie-create（jarjar），编译期需要其类（如 TrackRailSurface）
HXC="$LIBDIR/hexie_create.jar"
HXC_ENTRY="$(unzip -Z1 "$LIBDIR/hexie.jar" | grep -i 'META-INF/jarjar/Hexie-Create-[0-9].*\.jar$' | head -1 || true)"
if [ -n "$HXC_ENTRY" ]; then
  rm -rf "$TOOLS/hxc"; mkdir -p "$TOOLS/hxc"
  unzip -o -q "$LIBDIR/hexie.jar" "$HXC_ENTRY" -d "$TOOLS/hxc"
  if [ ! -f "$HXC" ] || ! cmp -s "$TOOLS/hxc/$HXC_ENTRY" "$HXC"; then
    cp "$TOOLS/hxc/$HXC_ENTRY" "$HXC"
    echo "  hexie_create.jar <- $HXC_ENTRY"
  else
    echo "  up to date: hexie_create.jar"
  fi
elif [ -f "$HXC" ]; then
  rm -f "$HXC"
  echo "  removed stale hexie_create.jar (当前 Hexie 无内嵌 Create 模块)"
fi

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

# ---------------- 1.6b Flywheel（Create jarjar 内嵌；编译期需要 PartialModel，用于捕获 Kuayue 转向架渲染输出）
say "Preparing Flywheel (create jarjar)"
FW="$LIBDIR/flywheel.jar"
if [ -f "$FW" ]; then
  echo "  exists: flywheel.jar"
else
  FW_ENTRY="$(unzip -Z1 "$LIBDIR/create.jar" | grep -i 'jarjar/flywheel-.*\.jar$' | head -1 || true)"
  if [ -n "$FW_ENTRY" ]; then
    rm -rf "$TOOLS/fw"; mkdir -p "$TOOLS/fw"
    unzip -o -q "$LIBDIR/create.jar" "$FW_ENTRY" -d "$TOOLS/fw"
    cp "$TOOLS/fw/$FW_ENTRY" "$FW"
    echo "  flywheel.jar <- $FW_ENTRY"
  else
    echo "  WARN: create.jar 内未找到 Flywheel jarjar（若编译报 PartialModel 缺失需手动补齐）"
  fi
fi

# ---------------- 1.7 Registrate（Create jarjar 内嵌；CopycatRotationEngine 引用 AllBlocks.COPYCAT_BASE 需要其 BlockEntry）
say "Preparing Registrate (create jarjar)"
RG="$LIBDIR/registrate.jar"
if [ -f "$RG" ]; then
  echo "  exists: registrate.jar"
else
  RG_ENTRY="$(unzip -Z1 "$LIBDIR/create.jar" | grep -i 'jarjar/Registrate-.*\.jar$' | head -1 || true)"
  if [ -n "$RG_ENTRY" ]; then
    rm -rf "$TOOLS/rg"; mkdir -p "$TOOLS/rg"
    unzip -o -q "$LIBDIR/create.jar" "$RG_ENTRY" -d "$TOOLS/rg"
    cp "$TOOLS/rg/$RG_ENTRY" "$RG"
    echo "  registrate.jar <- $RG_ENTRY"
  else
    echo "  WARN: create.jar 内未找到 Registrate jarjar（若编译报 BlockEntry 缺失需手动补齐）"
  fi
fi

# --------------------------------- 2. 可读名 MC jar（若不存在则现场生成一次）
MAPPED="$TOOLS/mc-remapped.jar"
if [ ! -f "$MAPPED" ]; then
  say "Generating readable-name MC jar (first run, ~30s)"
  MANIFEST_URL="https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
  version_jar="$(find "$INSTANCE" -maxdepth 1 -name '1.21.1-*.jar' | head -1 || true)"
  [ -n "$version_jar" ] && [ -f "$version_jar" ] || die "vanilla/instance jar not found in $INSTANCE"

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
# ------------------------------------------------- 4.0 Mixin 注入签名静态校验
# 两次实机崩溃都源于「@Inject 回调类型与目标返回类型不匹配」，编译前先拦住。
say "Checking mixin signatures"
if command -v python >/dev/null 2>&1; then
    PYTHONUTF8=1 PYTHONIOENCODING=utf-8 python "$PROJ/tools/check-mixins.py" || die "mixin 注入签名校验失败（见上）"
else
    echo "  python 不可用，跳过校验"
fi

say "Compiling"
rm -rf "$OUT"; mkdir -p "$OUT"
"$JDK/bin/javac" -proc:none -encoding UTF-8 --release 21 -nowarn @build/arg/javac.args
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
MixinConfigs: heightfix-hexie.mixins.json,heightfix-kuayue.mixins.json,heightfix-bridge.mixins.json

EOF

rm -f "$JAR_PATH"
"$JDK/bin/jar" --create --file "$JAR_PATH" \
    --manifest "$BUILD/MANIFEST.MF" \
    -C "$OUT" . -C "$BUILD/resources" .
echo "  output: $JAR_PATH  ($(du -h "$JAR_PATH" | cut -f1))"

# --------------------------------------------------------- 7. 打包后结构自校验
say "Verifying packaged jar"
python3 - "$JAR_PATH" "$MOD_VER" <<'PY'
import json, re, sys, zipfile

jar_path, mod_ver = sys.argv[1], sys.argv[2]
zf = zipfile.ZipFile(jar_path)
names = zf.namelist()
problems = []

# 7.1 唯一 modId，且版本符合预期
toml = zf.read('META-INF/neoforge.mods.toml').decode('utf-8')
mod_ids = re.findall(r'^modId\s*=\s*"([^"]+)"', toml, re.M)
if mod_ids != ['heightfix']:
    problems.append(f'mods.toml 里的 modId 应只有 heightfix，实际 {mod_ids}')
if f'version="{mod_ver}"' not in toml.replace(' ', ''):
    if f'version="{mod_ver.replace(" ", "")}"' not in toml.replace(' ', ''):
        problems.append(f'mods.toml 的 version 不是 {mod_ver}')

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
    for m in data['mixins'] + data.get('client', []) + data.get('server', []):
        path = f'{pkg}/{m}.class'
        if path not in names:
            problems.append(f'{cfg} 声明的 {m} 未编译进 jar（缺 {path}）')
    plugin = data.get('plugin')
    if plugin and plugin.replace('.', '/') + '.class' not in names:
        problems.append(f'{cfg} 的 plugin 类缺失: {plugin}')
    print(f'  {cfg}: {len(data["mixins"])} 个 mixin, plugin={plugin}')

# 7.3 主类存在、无残留旧 mixin 配置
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
  # 先清掉本 Addon 的旧 jar（只匹配 heightfix / kuayueheightfix 前缀，不动其他模组）
  for old in "$MODS"/HeightFix-*.jar "$MODS"/heightfix-*.jar "$MODS"/kuayueheightfix-*.jar; do
    [ -e "$old" ] || continue
    rm -f "$old"
    echo "  removed: $(basename "$old")"
  done
  cp "$JAR_PATH" "$MODS/$ARTIFACT"
  echo "  copied to $MODS/$ARTIFACT"
fi

say "Done"
