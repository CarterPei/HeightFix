#!/usr/bin/env python3
"""用实例自带 JSON 拼一条离线启动命令并拉起客户端（仅用于验证 Mixin / 配置加载）。

不接管 PCL 的登录态：离线用户名 + 零 UUID，只进主菜单。
启动前记录 latest.log 大小，启动后由调用方读取新增内容。
"""
import json
import os
import subprocess
import sys

MC = r"D:\.minecraft"
INSTANCE = "1.21.1-NeoForge_TEST"
VDIR = os.path.join(MC, "versions", INSTANCE)
JAVA = os.path.join(MC, "runtime", "java-runtime-delta", "bin", "java.exe")
LIBS = os.path.join(MC, "libraries")

data = json.load(open(os.path.join(VDIR, INSTANCE + ".json"), encoding="utf-8"))


def allowed(entry):
    rules = entry.get("rules")
    if not rules:
        return True
    ok = False
    for rule in rules:
        os_rule = rule.get("os") or {}
        if os_rule.get("name") not in (None, "windows"):
            continue
        arch = os_rule.get("arch")
        if arch and arch != "x86_64":
            continue
        ok = rule["action"] == "allow"
    return ok


def lib_path(entry):
    art = (entry.get("downloads") or {}).get("artifact")
    if art and art.get("path"):
        return os.path.join(LIBS, art["path"].replace("/", os.sep))
    group, name, version = entry["name"].split(":")[:3]
    return os.path.join(LIBS, *group.split("."), name, version, f"{name}-{version}.jar")


classpath = []
seen = set()
for entry in data["libraries"]:
    if not allowed(entry):
        continue
    path = lib_path(entry)
    if os.path.exists(path) and path not in seen:
        seen.add(path)
        classpath.append(path)
classpath.append(os.path.join(VDIR, INSTANCE + ".jar"))

natives = os.path.join(VDIR, INSTANCE + "-natives")
sep = ";"

jvm_path = [
    "-p",
    os.path.join(LIBS, "cpw", "mods", "bootstraplauncher", "2.0.2", "bootstraplauncher-2.0.2.jar")
    + sep + os.path.join(LIBS, "cpw", "mods", "securejarhandler", "3.0.8", "securejarhandler-3.0.8.jar")
    + sep + os.path.join(LIBS, "org", "ow2", "asm", "asm-commons", "9.10.1", "asm-commons-9.10.1.jar")
    + sep + os.path.join(LIBS, "org", "ow2", "asm", "asm-util", "9.10.1", "asm-util-9.10.1.jar")
    + sep + os.path.join(LIBS, "org", "ow2", "asm", "asm-analysis", "9.10.1", "asm-analysis-9.10.1.jar")
    + sep + os.path.join(LIBS, "org", "ow2", "asm", "asm-tree", "9.10.1", "asm-tree-9.10.1.jar")
    + sep + os.path.join(LIBS, "org", "ow2", "asm", "asm", "9.10.1", "asm-9.10.1.jar")
    + sep + os.path.join(LIBS, "net", "neoforged", "JarJarFileSystems", "0.4.1", "JarJarFileSystems-0.4.1.jar"),
    "--add-modules",
    "ALL-MODULE-PATH",
    "--add-opens",
    "java.base/java.util.jar=cpw.mods.securejarhandler",
    "--add-opens",
    "java.base/java.lang.invoke=cpw.mods.securejarhandler",
    "--add-exports",
    "java.base/sun.security.util=cpw.mods.securejarhandler",
    "--add-exports",
    "jdk.naming.dns/com.sun.jndi.dns=java.naming",
    f"-Djava.library.path={natives}",
    f"-Djna.tmpdir={natives}",
    f"-Dorg.lwjgl.system.SharedLibraryExtractPath={natives}",
    f"-Dio.netty.native.workdir={natives}",
    "-Dminecraft.launcher.brand=PCL",
    "-Dminecraft.launcher.version=2",
    "-Djava.net.preferIPv6Addresses=system",
    f"-DignoreList=client-extra,{INSTANCE}.jar",
    f"-DlibraryDirectory={LIBS}",
    "-Xmx3G",
    "-cp",
    sep.join(classpath),
]

game = [
    "--username", "HeightFixTest",
    "--version", INSTANCE,
    "--gameDir", VDIR,
    "--assetsDir", os.path.join(MC, "assets"),
    "--assetIndex", data["assetIndex"]["id"],
    "--uuid", "00000000000000000000000000000000",
    "--accessToken", "0",
    "--clientId", "0",
    "--xuid", "0",
    "--userType", "legacy",
    "--versionType", "release",
    "--width", "1280",
    "--height", "720",
    "--fml.neoForgeVersion", "21.1.268",
    "--fml.fmlVersion", "4.0.45",
    "--fml.mcVersion", "1.21.1",
    "--fml.neoFormVersion", "20240808.144430",
    "--launchTarget", "forgeclient",
]

cmd = [JAVA] + jvm_path + [data["mainClass"]] + game
print("java:", JAVA)
print("classpath entries:", len(classpath))
sys.stdout.flush()

stdout_log = os.path.join(os.path.dirname(os.path.abspath(__file__)), "launch-out.log")
with open(stdout_log, "wb") as out:
    proc = subprocess.Popen(cmd, cwd=VDIR, stdout=out, stderr=subprocess.STDOUT)
    print("pid:", proc.pid)
    sys.stdout.flush()
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "launch.pid"), "w") as f:
        f.write(str(proc.pid))
