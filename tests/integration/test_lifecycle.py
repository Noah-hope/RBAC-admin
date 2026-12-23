"""隔离环境的账号、应用和身份目录测试。只使用当前用例创建的用户及会话。"""

from fixtures import CENTER, COURSE, DEPARTMENTS, ROLES, USERS, DirectoryCase


class LifecycleTests(DirectoryCase):
    def session(self, suffix, application=CENTER):
        return self.login(self.base, self.prefix + suffix, self.password, application=application)

    def assert_login_denied(self, suffix, application=CENTER, *, wrong_password=False):
        credentials = {
            "username": self.prefix + suffix,
            "password": self.password + "!" if wrong_password else self.password,
            "systems": [application],
        }
        error = self.request(self.base, "POST", "/auth/login", body=credentials,
                             status=401 if wrong_password else 403)
        self.assertEqual(error["code"], "UNAUTHENTICATED" if wrong_password else "FORBIDDEN")
        self.assertNotIn("accessToken", error)

    def assert_identity(self, token, suffix, *, base=None):
        me = self.api("GET", "/auth/me", token=token, base=base)
        self.assertTrue(me["no"] == self.prefix + suffix, "返回的身份与登录账号不一致")

    def test_it_04_disable_account(self):
        """IT-04 · AUT-02、AUT-04、AUT-05、USR-06、QUA-03。停用甲使两个应用的旧会话同时失效，乙不受影响。"""
        app = self.application()
        login = self.permission(app, "application:login")
        center = self.permission_ids(CENTER, "application:login")
        role = self.role("member", [*center, login])
        a, b = self.user("a"), self.user("b")
        self.assign(a, [role])
        self.assign(b, [role])
        first, second, other = self.session("a"), self.session("a", self.prefix), self.session("b")
        path = f"{USERS}/{a}/status"
        for token in (first, second):
            self.assert_identity(token, "a")
        try:
            self.api("PATCH", path, base=self.urls[1], body={"status": "DISABLED"})
            self.assert_login_denied("a")
            self.assert_login_denied("a", self.prefix)
            for base in self.urls:
                for token in (first, second):
                    self.api("GET", "/auth/me", token=token, base=base, status=401)
                self.assert_identity(other, "b", base=base)
        finally:
            # 即使中途断言失败，也须先恢复账号，才能正常退出两份会话。
            self.api("PATCH", path, base=self.urls[0], body={"status": "ACTIVE"})
        for token in (first, second):
            self.assert_identity(token, "a")

    def test_it_05_disable_application(self):
        """IT-05 · APP-03、APP-04、AUT-05、ACC-06。停用应用使原会话暂时失效，仅撤销登录权限则保留业务访问。"""
        app = self.application()
        login, p, q = [self.permission(app, code) for code in ("application:login", "p", "q")]
        self.linked_api(app, p, q)
        center = self.permission_ids(CENTER, "application:login")
        role = self.role("member", [*center, login, p])
        self.assign(self.user("b"), [role])
        original, other = self.session("b", self.prefix), self.session("b")
        queries = ["/auth/me", "/auth/permissions/application:login",
                   "/auth/api-permissions", "/auth/api-permissions/listItems"]
        baseline = [self.api("GET", path, token=original) for path in queries]
        self.assertIs(baseline[1]["allowed"], True)
        self.assertIs(baseline[3]["allowed"], True)
        try:
            self.api("PATCH", f"{app}/status", body={"status": "DISABLED"})
            self.assert_login_denied("b", self.prefix)
            for base in self.urls:
                for path in queries:
                    self.api("GET", path, token=original, base=base, status=401)
                self.assert_identity(other, "b", base=base)
        finally:
            self.api("PATCH", f"{app}/status", body={"status": "ACTIVE"})
        for base in self.urls:
            for path, expected in zip(queries, baseline):
                actual = self.api("GET", path, token=original, base=base)
                if path == "/auth/me":
                    for field in ("roles", "permissions"):
                        self.assertCountEqual(actual[field], expected[field])
                    for field in ("no", "name", "subject"):
                        self.assertTrue(actual[field] == expected[field], f"恢复应用后身份字段 {field} 变化")
                else:
                    self.assertEqual(actual, expected)
        self.configure(role, [*center, p])
        self.assert_login_denied("b", self.prefix)
        for base in self.urls:
            denied = self.api("GET", queries[1], token=original, base=base)
            retained = self.api("GET", queries[3], token=original, base=base)
            self.assertIs(denied["allowed"], False)
            self.assertIs(retained["allowed"], True)

    def test_it_06_initial_profile(self):
        """IT-06 · USR-03、USR-04、SEC-01、SEC-02、AUT-02、ERR-02、ERR-03。验证授权、密码错误和资料回显，存储值另查。"""
        role = self.role("login", self.permission_ids(CENTER, "application:login"))
        a, b = self.user("a"), self.user("b")
        for user, suffix in ((a, "a"), (b, "b")):
            self.assert_roles(user, [])
            self.assert_login_denied(suffix)
        self.assign(a, [role])
        self.assert_login_denied("a", wrong_password=True)
        self.assert_identity(self.session("a"), "a")
        detail = self.api("GET", f"{USERS}/{a}")
        self.assertEqual(detail["status"], "ACTIVE")
        self.assertEqual(detail["roleIds"], [role])
        for field, expected in self.profile("a", self.root_id).items():
            self.assertTrue(detail[field] == expected, f"资料字段 {field} 与录入值不符")
        self.assertFalse(any("password" in key.lower() for key in detail), "详情包含密码字段")

    def test_it_07_directory(self):
        """IT-07 · DIR-01、DIR-02、DIR-03、ACC-05、ERR-04。授权后从课程入口查看直属名单，调出、停用与删除分别复查。"""
        course = self.course
        login, menu, lookup = self.permission_ids(COURSE, "application:login", "MTE", "UL")
        reader = self.role("reader", [login])
        parent = self.department("parent", self.root_id)
        child = self.department("child", parent)
        self.assign(self.user("a"), [reader])
        b, c = self.user("b", parent), self.user("c", child)
        token = self.session("a", COURSE)

        def directory(path, status=200):
            return self.api("GET", "/auth/" + path, base=course, token=token, status=status)

        directory(f"users/{b}", 403)
        self.configure(reader, [login, menu, lookup])
        identity = directory(f"users/{b}")
        self.assertSetEqual(set(identity), {"userId", "no", "name"})
        self.assertEqual(identity["userId"], str(b))
        self.assertTrue(identity["no"] == identity["name"] == self.prefix + "b")
        branches = directory(f"departments?parentId={self.root_id}&keyword={self.prefix}")
        self.assertEqual(branches["total"], 1)
        self.assertEqual(branches["items"][0]["id"], parent)
        self.assertIs(branches["items"][0]["hasChildren"], True)
        self.assertEqual(directory(f"departments?parentId={child}")["total"], 0)
        members = f"departments/{parent}/users"
        self.assertEqual([item["userId"] for item in directory(members)["items"]], [str(b)])
        self.api("PUT", f"{USERS}/{c}", body=self.profile("c", self.root_id))
        self.api("PATCH", f"{USERS}/{b}/status", body={"status": "DISABLED"})
        self.assertEqual([item["userId"] for item in directory(members)["items"]], [str(b)])
        self.assertEqual(directory(f"departments/{child}/users")["total"], 0)
        self.remove(f"{USERS}/{c}")
        self.remove(f"{DEPARTMENTS}/{child}")
        directory(f"users/{c}", 404)
        directory(f"departments/{child}/users", 404)

    def test_it_14_query_isolation(self):
        """IT-14 · ACC-02、ACC-06、OWN-01、OWN-02、CHK-02、CHK-04、QUA-03。交替切换用户、应用和查询标识，核对授权隔离。"""
        login, own = self.permission_ids(CENTER, "application:login", "permission:viewOwn")
        course = self.permission_ids(COURSE, "application:login", "MTR", "MTRC", "TC")
        reader = self.role("reader", [login, own, *course])
        member = self.role("member", [login])
        self.assign(self.user("a"), [reader])
        self.assign(self.user("b"), [member])
        a, b, course_token = self.session("a"), self.session("b"), self.session("a", COURSE)
        preview = f"/api/v1/me/application-access?applicationCode={COURSE}&operationId=TC"
        for base in self.urls:
            with self.subTest(entry=base):
                for token, status in [(a, 200), (b, 403), (a, 200)]:
                    self.api("GET", "/api/v1/me/permissions", base=base, token=token, status=status)
                    result = self.api("GET", preview, base=base, token=token, status=status)
                    if status == 200:
                        self.assertIs(result["loginAllowed"], True)
                        self.assertEqual(result["operationIds"], ["TC"])
                for token, allowed in [(course_token, True), (a, False), (course_token, True)]:
                    for path in ("/auth/permissions/TC", "/auth/api-permissions/TC"):
                        self.assertIs(self.api("GET", path, base=base, token=token)["allowed"], allowed)
                    unknown = self.api("GET", "/auth/api-permissions/" + self.prefix, base=base, token=token)
                    self.assertIs(unknown["allowed"], False)

    def test_it_17_delete_sessions(self):
        """IT-17 · APP-05、USR-07、ERR-04、SEC-04。删除应用只注销目标应用的会话，删除用户后其全部会话失效。"""
        app = self.application()
        login, p, q = [self.permission(app, code) for code in ("application:login", "p", "q")]
        api = self.linked_api(app, p, q)
        center = self.role("center", self.permission_ids(CENTER, "application:login"))
        temp = self.role("temp", [login, p])
        a, b = self.user("a"), self.user("b")
        self.assign(a, [center])
        self.assign(b, [center, temp])
        first = self.session("a")
        other, another = self.session("b"), self.session("b")
        temporary = self.session("b", self.prefix)
        self.assign(b, [center])
        self.remove(f"{ROLES}/{temp}")
        self.remove(api)
        for permission in (login, p, q):
            self.remove(f"{app}/permissions/{permission}")
        self.assert_identity(temporary, "b")
        self.remove(app, invalidated=[temporary])
        self.api("GET", "/auth/me", token=temporary, status=401)
        self.assert_identity(other, "b")
        self.assert_identity(another, "b")
        self.remove(f"{USERS}/{a}", invalidated=[first])
        self.assert_identity(other, "b")
        self.remove(f"{USERS}/{b}", invalidated=[other, another])
        for token in (first, other, another):
            for path in ("/auth/me", "/auth/permissions/application:login",
                         "/auth/api-permissions", "/auth/api-permissions/listUsers"):
                self.api("GET", path, token=token, status=401)
