"""首次部署时按员工表创建组织和师生账号，并与课程系统绑定。"""
import argparse
import base64
import hashlib
import hmac
import json
import os
import re
import secrets
import struct
import subprocess
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import NamedTuple
from zipfile import BadZipFile

import bcrypt
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from openpyxl import load_workbook
from openpyxl.utils.exceptions import InvalidFileException


CHAIRMAN_NO = "SG000001"
ROOT_DEPARTMENT = 1
ADMIN, TEACHER, STUDENT = 1, 2, 3
COMMON = {"application:login", "course:read", "group:manage", "audit:write"}
# 组长的业务范围由课程系统按每门课的实际任职关系判断。
TEACHING = COMMON | {"teacher:courses", "teacher:classes", "teacher:group", "teacher:grade",
                     "leader:classes", "leader:course"}
STUDY = COMMON | {"student:courses", "student:group", "student:submission"}
ROLES = {
    ADMIN: ("管理员", TEACHING | STUDY | {
        "MCO", "MCOR", "MCOE", "MCOD", "MCOT", "MTR", "MTRC", "MTRE", "MTRD", "MTRM",
        "MTE", "MTEC", "MTEE", "MTED", "MTEL", "MLG", "audit:read",
        "TC", "TE", "TD", "TCM", "CV", "CR", "CRS", "CE", "CD", "CC", "CTM",
        "TV", "TEC", "TEE", "TED", "AV", "UL",
    }),
    TEACHER: ("教师", TEACHING),
    STUDENT: ("学生", STUDY),
}

# 老师的整库快照还含两个本地模拟账号。导入和回查使用相同的名单条件。
TEACHER_FILTER = "s.deleted_at IS NULL AND s.employee_no <> 'T1001'"
STUDENT_FILTER = "s.status='active' AND s.student_no <> '20260001'"
ROSTER = f"""
SELECT JSON_ARRAY('teacher', s.id, s.employee_no, s.name, s.user_id, s.title)
FROM course_project.teacher s WHERE {TEACHER_FILTER} ORDER BY s.id;
SELECT JSON_ARRAY('student', s.id, s.student_no, s.name, s.user_id, NULL)
FROM course_project.student s WHERE {STUDENT_FILTER} ORDER BY s.id;
"""


