"""首次导入师生的角色和授权回归。使用内存表，不连接部署环境。"""

import base64
import json
import re
import runpy
import secrets
import sqlite3
import tempfile
import unittest
from pathlib import Path

from openpyxl import Workbook


ROOT = Path(__file__).resolve().parents[1]
INIT = runpy.run_path(str(ROOT / "deploy/init-course-users.py"))
V1 = ROOT / "rbac2-MVC/src/main/resources/db/migration/V1__rbac2_schema.sql"


class CourseInitializationTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.executescript("""
            ATTACH ':memory:' AS course_project;
            CREATE TABLE course_project.teacher (id,employee_no,name,user_id,title,deleted_at);
            CREATE TABLE course_project.student (id,student_no,name,user_id,status);
            CREATE TABLE course_project.course_leader_assignment (teacher_id);
            INSERT INTO course_project.teacher VALUES
                (10,'SG000011','组长','u1','主任',NULL),
                (11,'SG000001','甲','u2','董事长',NULL),
                (12,'T1001','模拟教师','sso-mock-teacher',NULL,NULL);
            INSERT INTO course_project.course_leader_assignment VALUES (10);
            INSERT INTO course_project.student VALUES
                (20,'SG000191','乙','u3','active'),
                (21,'20260001','模拟学生','sso-mock-student','active');
        """)

    def roster(self):
        return [json.loads(row) for query in INIT["ROSTER"].split(";") if query.strip()
                for row, in self.db.execute(query)]

    def workbook(self, extra_row=None):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        path = Path(folder.name) / "员工.xlsx"
        book = Workbook()
        sheet = book.active
        sheet.title = "员工信息"
        sheet.append(["姓名", "用户名", "分公司", "部门", "岗位", "电话号码"])
        sheet.append(["乙", "SG000191", "分公司甲", "办公室", "科员", "0012345"])
        sheet.append(["甲", "SG000001", "总公司", "公司领导", "董事长", "0012346"])
        sheet.append(["组长", "SG000011", "总公司", "办公室", "主任", 12347])
        if extra_row is not None:
            sheet.append(extra_row)
        book.save(path)
        return path

    def test_excel_matches_by_number_and_keeps_each_company_office_separate(self):
        employees = INIT["read_employees"](self.workbook())
        departments, people = INIT["accounts"](self.roster(), employees)
        self.assertEqual(len(departments), 5)
        self.assertEqual({person.account: person.phone for person in people},
                         {"SG000011": "12347", "SG000001": "0012346", "SG000191": "0012345"})
        self.assertNotEqual(people[0].department_id, people[2].department_id)
        self.assertEqual(people[1].department_id, departments["总公司", "公司领导"])
        self.assertEqual(people[2].department_id, departments["分公司甲", "办公室"])

    def test_duplicate_account_or_missing_employee_fields_stop_import(self):
        for col, value in [(1, "SG000001"), (2, ""), (3, " "), (5, None), (5, "1"*25)]:
            row = ["丙", "SG000192", "分公司乙", "办公室", "科员", "0012348"]
            row[col] = value
            with self.subTest(col=col, value=value), self.assertRaisesRegex(SystemExit, "第 5 行"):
                INIT["read_employees"](self.workbook(row))

    def test_unmatched_excel_or_wrong_company_stops_import(self):
        records = INIT["read_employees"](self.workbook())
        for field, value in [("name", "丙"), ("company", "总公司")]:
            with self.subTest(field=field), self.assertRaises(SystemExit):
                changed = records["SG000191"]._replace(**{field: value})
                INIT["accounts"](self.roster(), {**records, "SG000191": changed})
        with self.assertRaises(SystemExit):
            INIT["accounts"](self.roster()[:-1], records)
        with self.assertRaises(SystemExit):
            INIT["accounts"](self.roster(), {})

    def test_only_chairman_receives_existing_admin_role_alongside_teacher(self):
        roster = self.roster()
        self.assertEqual([row[2] for row in roster], ["SG000011", "SG000001", "SG000191"])
        _, people = INIT["accounts"](roster, INIT["read_employees"](self.workbook()))
        self.assertEqual({p.account: set(p.roles) for p in people}, {
            "SG000011": {2}, "SG000001": {1, 2}, "SG000191": {3},
        })

    def test_no_substitute_admin_when_chairman_is_missing_or_title_changes(self):
        employees = INIT["read_employees"](self.workbook())
        for change in ("deleted_at='2026-01-01'", "title='职员'"):
            with self.subTest(change=change):
                self.db.execute("SAVEPOINT original")
                self.db.execute(f"UPDATE course_project.teacher SET {change} WHERE id=11")
                with self.assertRaisesRegex(SystemExit, "董事长"):
                    INIT["accounts"](self.roster(), employees)
                self.db.execute("ROLLBACK TO original")
                self.db.execute("RELEASE original")

    def test_shared_admin_preserves_center_and_adds_all_course_permissions(self):
        self.assertEqual({key: role[0] for key, role in INIT["ROLES"].items()},
                         {1: "管理员", 2: "教师", 3: "学生"})
        with tempfile.TemporaryDirectory() as directory:
            for key in ("rbac2_aes", "rbac2_mac"):
                (Path(directory) / key).write_bytes(base64.b64encode(secrets.token_bytes(32)))
            protect = INIT["Protection"](Path(directory))
        self.db.executescript("""
            CREATE TABLE sys_permission (id INTEGER PRIMARY KEY, application_id, parent_id, code, name, type, status);
            CREATE TABLE sys_role (id INTEGER PRIMARY KEY, name, status, permission_set_mac);
            CREATE TABLE sys_role_permission (role_id,permission_id,PRIMARY KEY(role_id,permission_id));
            INSERT INTO sys_role VALUES (1,'管理员','ACTIVE',NULL);
        """)
        # 直接加载 V1 的两批权限，同名登录权限在不同应用下有各自的 ID。
        for statement in re.findall(r"INSERT INTO sys_permission\b[^;]+;", V1.read_text(encoding="utf8")):
            self.db.execute(statement)
        self.db.execute("INSERT INTO sys_role_permission SELECT 1,id FROM sys_permission WHERE application_id=1")
        center = {row[0] for row in self.db.execute("SELECT permission_id FROM sys_role_permission")}
        course = dict(self.db.execute("SELECT code,id FROM sys_permission WHERE application_id=2"))
        self.assertEqual(len(center), 35)
        self.assertEqual(len(course), 47)
        self.assertEqual(INIT["ROLES"][1][1], set(course))
        for statement in INIT["role_statements"](protect, center, course):
            self.db.execute(statement)
        roles = self.db.execute("SELECT id,permission_set_mac FROM sys_role").fetchall()
        self.assertEqual(len(roles), 3)
        grants = {}
        for rid, signature in roles:
            ids = {row[0] for row in self.db.execute(
                "SELECT permission_id FROM sys_role_permission WHERE role_id=?", (rid,))}
            self.assertEqual(signature, protect.relation(b"role-permission", rid, ids))
            grants[rid] = ids
        self.assertEqual(grants[1], center | set(course.values()))
        common = {"application:login", "course:read", "group:manage", "audit:write"}
        self.assertEqual(grants[2], {course[k] for k in common | {
            "teacher:courses", "teacher:classes", "teacher:group", "teacher:grade",
            "leader:classes", "leader:course"}})
        self.assertEqual(grants[3], {course[k] for k in common | {
            "student:courses", "student:group", "student:submission"}})


if __name__ == "__main__":
    unittest.main()
