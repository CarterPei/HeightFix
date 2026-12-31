#!/usr/bin/env python3
"""Mixin 注入签名静态校验（编译前跑，替代「重启一次再看崩不崩」）。

只检查最容易出错的一类：注入处理器的方法签名与目标方法不匹配。两条硬规则：

1. `@Inject` 的处理器参数 = 目标参数（逐字对齐，不可省略）+ 回调。
   回调类型由**目标方法的返回类型**决定，与注入点位置无关：
   目标返回 void → `CallbackInfo`；目标返回非 void → `CallbackInfoReturnable`
   （即使注入点是 HEAD 且不读返回值，也必须用 Returnable）。
2. `@Redirect` 的处理器参数 = 目标参数（非静态方法再加接收者）+ 无回调，
   且返回类型与被替换方法一致。

用法：
    python tools/check-mixins.py            # 检查 src/main/java
退出码 0 表示通过，1 表示有问题。
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "src" / "main" / "java"

PRIMITIVES = {
    "Z": "boolean",
    "B": "byte",
    "C": "char",
    "S": "short",
    "I": "int",
    "J": "long",
    "F": "float",
    "D": "double",
    "V": "void",
}

INJECT_ANNOTATIONS = ("@Inject", "@Redirect")


def split_params(desc_body: str) -> list[str]:
    """把 `Lcom/a/B;IF[Lcom/c/D;` 拆成类型列表。"""
    out: list[str] = []
    i = 0
    while i < len(desc_body):
        ch = desc_body[i]
        if ch == "L":
            end = desc_body.index(";", i)
            out.append(desc_body[i + 1:end])
            i = end + 1
        elif ch == "[":
            depth = 0
            while desc_body[i] == "[":
                depth += 1
                i += 1
            if desc_body[i] == "L":
                end = desc_body.index(";", i)
                out.append("[]" * depth + desc_body[i + 1:end])
                i = end + 1
            else:
                out.append("[]" * depth + PRIMITIVES[desc_body[i]])
                i += 1
        else:
            out.append(PRIMITIVES.get(ch, ch))
            i += 1
    return out


def parse_descriptor(desc: str) -> tuple[str, list[str], str] | None:
    """`name(L...;D)V` → (name, params, return)。"""
    m = re.match(r"^([\w$<>]+)\((.*)\)(.+)$", desc.strip())
    if not m:
        return None
    name, params, ret = m.group(1), m.group(2), m.group(3)
    ret_type = PRIMITIVES.get(ret, ret[1:-1] if ret.startswith("L") else ret)
    return name, split_params(params), ret_type


def simple(type_name: str) -> str:
    """`com/a/B$C` 或 `com.a.B$C` 都取最后一个 `$`/`.` 之外的简单名。"""
    tail = re.split(r"[./]", type_name)[-1]
    return tail.split("$")[-1]


def resolve_constants(text: str) -> dict[str, str]:
    """收集 `String NAME = "a" + "b";` 之类的常量。"""
    consts: dict[str, str] = {}
    for m in re.finditer(r"String\s+(\w+)\s*=\s*((?:\"[^\"]*\"\s*\+?\s*)+);", text):
        pieces = re.findall(r"\"([^\"]*)\"", m.group(2))
        consts[m.group(1)] = "".join(pieces)
    return consts


def annotation_blocks(text: str):
    """依次产出 (annotation, block_text, end_index)。支持括号嵌套。"""
    pattern = re.compile(r"@(Inject|Redirect)\s*\(")
    for m in pattern.finditer(text):
        depth = 1
        i = m.end()
        while i < len(text) and depth:
            if text[i] == "(":
                depth += 1
            elif text[i] == ")":
                depth -= 1
            i += 1
        yield m.group(1), text[m.end():i - 1], i


METHOD_DECL = re.compile(
    r"^[ \t]*(?:public|private|protected|static|final|abstract|synchronized)[^\n(]*?"
    r"([\w$]+)\s*\(([^)]*)\)\s*(?:throws[^{\n]*)?\{",
    re.MULTILINE,
)


def next_method(text: str, start: int):
    m = METHOD_DECL.search(text, start)
    if not m:
        return None, None
    params_raw = m.group(2).strip()
    params = []
    if params_raw:
        depth = 0
        buf = ""
        for ch in params_raw:
            if ch == "<":
                depth += 1
            elif ch == ">":
                depth -= 1
            if ch == "," and depth == 0:
                params.append(buf)
                buf = ""
            else:
                buf += ch
        params.append(buf)
    return m.group(1), [p.strip() for p in params]


def param_simple(param: str) -> str:
    """`final Train train` → TrackGraph；`CallbackInfoReturnable<Object> cir` → CallbackInfoReturnable。"""
    tokens = [t for t in param.split() if not t.startswith("@") and t not in ("final",)]
    if not tokens:
        return ""
    t = " ".join(tokens[:-1]) if len(tokens) > 1 else tokens[0]
    t = t.split("...")[0]
    t = re.sub(r"<.*>", "", t)
    return simple(t)


def check_file(path: Path) -> list[str]:
    text = path.read_text(encoding="utf-8")
    if "@Inject" not in text and "@Redirect" not in text:
        return []
    consts = resolve_constants(text)
    problems: list[str] = []

    for ann, block, end in annotation_blocks(text):
        if ann == "Redirect":
            tm = re.search(r"target\s*=\s*(\"[^\"]*\"(?:\s*\+\s*\"[^\"]*\")*)", block, re.S)
            if not tm:
                continue
            target_desc = "".join(re.findall(r"\"([^\"]*)\"", tm.group(1)))
            owner, _, rest = target_desc.rpartition(";")[0], None, None
            # Lowner;name(args)ret
            tm2 = re.match(r"^L([^;]+);([\w$<>]+)(\(.*)$", target_desc)
            if not tm2:
                problems.append(f"{path.name}: 无法解析 @Redirect target {target_desc!r}")
                continue
            raw_owner, raw = tm2.group(1), tm2.group(2) + tm2.group(3)
        else:
            mm = re.search(r"method\s*=\s*(\"[^\"]*\"(?:\s*\+\s*\"[^\"]*\")*|\w+)", block)
            if not mm:
                continue
            raw = mm.group(1)
        if raw.startswith("\""):
            desc = "".join(re.findall(r"\"([^\"]*)\"", raw))
        else:
            desc = consts.get(raw.strip())
            if desc is None:
                continue

        if "(" not in desc:
            continue  # 只写了方法名、没写描述符：无法判定返回类型，跳过
        parsed = parse_descriptor(desc)
        if parsed is None:
            problems.append(f"{path.name}: 无法解析 method 描述符 {desc!r}")
            continue
        target_name, target_params, ret = parsed

        hname, hparams = next_method(text, end)
        if hname is None:
            problems.append(f"{path.name}: @{ann}({target_name}) 后找不到处理器方法")
            continue

        got = [param_simple(p) for p in hparams]
        want = [simple(t) for t in target_params]

        if ann == "Inject":
            expected_cb = "CallbackInfo" if ret == "void" else "CallbackInfoReturnable"
            if not got:
                problems.append(f"{path.name}#{hname}: 缺回调参数，应为 {expected_cb}")
                continue
            cb, body = got[-1], got[:-1]
            if cb != expected_cb:
                problems.append(
                    f"{path.name}#{hname}: 目标 {target_name} 返回 {ret}，"
                    f"回调必须是 {expected_cb}，实际是 {cb}"
                )
            # Mixin 运行时要求处理器参数与目标参数完全一致（少写参数会在 APPLY 阶段抛
            # InvalidInjectionException: Invalid descriptor ... Expected (...) but found (...)）
            if body != want:
                problems.append(
                    f"{path.name}#{hname}: 参数须与目标 {target_name} 完全一致（不可省略）\n"
                    f"    目标: {want}\n    实际: {body}"
                )
        else:  # Redirect
            if got and got[-1] in ("CallbackInfo", "CallbackInfoReturnable"):
                problems.append(f"{path.name}#{hname}: @Redirect 处理器不应带回调参数")
            body = got
            if len(body) == len(want) + 1:
                body = body[1:]  # 非静态目标的接收者
            if body != want:
                problems.append(
                    f"{path.name}#{hname}: @Redirect 参数与目标 {target_name} 不一致\n"
                    f"    目标: {want}\n    实际: {got}"
                )
    return problems


def main() -> int:
    problems: list[str] = []
    files = sorted(SRC.rglob("*.java"))
    for f in files:
        problems.extend(check_file(f))

    if problems:
        print(f"FAIL: {len(problems)} 处注入签名问题")
        for p in problems:
            print("  - " + p)
        return 1
    print(f"OK: 已校验 {len(files)} 个源文件，注入签名全部匹配")
    return 0


if __name__ == "__main__":
    sys.exit(main())