def mysql(options, sql):
    flags = "--default-character-set=utf8mb4 --batch --raw --skip-column-names --skip-reconnect"
    if options.data_node:
        # 在 Manager 上运行，数据库端口无需对外开放。
        cmd = ["ssh", "-T", "--", options.data_node, (
            "cid=$(docker ps -q --filter label=com.docker.swarm.service.name=infra_rbac2-mysql); "
            "docker exec -i \"$cid\" sh -c 'MYSQL_PWD=$(cat /run/secrets/rbac2_mysql_root) "
            f"exec mysql --no-defaults -uroot {flags} rbac'"
        )]
    else:
        cmd = ["mysql", "--no-defaults", "--protocol=tcp", "-h127.0.0.1",
               f"-P{options.local_port}", "-uroot", *flags.split(), "rbac"]
    result = subprocess.run(cmd, input=sql.encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if result.returncode:
        # mysql 报错可能回显整批账号，保留错误编号即可。
        error = re.search(rb"ERROR \d+.*? at line \d+", result.stderr)
        reason = error[0].decode() if error else "请检查 SSH、容器、数据库连接和表结构"
        raise SystemExit(f"数据库操作失败。{reason}。请核对两库状态，保留已生成的私密文件。")
    return [json.loads(line) for line in result.stdout.splitlines() if line]


def number(n):
    return struct.pack(">q", n)


def field(data):
    return number(len(data)) + data


def binary(value):
    if isinstance(value, str):
        value = value.encode()
    return "X'" + value.hex() + "'"


class Protection:
    """与 MVC ProtectedData 使用相同的字段顺序、大端长度和集合排序。"""

    def __init__(self, folder):
        def key(name):
            return base64.b64decode((folder / name).read_text().strip(), validate=True)
        aes = key("rbac2_aes")
        self.mac = key("rbac2_mac")
        if len(aes) != 32 or len(self.mac) != 32 or aes == self.mac:
            raise SystemExit("需提供两把独立的 32 字节部署密钥。")
        self.cipher = AESGCM(aes)

    def encrypt(self, text):
        iv = secrets.token_bytes(12)
        return iv + self.cipher.encrypt(iv, text.encode(), None)

    def sign(self, label, owner, data):
        return hmac.digest(self.mac, field(label) + number(owner) + data, hashlib.sha256)

    def relation(self, label, owner, ids):
        return self.sign(label, owner, b"".join(number(i) for i in sorted(set(ids))))

    def profile(self, uid, department_id, account, hashed, name, phone):
        values = [account.encode(), hashed, b"ACTIVE", name, phone]
        return self.sign(b"profile", uid, number(department_id) + b"".join(map(field, values)))

    def verify_admin(self, row, center_ids):
        hashed, name, phone, mac, role_mac, permission_mac = row
        name, phone = bytes.fromhex(name), bytes.fromhex(phone)
        expected = self.profile(1, ROOT_DEPARTMENT, "admin", hashed.encode(), name, phone)
        if (not hmac.compare_digest(expected, bytes.fromhex(mac))
                or not hmac.compare_digest(self.relation(b"user-role", 1, [ADMIN]), bytes.fromhex(role_mac))
                or not hmac.compare_digest(self.relation(b"role-permission", ADMIN, center_ids),
                                           bytes.fromhex(permission_mac))):
            raise SystemExit("初始管理员资料或授权签名不匹配，请核对 MAC 密钥和数据库。")
        self.cipher.decrypt(name[:12], name[12:], None)


class Employee(NamedTuple):
    name: str
    company: str
    department: str
    title: str
    phone: str


class Account(NamedTuple):
    uid: int
    kind: str
    source: int
    account: str
    name: str
    previous: str | None
    department_id: int
    phone: str
    roles: list[int]


def read_employees(path):
    """按用户名读取员工表，错误只报告行号，不回显个人信息。"""
    try:
        book = load_workbook(path, read_only=True, data_only=True)
    except (OSError, BadZipFile, InvalidFileException) as error:
        raise SystemExit("无法读取员工信息表，请检查文件路径及 XLSX 格式。") from error
    employees = {}
    try:
        if "员工信息" not in book.sheetnames:
            raise SystemExit("工作簿缺少“员工信息”工作表。")
        sheet = book["员工信息"]
        # 老师的原文件把有效范围标成 A1，流式读取前须忽略该范围。
        sheet.reset_dimensions()
        rows = sheet.iter_rows(max_col=6, values_only=True)
        if next(rows, None) != ("姓名", "用户名", "分公司", "部门", "岗位", "电话号码"):
            raise SystemExit("员工信息表的前六列应为姓名、用户名、分公司、部门、岗位、电话号码。")
        for line, row in enumerate(rows, 2):
            if all(value is None for value in row):
                continue
            name, account, company, department, title, phone = (
                "" if value is None else str(value).strip() for value in row)
            if not account or account in employees:
                raise SystemExit(f"员工表第 {line} 行用户名缺失或重复。")
            if not all(1 <= len(v) <= 24 for v in (company, department, phone)):
                raise SystemExit(f"员工表第 {line} 行公司、部门或电话为空或超过 24 个字符。")
            employees[account] = Employee(name, company, department, title, phone)
    finally:
        book.close()
    return employees


def accounts(roster, employees):
    """公司直属根部门，同名部门按公司区分，按工号或学号核对两份名单。"""
    departments = {}
    for employee in employees.values():
        for key in ((employee.company, None), (employee.company, employee.department)):
            departments.setdefault(key, len(departments) + 2)
    seen = {"admin"}
    result = []
    for uid, (kind, source, account, name, previous, title) in enumerate(roster, 2):
        if (not re.fullmatch(r"\S{1,32}", account) or account.casefold() in seen
                or not name.strip() or len(name) > 24):
            raise SystemExit(f"{kind} 主键 {source} 的姓名或账号无效，或账号冲突。")
        seen.add(account.casefold())
        employee = employees.get(account)
        if not employee or employee.name != name:
            raise SystemExit(f"{kind} 主键 {source} 与员工表的用户名或姓名不匹配。")
        if (kind == "teacher") != (employee.company == "总公司"):
            raise SystemExit(f"{kind} 主键 {source} 的师生身份与员工表的公司不匹配。")
        roles = [TEACHER] if kind == "teacher" else [STUDENT]
        if kind == "teacher" and account == CHAIRMAN_NO and title == employee.title == "董事长":
            roles.append(ADMIN)
        department_id = departments[employee.company, employee.department]
        result.append(Account(uid, kind, source, account, name, previous, department_id, employee.phone, roles))
    if not any(ADMIN in person.roles for person in result):
        raise SystemExit(f"在职教师中找不到工号为 {CHAIRMAN_NO} 的董事长。未写入。")
    if len(result) != len(employees):
        raise SystemExit("员工表存在未匹配课程身份的记录。未写入。")
    return departments, result


def insert(table, columns, rows):
    for start in range(0, len(rows), 250):
        yield f"INSERT INTO {table} ({columns}) VALUES " + ",".join(rows[start:start+250]) + ";"


def encode_password(password):
    return bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=10, prefix=b"2a"))


