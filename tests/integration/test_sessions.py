"""真实入口的会话与鉴权。仅使用测试账号，退出本次登录创建的会话。"""

from urllib.parse import quote

from support import ClusterCase, env


QUERY_BACKENDS = ("mvc-structured:8080", "mvc-ddd:8080", "mvc-fullpower:8080", "webflux:8081")
HIGH_FREQUENCY = (
    "/auth/me",
    "/auth/permissions/application:login",
    "/auth/api-permissions",
    "/auth/api-permissions/listStudentCourses",
)


class SessionTests(ClusterCase):
    def _gateways(self):
        return zip(self.urls, QUERY_BACKENDS)

    def _check_entry(self, base, backend):
        page = self.request(base, "GET", "/", raw=True)
        self.assertTrue(b"<html" in page.lower(), "首页未返回 HTML")
        self.assertEqual(self.request(base, "GET", "/healthz", raw=True).strip(), b"ok")
        error = self.request(base, "GET", "/auth/me", status=401, backend=backend)
        self.assertEqual(error["code"], "UNAUTHENTICATED")

    def test_it_01_gateways(self):
        """IT-01 · QUA-06、ERR-02　四个权限入口可访问，未登录时各自的查询后端拒绝访问。"""
        for base, backend in self._gateways():
            with self.subTest(backend=backend):
                self._check_entry(base, backend)

    def test_it_01_course(self):
        """IT-01 · QUA-07、ERR-02　课程首页及健康检查可用，身份查询进入 WebFlux。"""
        self._check_entry(self.course, QUERY_BACKENDS[-1])

    def _compare_queries(self, token, account):
        # 每轮复用同一令牌。角色与权限无顺序要求，接口清单必须有序且无重复。
        baseline = None
        for base, backend in self._gateways():
            with self.subTest(backend=backend):
                def read(path):
                    return self.request(base, "GET", path, token=token, backend=backend)

                user = read("/auth/me")
                self.assertSetEqual(set(user), {"subject", "name", "no", "roles", "permissions"})
                self.assertTrue(user["no"] == account, "会话账号与登录账号不一致")
                for field in ("roles", "permissions"):
                    self.assertIsInstance(user[field], list)
                    self.assertEqual(len(user[field]), len(set(user[field])), field + " 有重复项")
                    user[field] = sorted(user[field])
                self.assertIn("application:login", user["permissions"])
                self.assertIs(read("/auth/permissions/application:login")["allowed"], True)
                operations = read("/auth/api-permissions")["operationIds"]
                self.assertIsInstance(operations, list)
                self.assertEqual(operations, sorted(set(operations)))
                # 既检验允许的首项，也检验不在当前清单中的合法标识。
                candidates = (f"it-missing-{i}" for i in range(len(operations) + 1))
                absent = next(value for value in candidates if value not in operations)
                for operation in operations[:1] + [absent]:
                    result = read("/auth/api-permissions/" + quote(operation, safe=""))
                    self.assertEqual(result["operationId"], operation)
                    self.assertIs(result["allowed"], operation in operations)
                if baseline is None:
                    baseline = user, operations
                else:
                    self.assertTrue(user == baseline[0], "跨入口读取到的身份、角色或权限不一致")
                    self.assertEqual(operations, baseline[1])

    def test_it_02_admin(self):
        """IT-02 · QUA-02、CHK-01、CHK-02、CHK-03、CHK-04　管理员的身份、权限、接口清单和单项判断一致。"""
        account = env("IT_ADMIN")
        token = self.login(self.urls[0], account, env("IT_ADMIN_PASSWORD"))
        self._compare_queries(token, account)

    def test_it_02_user(self):
        """IT-02 · QUA-02、CHK-01、CHK-02、CHK-03、CHK-04　普通用户复用一份中心会话，四端结论一致。"""
        account = env("IT_USER")
        token = self.login(self.urls[1], account, env("IT_USER_PASSWORD"))
        self._compare_queries(token, account)

    def test_it_02_course(self):
        """IT-02 · ACC-06、QUA-02、CHK-01、CHK-02、CHK-03、CHK-04　四端按课程会话返回同一组授权。"""
        account = env("IT_TEACHER")
        token = self.login(self.course, account, env("IT_TEACHER_PASSWORD"), role="teacher")
        self._compare_queries(token, account)

    def _check_unauthenticated(self, base, backend, token):
        for path in HIGH_FREQUENCY:
            with self.subTest(backend=backend, path=path, credential="已退出" if token else "缺失"):
                error = self.request(base, "GET", path, token=token, status=401, backend=backend)
                self.assertEqual(error["code"], "UNAUTHENTICATED")

    def _check_same_user(self, center, course):
        user = self.request(self.urls[0], "GET", "/auth/me", token=center)
        teacher = self.request(self.course, "GET", "/auth/me", token=course)
        self.assertTrue(user["subject"] == teacher["subject"], "两份会话未绑定同一用户")
        self.assertTrue(user["no"] == teacher["no"] == env("IT_USER"), "两端账号不符")

    def test_it_03_logout_one_session(self):
        """IT-03 · AUT-03、AUT-06、SEC-04、ERR-02、QUA-02　注销第二份中心会话，保留第一份和课程会话。"""
        account, password = env("IT_USER"), env("IT_USER_PASSWORD")
        course = self.login(self.course, account, password, role="teacher")
        first = self.login(self.urls[0], account, password)
        second = self.login(self.urls[2], account, password)
        self.assertEqual(len({first, second, course}), 3, "同一账号的三次登录应生成独立令牌")
        self.logout(self.urls[0], second)
        for base, backend in self._gateways():
            self._check_unauthenticated(base, backend, second)
            self._check_unauthenticated(base, backend, None)
        self._check_same_user(first, course)

    def _course_identity(self, role, account, password):
        login = self.sign_in(self.course, account, password, role=role)
        token, profile = login["accessToken"], login["user"]
        user = self.request(self.course, "GET", "/auth/me", token=token, backend=QUERY_BACKENDS[-1])
        self.assertTrue(profile["number"] == account, "课程端返回的工号或学号不符")
        for local, shared in (("userId", "subject"), ("number", "no"), ("name", "name")):
            self.assertTrue(profile[local] == user[shared], "课程端和统一身份中的 " + local + " 不一致")
        return token

    def test_it_23_teacher(self):
        """IT-23 · QUA-07、CHK-01、AUT-03　核对教师统一编号、工号和姓名，以课程令牌读取学期。"""
        token = self._course_identity("teacher", env("IT_TEACHER"), env("IT_TEACHER_PASSWORD"))
        terms = self.request(self.course, "GET", "/api/terms", token=token)
        self.assertIsInstance(terms["items"], list)

    def test_it_25_course_logout(self):
        """IT-25 · QUA-07、QUA-02、AUT-06、SEC-04　课程退出后五个入口拒绝旧令牌，中心会话有效。"""
        account, password = env("IT_USER"), env("IT_USER_PASSWORD")
        course = self.login(self.course, account, password, role="teacher")
        center = self.login(self.urls[0], account, password)
        self._check_same_user(center, course)
        self.logout(self.course, course)
        for base, backend in self._gateways():
            self._check_unauthenticated(base, backend, course)
        self._check_unauthenticated(self.course, QUERY_BACKENDS[-1], course)
        user = self.request(self.urls[0], "GET", "/auth/me", token=center)
        self.assertTrue(user["no"] == account, "中心会话未保留原身份")

    def test_it_26_student(self):
        """IT-26 · QUA-07、CHK-01、CHK-04、LOG-05　学生可查本人课程，无新增学期和查日志权限。"""
        token = self._course_identity("student", env("IT_STUDENT"), env("IT_STUDENT_PASSWORD"))
        for base in (*self.urls, self.course):
            for operation, expected in (("listStudentCourses", True), ("TC", False)):
                check = self.request(base, "GET", "/auth/api-permissions/" + operation, token=token)
                self.assertEqual(check["operationId"], operation)
                self.assertIs(check["allowed"], expected)
        courses = self.request(self.course, "GET", "/api/me/courses", token=token)
        self.assertIsInstance(courses["items"], list)
        self.request(self.course, "GET", "/api/audit-logs", token=token, status=403, raw=True)
        self.request(self.course, "GET", "/auth/audit-logs", token=token, status=403)
        self.logout(self.course, token)
        self.request(self.course, "GET", "/auth/me", token=token, status=401)
