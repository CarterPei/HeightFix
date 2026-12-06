# 依赖 jar / 构建说明

## 路线 A：build.sh（推荐，作者本机已验证）

**不需要往本目录放任何 jar。** `build.sh` 会从本机 Minecraft 实例的 `mods` 目录
按关键字自动查找并复制以下依赖（因此你的实例里必须已经装好它们）：

- Create 6.0.10
- Hexie 1.0.0-hoshino-alpha
- Kuayue 1.0.2
- kasuga_lib 0.22.1
- railways 0.3.0

用法：

```bash
bash build.sh              # 构建
bash build.sh --install     # 构建 + 复制进 mods
```

默认实例路径是 `.minecraft/versions/1.21.1-NeoForge_TEST`；路径不同时用环境变量覆盖：

```bash
MC_DIR=/d/.minecraft INSTANCE=1.21.1-NeoForge_TEST bash build.sh
# 或指定 JDK：
JDK=/path/to/jdk21 MC_DIR=/path/to/.minecraft INSTANCE=你的实例名 bash build.sh
```

> 注意：`build.sh` 依赖 `AutoRenamingTool`（NeoForge 库目录内）把原版 jar 转成可读名，
> 首次运行需要联网下载官方 mappings（缓存在 `build/tools/`）。

## 路线 B：Gradle（需要能访问 maven.neoforged.net）

把以下 jar 复制到本目录，并解除 `build.gradle` 中
`compileOnly fileTree(dir: 'libs', include: ['*.jar'])` 的注释：

1. Hexie：`Hexie-1.21.1-NeoForge-1.0.0-hoshino-alpha-261129.jar`
2. Kuayue：`kuayue-1.0.2-neoforge-wx980floor73.jar`
3. kasuga_lib：`kasuga_lib-0.22.1-neoforge-guifix7-create.jar`

这些模组没有公开 Maven 坐标，编译期只能依赖本地 jar。
运行期由玩家在实例中自行安装（本 Addon 将其声明为 optional 依赖）。
