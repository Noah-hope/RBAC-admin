"""核对测试文档的编号和源码位置。直接读取文件，不启动服务，不执行集成请求。"""

import ast
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOC = ROOT / "docs/test/backend-test-cases.md"
SPEC = ROOT / "docs/01-requirements/需求规格说明书.md"
CASE = re.compile(r"BE-(?:COM|R\d+[a-z]?)-\d\d")
REQ = re.compile(r"\b[A-Z]{2,5}-\d\d\b")
LINK = re.compile(r'\[([^]]+)\]\(([^)\s]+?)(?: "([^"]*)")?\)')


def read(path):
    return path.read_text(encoding="utf-8-sig")


def check(ok, reason):
    if not ok:
        raise ValueError(reason)


def compare(label, source, linked):
    if source != linked:
        missing, extra = sorted(source - linked), sorted(linked - source)
        raise ValueError(f"{label}，文档缺少 {missing}，多出 {extra}")


def positions(text):
    for label, href, title in LINK.findall(text):
        path, _, line = href.partition("#L")
        if line:
            yield label, (DOC.parent / path).resolve().relative_to(ROOT).as_posix(), int(line), title


def java_tests():
    """按实际方法行定位，区分参数化方法、三套实现共享的方法及执行类。"""
    for file in sorted(ROOT.glob("rbac2-*/src/test/java/**/*.java")):
        path = file.relative_to(ROOT).as_posix()
        lines = read(file).splitlines()
        for i, line in enumerate(lines):
            if not re.match(r"\s*@(Test|ParameterizedTest)\b", line):
                continue
            j = next(n for n in range(i + 1, len(lines)) if re.search(r"\bvoid \w+\(", lines[n]))
            name = re.search(r"\bvoid (\w+)\(", lines[j])[1]
            title = re.search(r'@DisplayName\("([^"]+)"\)', "\n".join(lines[i:j]))
            check(title and CASE.search(title[1]), f"{path}:{j+1} 缺少后端用例编号")
            for case in CASE.findall(title[1]):
                yield case, path, j + 1, f"{file.stem}.{name}"


def ui_tests():
    files = [*ROOT.glob("frontend/src/**/*.test.ts"), *ROOT.glob("frontend/e2e/*.spec.ts")]
    for file in files:
        lines = read(file).splitlines()
        for i, line in enumerate(lines):
            if re.match(r"\s*(it|test)\(", line):
                title = lines[i+1] if line.strip().endswith("(") else line
                ids = REQ.findall(title)
                check(ids, f"{file.name}:{i+1} 缺少需求编号")
                for rid in ids:
                    yield rid, file.relative_to(ROOT).as_posix(), i + 1


def integration_tests():
    folder = ROOT / "tests/integration"
    for file in sorted(folder.glob("test_*.py")):
        for method in ast.walk(ast.parse(read(file))):
            if isinstance(method, ast.FunctionDef) and method.name.startswith("test_"):
                case = "IT-" + method.name.split("_")[2]
                check((ast.get_docstring(method) or "").startswith(case), f"{method.name} 缺少场景说明")
                yield case, file.relative_to(ROOT).as_posix(), method.lineno, method.name
    sql = folder / "inspect.sql"
    for i, line in enumerate(read(sql).splitlines(), 1):
        if match := re.match(r"-- (IT-\d\d) ", line):
            yield match[1], sql.relative_to(ROOT).as_posix(), i, match[1]
    browser = "frontend/integration/access.mjs"
    script = read(ROOT / browser)
    start = script.splitlines().index("async function run() {") + 1
    check("IT-27" in script, "真实浏览器入口缺少 IT-27 编号")
    yield "IT-27", browser, start, "run"


def expand(row):
    for case, end in re.findall(f'({CASE.pattern})(?:～(\\d\\d))?', row):
        first = int(case[-2:])
        last = int(end or first)
        check(first <= last, f"用例区间倒置 {case}")
        for number in range(first, last + 1):
            yield case[:-2] + f"{number:02d}"