def role_statements(protect, center_ids, permissions):
    """管理员保留 MVC 已写入的权限中心授权，只追加课程权限，按两端权限 ID 的并集签名。"""
    grants = []
    for rid, (title, codes) in ROLES.items():
        ids = {permissions[code] for code in codes}
        signed_ids = center_ids | ids if rid == ADMIN else ids
        signature = binary(protect.relation(b"role-permission", rid, signed_ids))
        if rid == ADMIN:
            yield f"UPDATE sys_role SET permission_set_mac={signature} WHERE id={ADMIN};"
        else:
            yield ("INSERT INTO sys_role (id,name,status,permission_set_mac) "
                   f"VALUES ({rid},{binary(title)},'ACTIVE',{signature});")
        grants.extend(f"({rid},{pid})" for pid in sorted(ids))
    yield from insert("sys_role_permission", "role_id,permission_id", grants)


def initial_passwords(people, output, workers):
    """首次建库时生成并保存账号清单，清单不包含电话。"""
    passwords = [secrets.token_urlsafe(18) for _ in people]
    with open(output, "x", encoding="utf8", opener=lambda p, flags: os.open(p, flags, 0o600)) as out, \
            ThreadPoolExecutor(max_workers=workers) as pool:
        hashes = pool.map(encode_password, passwords)
        for count, (person, password, hashed) in enumerate(zip(people, passwords, hashes), 1):
            out.write(json.dumps(dict(account=person.account, password=password, user_id=person.uid,
                                      table=person.kind, source_id=person.source, previous_user_id=person.previous,
                                      roles=[ROLES[r][0] for r in person.roles]), ensure_ascii=False) + "\n")
            if count % 1000 == 0:
                print(f"已生成 {count} 个账号", flush=True)
            yield hashed
        out.flush()
        os.fsync(out.fileno())


