"""隔离环境的外部日志验收。只写带随机前缀的测试记录，审计记录会保留。"""

import os
import unittest
from datetime import datetime, timedelta
from urllib.parse import urlencode
from uuid import uuid4

from support import IsolatedCase, env


LOGS = "/auth/audit-logs"
CENTER = "permission-center"
COURSE = "course-project-management"
MONGO_DOWN = os.getenv("IT_MONGO_DOWN") == "1"


def entry(target):
    return {
        "requestId": str(uuid4()), "target": target, "type": "roster_changed",
        "objectType": "course", "objectId": "cpm-course-7",
        "context": {"termId": "cpm-term-2", "courseId": "invalid"},
    }


def instant(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


class AuditCase(IsolatedCase):
    def auditor(self, application=CENTER):
        return self.login(self.base, env("IT_AUDITOR"), env("IT_AUDITOR_PASSWORD"),
                          application=application)


@unittest.skipIf(MONGO_DOWN, "外部日志的正常读写需要可用的 MongoDB")
class AuditTests(AuditCase):
    def write(self, token, body, base=None):
        saved = self.api("POST", LOGS, body=body, token=token, status=201, base=base)
        self.assertEqual(saved["requestId"], body["requestId"])
        self.assertEqual(saved["result"], "SUCCESS")
        return saved

    def find(self, token, **filters):
        query = {"target": self.prefix, **filters}
        return self.api("GET", LOGS + "?" + urlencode(query), token=token)

    def check_matches(self, token, expected, **filters):
        page = self.find(token, **filters)
        self.assertEqual(page["total"], len(expected))
        self.assertEqual([item["id"] for item in page["items"]], expected)

    def test_it_19_retry_and_isolation(self):
        """IT-19 · LOG-03、LOG-04、LOG-05、QUA-04　同应用跨入口重试保留原记录，另一应用可独立写入。"""
        center, course = self.auditor(), self.auditor(COURSE)
        body = entry(self.prefix + "-center")
        first = self.write(center, body)
        second = self.write(course, {**body, "target": self.prefix + "-course"})
        retry = {**body, "target": self.prefix + "-retry"}
        replay = self.write(center, retry, base=self.urls[1])
        self.assertTrue(first == replay, "重试改变了首次写入的内容、时间或操作人")
        self.assertNotEqual(first["id"], second["id"])
        self.assertEqual(first["applicationCode"], CENTER)
        self.assertEqual(second["applicationCode"], COURSE)
        self.assertEqual(first["target"], body["target"])
        self.assertEqual(second["target"], self.prefix + "-course")
        self.check_matches(center, [first["id"]])
        self.check_matches(course, [second["id"]])
        self.check_matches(center, [], target=retry["target"])

    def test_it_20_invalid_payload(self):
        """IT-20 · LOG-01、LOG-02、ERR-01　拒绝嵌套敏感字段、模拟凭据、超长摘要及非法 UUID。"""
        token = self.auditor()
        invalid = (
            {"after": {"items": [{"password": "invalid-test-field"}]}},
            {"target": self.prefix + " Bearer invalid-test-value"},
            {"target": self.prefix.ljust(501, "x")},
            {"requestId": "not-a-uuid"},
        )
        for index, override in enumerate(invalid):
            with self.subTest(case=index):
                body = {**entry(self.prefix), **override}
                error = self.api("POST", LOGS, token=token, body=body, status=400)
                self.assertEqual(error["code"], "INVALID_INPUT")
        self.check_matches(token, [])

    def test_it_20_forbidden(self):
        """IT-20 · LOG-05、ERR-03　无日志读写权限的中心会话不能查询或追加记录。"""
        token = self.login(self.base, env("IT_NO_AUDIT"), env("IT_NO_AUDIT_PASSWORD"))
        for method, body in (("GET", None), ("POST", entry(self.prefix))):
            with self.subTest(method=method):
                error = self.api(method, LOGS, token=token, body=body, status=403)
                self.assertEqual(error["code"], "FORBIDDEN")

    def test_it_21_actor_and_context(self):
        """IT-21 · LOG-03、LOG-05、LOG-07　核对写入时的身份快照、组合筛选和课程标识回退。"""
        for application in (CENTER, COURSE):
            with self.subTest(application=application):
                token = self.auditor(application)
                user = self.api("GET", "/auth/me", token=token)
                saved = self.write(token, entry(self.prefix + "-Target"))
                actor = saved["actor"]
                self.assertTrue(str(actor["id"]) == user["subject"], "快照用户编号不符")
                self.assertTrue(actor["username"] == user["no"] and actor["name"] == user["name"],
                                "快照中的账号或姓名不符")
                self.assertTrue(set(actor["roles"]) == set(user["roles"]), "快照角色与当前身份不符")
                self.assertIs(actor["deleted"], False)
                self.assertEqual(saved["termId"], "cpm-term-2")
                self.assertEqual(saved["courseId"], "cpm-course-7")
                self.assertFalse("classId" in saved, "未提供可识别的教学班")
                target = self.prefix.upper() + "-tar"
                for keyword in (actor["name"], actor["username"].upper()):
                    self.check_matches(token, [saved["id"]], actorId=actor["id"], actor=keyword, target=target)
                self.check_matches(token, [], actorId=actor["id"] + 1, actor=actor["name"], target=target)
                self.check_matches(token, [], actorId=actor["id"], actor=self.prefix + "-missing", target=target)
                self.check_matches(token, [], actorId=actor["id"], target=self.prefix + "-missing")

    def test_it_22_inclusive_time(self):
        """IT-22 · LOG-06、QUA-04、ERR-01　以服务端写入时刻为基准，校验闭区间和前后 1 毫秒。"""
        delta = timedelta(milliseconds=1)
        for application in (CENTER, COURSE):
            with self.subTest(application=application):
                token = self.auditor(application)
                saved = self.write(token, entry(self.prefix))
                at = instant(saved["at"])
                self.assertIsNotNone(at.tzinfo)
                self.assertEqual(at.microsecond % 1000, 0)
                before, exact, after = [(at + offset).isoformat(timespec="milliseconds")
                                        for offset in (-delta, timedelta(), delta)]
                self.check_matches(token, [saved["id"]], **{"from": exact, "to": exact})
                self.check_matches(token, [], **{"from": after})
                self.check_matches(token, [], to=before)
                self.check_matches(token, [saved["id"]], **{"from": before, "to": after})
                reverse = urlencode({"from": after, "to": before, "target": self.prefix})
                error = self.api("GET", LOGS + "?" + reverse, token=token, status=400)
                self.assertEqual(error["code"], "INVALID_INPUT")

    def test_it_34_paging(self):
        """IT-34 · LOG-06、QUA-04、COM-05　按实际时间、编号倒序分页。同毫秒样本另在隔离库构造。"""
        token = self.auditor()
        saved = [self.write(token, entry(f"{self.prefix}-{i}")) for i in range(4)]
        saved.sort(key=lambda row: (instant(row["at"]), row["id"]), reverse=True)
        for number in (1, 2, 3):
            start = (number - 1) * 2
            page = self.find(token, page=number, pageSize=2)
            self.assertEqual((page["page"], page["pageSize"], page["total"]), (number, 2, 4))
            self.assertEqual([r["id"] for r in page["items"]], [r["id"] for r in saved[start:start + 2]])


@unittest.skipUnless(MONGO_DOWN, "只在已隔离且 MongoDB 已不可用的环境中单独执行")
class AuditOutageTests(AuditCase):
    def test_it_33_mongo_unavailable(self):
        """IT-33 · LOG-08、ERR-06、QUA-04　业务写入仍成功，外部日志读写均明确返回 503。"""
        token = self.auditor()
        departments = "/api/v1/departments"
        created = self.api("POST", departments, status=201,
                           body={"name": self.prefix, "parentId": self.root_id})
        path = f"{departments}/{created['id']}"
        self.addCleanup(self.api, "DELETE", path, status=204)
        self.assertEqual(self.api("GET", path)["name"], self.prefix)
        for method, body in (("GET", None), ("POST", entry(self.prefix))):
            with self.subTest(method=method):
                error = self.api(method, LOGS, token=token, body=body, status=503)
                self.assertEqual(error["code"], "IDENTITY_SERVICE_UNAVAILABLE")