def main():
    text = read(DOC)
    requirements = {(m[1], i) for i, s in enumerate(read(SPEC).splitlines(), 1)
                    if (m := re.match(r"\| ([A-Z]{2,5}-\d\d) \|", s))}
    cases, traced, methods, frontend, spec_links, matrix_it = (set() for _ in range(6))
    expected_java = set(java_tests())
    tested_cases = {cid for cid, *_ in expected_java}
    matrix_ids = set()
    for row in text.splitlines():
        if found := re.match(r"\| (BE-[\w-]+)<a ", row):
            case = found[1]
            check(case not in cases and f'id="{case.lower()}"' in row, f"{case} 重复或锚点错误")
            cases.add(case)
            check(case == "BE-R14-01" or case in tested_cases, f"{case} 没有对应的 JUnit 测试方法")
            if case == "BE-R14-01":
                entries = [(DOC.parent / url).resolve() for _, url, _ in LINK.findall(row)]
                compare(case, {"StructuredTest", "DddTest", "FullPowerTest"}, {p.stem for p in entries})
                for entry in entries:
                    check(f'@DisplayName("{case} ' in read(entry), f"{entry} 未标明 {case}")
            for _, path, line, name in positions(row):
                methods.add((case, path, line, name))
        if found := re.match(r'\| <a id="req-([^"]+)"></a>', row):
            rid = found[1].upper()
            check(rid not in matrix_ids, f"矩阵中重复出现 {rid}")
            matrix_ids.add(rid)
            row_cases = set(expand(row))
            # 连续区间只链接首条，区间内其余编号由 expand 与用例表逐个核对。
            row_it = set(re.findall(r"\bIT-\d\d\b", row))
            linked = set()
            for label, href, _ in LINK.findall(row):
                if label.startswith(("BE-", "IT-")):
                    first = label.split("～")[0]
                    check(href == "#" + first.lower(), f"{rid} 的 {label} 链接指向错误")
                    linked.add(first)
            compare(f"{rid} 用例链接", set(CASE.findall(row)) | row_it, linked)
            traced.update(row_cases)
            matrix_it.update((case, rid) for case in row_it)
            has_frontend = False
            for label, path, line, name in positions(row):
                if path.endswith(".ts"):
                    has_frontend = True
                    frontend.add((rid, path, line))
                elif path.endswith(".java"):
                    check(any((cid, path, line, name) in expected_java for cid in row_cases),
                          f"{rid} 的单元测试链接与用例不对应 {name}")
                elif ROOT / path == SPEC:
                    check(label == rid, f"{rid} 指向 {label}")
                    spec_links.add((rid, line))
            check(row_cases or row_it or has_frontend, f"{rid} 没有任何测试入口")
    compare("需求与追踪行", {rid for rid, _ in requirements}, matrix_ids)
    compare("需求与矩阵", requirements, spec_links)
    compare("后端用例与矩阵", cases, traced)
    compare("JUnit 编号、方法名和行号", expected_java, methods)
    compare("前端需求与声明", set(ui_tests()), frontend)

    records, links = set(), set()
    for case, body in re.findall(r'(?ms)^#### (IT-\d\d)\b(.*?)(?=^#{2,4} |\Z)', text):
        records.update((case, rid) for rid in re.findall(r'\[([A-Z]{2,5}-\d\d)\]\(#req-', body))
        links.update((case, path, line, name) for _, path, line, name in positions(body))
    compare("集成用例与矩阵", records, matrix_it)
    compare("集成用例与复测代码", set(integration_tests()), links)
    compare("有需求关联的集成用例", {c for c, _ in records}, {c for c, *_ in links})
    print(f"通过：{len(requirements)} 项需求，{len(cases)} 条后端用例，"
          f"{len({k[1:] for k in methods})} 个 JUnit 方法，"
          f"{len({k[1:] for k in frontend})} 处前端测试声明，"
          f"{len({k[0] for k in links})} 条集成用例。")


if __name__ == "__main__":
    main()