def prepare(protect, departments, people, center_ids, permissions, hashes):
    statements = ["START TRANSACTION;", *role_statements(protect, center_ids, permissions)]
    nodes = []
    for (company, department), node_id in departments.items():
        parent = ROOT_DEPARTMENT if department is None else departments[company, None]
        nodes.append(f"({node_id},{parent},{binary(department or company)})")
    statements.extend(insert("sys_department", "id,parent_id,name", nodes))
    users, assignments, mapping = [], [], []
    for person, hashed in zip(people, hashes, strict=True):
        uid, kind, source, account, name, previous, department_id, mobile, role_ids = person
        encrypted, phone = protect.encrypt(name), protect.encrypt(mobile)
        profile = protect.profile(uid, department_id, account, hashed, encrypted, phone)
        role_mac = protect.relation(b"user-role", uid, role_ids)
        users.append(f"({uid},{department_id},{binary(account)},{binary(hashed)},{binary(encrypted)},"
                     f"{binary(phone)},'ACTIVE',{binary(profile)},{binary(role_mac)})")
        assignments.extend(f"({uid},{rid})" for rid in role_ids)
        old = "NULL" if previous is None else binary(previous)
        mapping.append(f"('{kind}',{source},{uid},{old},{binary(name)})")
    statements.extend(insert("sys_user", "id,department_id,username,password_hash,name_ciphertext,"
                              "phone_ciphertext,status,profile_mac,role_set_mac", users))
    statements.extend(insert("sys_user_role", "user_id,role_id", assignments))
    statements.append("""CREATE TEMPORARY TABLE roster_map (
        kind VARCHAR(8), source_id BIGINT, uid BIGINT, previous_id VARCHAR(128), full_name VARCHAR(128),
        PRIMARY KEY(kind,source_id), UNIQUE(uid)) ENGINE=InnoDB;""")
    statements.extend(insert("roster_map", "kind,source_id,uid,previous_id,full_name", mapping))
    statements.append("CREATE TEMPORARY TABLE binding_check (ok INT NOT NULL CHECK (ok=1));")
    for table, column, active in [("teacher", "employee_no", TEACHER_FILTER),
                                  ("student", "student_no", STUDENT_FILTER)]:
        # 再核对原身份和名单，避免把旧快照覆盖到另一位师生身上。
        expected = sum(person.kind == table for person in people)
        statements.append(f"""
        UPDATE course_project.{table} s
          JOIN roster_map m ON m.kind='{table}' AND m.source_id=s.id
          JOIN sys_user u ON u.id=m.uid AND BINARY u.username=BINARY s.{column}
        SET s.user_id=CAST(m.uid AS CHAR)
        WHERE {active} AND BINARY s.name=BINARY m.full_name
          AND (BINARY s.user_id <=> BINARY m.previous_id);
        INSERT INTO binding_check
        SELECT COUNT(*)={expected}
          AND COUNT(*)=(SELECT COUNT(*) FROM course_project.{table} s WHERE {active})
        FROM course_project.{table} s JOIN roster_map m ON m.kind='{table}' AND m.source_id=s.id
          JOIN sys_user u ON u.id=m.uid AND BINARY u.username=BINARY s.{column}
        WHERE {active} AND BINARY s.user_id=BINARY CAST(m.uid AS CHAR) AND BINARY s.name=BINARY m.full_name;
        """)
    statements.append("COMMIT;")
    return "\n".join(statements)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    target = parser.add_mutually_exclusive_group(required=True)
    target.add_argument("--data-node", help="MySQL 所在节点的 SSH 地址")
    target.add_argument("--local-port", type=int, help="本地 MySQL 端口，使用 MYSQL_PWD")
    parser.add_argument("--secrets", type=Path, default=Path.home()/".config/rbac2/secrets")
    parser.add_argument("--employees", type=Path, required=True, help="老师提供的市政公司员工信息表.xlsx")
    parser.add_argument("--output", type=Path, help="私密 JSONL 文件，必须是新文件")
    parser.add_argument("--workers", type=int, default=min(os.cpu_count() or 1, 8))
    parser.add_argument("--apply", action="store_true", help="实际创建账号并更新两库，默认仅核对")
    args = parser.parse_args()
    state = mysql(args, f"""
        SELECT JSON_ARRAY((SELECT COUNT(*) FROM sys_user),(SELECT COUNT(*) FROM sys_role),
                          (SELECT COUNT(*) FROM sys_constraint_rule),(SELECT COUNT(*) FROM sys_department));
        SELECT JSON_ARRAY(u.password_hash,HEX(u.name_ciphertext),HEX(u.phone_ciphertext),
                          HEX(u.profile_mac),HEX(u.role_set_mac),HEX(r.permission_set_mac))
        FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.id JOIN sys_role r ON r.id=ur.role_id
        WHERE u.id=1 AND u.username='admin' AND u.department_id=1 AND u.status='ACTIVE'
          AND r.id={ADMIN} AND r.name='管理员' AND r.status='ACTIVE';
        SELECT JSON_ARRAY(a.code,p.code,p.id,rp.role_id)
        FROM sys_permission p JOIN sys_application a ON a.id=p.application_id
        LEFT JOIN sys_role_permission rp ON rp.permission_id=p.id AND rp.role_id={ADMIN}
        WHERE a.status='ACTIVE' AND p.status='ACTIVE';
    """)
    if state[0] != [1, 1, 0, 1] or len(state)<2 or len(state[1])!=6:
        raise SystemExit("仅适用于只有根部门和初始管理员、没有其他用户、角色或约束的新 RBAC 库。未写入。")
    center_ids = {pid for app, _, pid, _ in state[2:] if app == "permission-center"}
    granted = {pid for _, _, pid, rid in state[2:] if rid == ADMIN}
    if not center_ids or granted != center_ids:
        raise SystemExit("初始管理员授权已变更，仅可在首次部署时导入。未写入。")
    permissions = {code: pid for app, code, pid, _ in state[2:] if app == "course-project-management"}
    if set(permissions) != ROLES[ADMIN][1]:
        raise SystemExit("课程权限目录与脚本不匹配。")
    protect = Protection(args.secrets)
    protect.verify_admin(state[1], center_ids)
    departments, people = accounts(mysql(args, ROSTER), read_employees(args.employees))
    print(f"管理员 2（admin、{CHAIRMAN_NO}），教师 {sum(TEACHER in p.roles for p in people)}，"
          f"学生 {sum(STUDENT in p.roles for p in people)}，组织节点 {1+len(departments)}", flush=True)
    if not args.apply:
        print("只读检查通过。未写入。")
        return
    if not args.output or args.workers < 1:
        parser.error("执行时需提供 --output 和正数并发量")
    sql = prepare(protect, departments, people, center_ids, permissions,
                  initial_passwords(people, args.output, args.workers))
    mysql(args, sql)
    print(f"已完成 {len(people)} 个账号和名单绑定。请妥善保管初始密码及原身份对照文件。")


if __name__ == "__main__":
    main()
