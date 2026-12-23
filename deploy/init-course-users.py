"""首次部署时，从 course_project 读取在职教师和有效学生，原子写入 RBAC 账号与课程身份绑定。"""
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

import bcrypt
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


COMMON = {"application:login", "course:read", "group:manage", "audit:write"}
ROLES = {
    2: ("任课教师", COMMON | {"teacher:courses", "teacher:classes", "teacher:group", "teacher:grade"}),
    3: ("学生", COMMON | {"student:courses", "student:group", "student:submission"}),
    4: ("教学组长", {"leader:classes", "leader:course"}),
    5: ("课程管理员", {
        "MCO", "MCOR", "MCOE", "MCOD", "MCOT", "MTR", "MTRC", "MTRE", "MTRD", "MTRM",
        "MTE", "MTEC", "MTEE", "MTED", "MTEL", "MLG", "audit:read",
        "TC", "TE", "TD", "TCM", "CV", "CR", "CRS", "CE", "CD", "CC", "CTM",
        "TV", "TEC", "TEE", "TED", "AV", "UL",
    }),
}

ROSTER = """
SELECT JSON_ARRAY('teacher', t.id, t.employee_no, t.name, t.user_id,
                  EXISTS(SELECT 1 FROM course_project.course_leader_assignment l WHERE l.teacher_id=t.id))
FROM course_project.teacher t WHERE t.deleted_at IS NULL ORDER BY t.id;
SELECT JSON_ARRAY('student', id, student_no, name, user_id, 0)
FROM course_project.student WHERE status='active' ORDER BY id;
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

    def profile(self, uid, account, hashed, name, phone):
        values = [account.encode(), hashed, b"ACTIVE", name, phone]
        return self.sign(b"profile", uid, number(1) + b"".join(map(field, values)))

    def verify_admin(self, row):
        hashed, name, phone, mac = row
        name, phone = bytes.fromhex(name), bytes.fromhex(phone)
        expected = self.profile(1, "admin", hashed.encode(), name, phone)
        if not hmac.compare_digest(expected, bytes.fromhex(mac)):
            raise SystemExit("管理员签名校验失败，请核对 MAC 密钥和数据库。")
        self.cipher.decrypt(name[:12], name[12:], None)


def accounts(roster, admin_no):
    seen = {"admin"}
    result = []
    for uid, (kind, source, account, name, previous, leader) in enumerate(roster, 2):
        if (not re.fullmatch(r"\S{1,32}", account) or account.casefold() in seen
                or not name.strip() or len(name) > 24):
            raise SystemExit(f"{kind} 主键 {source} 的姓名或账号无效，或账号冲突。")
        seen.add(account.casefold())
        roles = [2] if kind == "teacher" else [3]
        if leader:
            roles.append(4)
        if kind == "teacher" and account == admin_no:
            roles.append(5)
        result.append((uid, kind, source, account, name, previous, roles))
    if not any(5 in row[-1] for row in result):
        raise SystemExit("指定的课程管理员工号不在在职教师名单中。")
    return result


def insert(table, columns, rows):
    for start in range(0, len(rows), 250):
        yield f"INSERT INTO {table} ({columns}) VALUES " + ",".join(rows[start:start+250]) + ";"


def encode_password(password):
    return bcrypt.hashpw(password.encode(), bcrypt.gensalt(rounds=10, prefix=b"2a"))


def prepare(protect, people, permissions, output, workers):
    statements = ["START TRANSACTION;"]
    grants = []
    for rid, (title, codes) in ROLES.items():
        ids = [permissions[code] for code in codes]
        signature = protect.relation(b"role-permission", rid, ids)
        statements.append("INSERT INTO sys_role (id,name,status,permission_set_mac) "
                          f"VALUES ({rid},{binary(title)},'ACTIVE',{binary(signature)});")
        grants.extend(f"({rid},{pid})" for pid in sorted(ids))
    statements.extend(insert("sys_role_permission", "role_id,permission_id", grants))
    # 教学组长和课程管理员同时持有任课教师角色。源库没有电话，不编造手机号。
    users, assignments, mapping = [], [], []
    passwords = [secrets.token_urlsafe(18) for _ in people]
    with open(output, "x", encoding="utf8", opener=lambda p, flags: os.open(p, flags, 0o600)) as out, \
            ThreadPoolExecutor(max_workers=workers) as pool:
        hashes = pool.map(encode_password, passwords)
        for person, password, hashed in zip(people, passwords, hashes):
            uid, kind, source, account, name, previous, role_ids = person
            encrypted, phone = protect.encrypt(name), protect.encrypt("未提供")
            profile = protect.profile(uid, account, hashed, encrypted, phone)
            role_mac = protect.relation(b"user-role", uid, role_ids)
            users.append(f"({uid},1,{binary(account)},{binary(hashed)},{binary(encrypted)},"
                         f"{binary(phone)},'ACTIVE',{binary(profile)},{binary(role_mac)})")
            assignments.extend(f"({uid},{rid})" for rid in role_ids)
            old = "NULL" if previous is None else binary(previous)
            mapping.append(f"('{kind}',{source},{uid},{old},{binary(name)})")
            out.write(json.dumps(dict(account=account, password=password, user_id=uid, table=kind,
                                      source_id=source, previous_user_id=previous,
                                      roles=[ROLES[r][0] for r in role_ids]), ensure_ascii=False) + "\n")
            if (uid - 1) % 1000 == 0:
                print(f"已生成 {uid-1} 个账号", flush=True)
        out.flush()
        os.fsync(out.fileno())
    statements.extend(insert("sys_user", "id,department_id,username,password_hash,name_ciphertext,"
                              "phone_ciphertext,status,profile_mac,role_set_mac", users))
    statements.extend(insert("sys_user_role", "user_id,role_id", assignments))
    statements.append("""CREATE TEMPORARY TABLE roster_map (
        kind VARCHAR(8), source_id BIGINT, uid BIGINT, previous_id VARCHAR(128), full_name VARCHAR(128),
        PRIMARY KEY(kind,source_id), UNIQUE(uid)) ENGINE=InnoDB;""")
    statements.extend(insert("roster_map", "kind,source_id,uid,previous_id,full_name", mapping))
    statements.append("CREATE TEMPORARY TABLE binding_check (ok INT NOT NULL CHECK (ok=1));")
    for table, column, active in [("teacher", "employee_no", "s.deleted_at IS NULL"),
                                  ("student", "student_no", "s.status='active'")]:
        # 再核对原身份和名单，避免把旧快照覆盖到另一位师生身上。
        expected = sum(row[1] == table for row in people)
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
    parser.add_argument("--output", type=Path, help="私密 JSONL 文件，必须是新文件")
    parser.add_argument("--workers", type=int, default=min(os.cpu_count() or 1, 8))
    parser.add_argument("--apply", action="store_true", help="实际创建账号并更新两库，默认仅核对")
    args = parser.parse_args()
    state = mysql(args, """
        SELECT JSON_ARRAY((SELECT COUNT(*) FROM sys_user),(SELECT COUNT(*) FROM sys_role),
                          (SELECT COUNT(*) FROM sys_constraint_rule));
        SELECT JSON_ARRAY(password_hash,HEX(name_ciphertext),HEX(phone_ciphertext),HEX(profile_mac))
        FROM sys_user WHERE id=1 AND username='admin' AND department_id=1 AND status='ACTIVE';
        SELECT JSON_ARRAY(p.code,p.id) FROM sys_permission p JOIN sys_application a ON a.id=p.application_id
        WHERE a.code='course-project-management' AND a.status='ACTIVE' AND p.status='ACTIVE';
    """)
    if state[0] != [1, 1, 0] or len(state)<2 or len(state[1])!=4:
        raise SystemExit("仅适用于已创建首个 admin、没有其他用户、角色或约束的新 RBAC 库。未写入。")
    permissions = dict(state[2:])
    if set(permissions) != set.union(*(codes for _, codes in ROLES.values())):
        raise SystemExit("课程权限目录与脚本不匹配。")
    protect = Protection(args.secrets)
    protect.verify_admin(state[1])
    roster = mysql(args, ROSTER)
    admin_no = input("课程管理员的在职教师工号：").strip()
    people = accounts(roster, admin_no)
    print("，".join(f"{title} {sum(rid in row[-1] for row in people)}"
                    for rid, (title, _) in ROLES.items()), flush=True)
    if not args.apply:
        print("只读检查通过。未写入。")
        return
    if not args.output or args.workers < 1:
        parser.error("执行时需提供 --output 和正数并发量")
    sql = prepare(protect, people, permissions, args.output, args.workers)
    mysql(args, sql)
    print(f"已完成 {len(people)} 个账号和名单绑定。请妥善保管初始密码及原身份对照文件。")


if __name__ == "__main__":
    main()
