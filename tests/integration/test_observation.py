"""制造可在 Redis、MongoDB、MySQL 中复核的场景。这里只断言从应用接口看到的结果。"""

from functools import partial

from fixtures import CENTER, COURSE, DEPARTMENTS, USERS, DirectoryCase


class ObservationTests(DirectoryCase):
    def test_it_13_query_consistency(self):
        """IT-13 · QUA-03　让四个入口依次复用同一会话。命中、密文和过期时间由 Redis 侧核对。"""
        grants = self.permission_ids(CENTER, "application:login", "permission:viewOwn")
        role = self.role("cache", grants)
        user = self.user("cache")
        self.assign(user, [role])
        token = self.login(self.base, self.prefix + "cache", self.password)

        def queries(base):
            def get(path):
                return self.api("GET", "/auth/" + path, base=base, token=token)

            identity = get("me")
            self.assertTrue(identity["no"] == self.prefix + "cache", "查询返回了其他账号")
            self.assertIs(get("permissions/permission:viewOwn")["allowed"], True)
            operations = get("api-permissions")["operationIds"]
            self.assertIn("getMyAuthorization", operations)
            self.assertNotIn("getMyPermissions", operations)
            self.assertIs(get("api-permissions/getMyPermissions")["allowed"], False)
            return set(identity["permissions"]), operations

        initial = queries(self.base)
        for base in (self.urls[3], self.urls[1], self.urls[2], self.base):
            self.assertEqual(queries(base), initial)

    def test_it_18_internal_events(self):
        """IT-18 · LOG-08、QUA-04　生成成功、失败两种登录和部门操作，复查删除被拒后的部门。"""
        role = self.role("events", self.permission_ids(CENTER, "application:login"))
        department = self.department("events", self.root_id)
        user = self.user("events", department)
        self.assign(user, [role])
        account = self.prefix + "events"
        self.login(self.base, account, self.password)
        body = {"username": account, "password": self.password + "x", "systems": [CENTER]}
        error = self.request(self.base, "POST", "/auth/login", body=body, status=401)
        self.assertEqual(error["code"], "UNAUTHENTICATED")
        path = f"{DEPARTMENTS}/{department}"
        denied = self.api("DELETE", path, status=409)
        self.assertEqual(denied["code"], "CONFLICT")
        self.assertEqual(self.api("GET", path)["id"], department)

    def test_it_24_last_course_grant(self):
        """IT-24 · QUA-03、CHK-03、CHK-04、OWN-02　撤去最后一个 TC 来源后原课程令牌与中心预览同时拒绝。"""
        login, own = self.permission_ids(CENTER, "application:login", "permission:viewOwn")
        course, menu, create, tc = self.permission_ids(COURSE, "application:login", "MTR", "MTRC", "TC")
        basic = self.role("menus", [login, own, course, menu, create])
        first = self.role("first", [menu, tc])
        second = self.role("second", [menu, tc])
        self.assign(self.user("teacher"), [basic, first, second])
        account = self.prefix + "teacher"
        center_token = self.login(self.base, account, self.password)
        course_token = self.login(self.base, account, self.password, application=COURSE)
        preview = f"/api/v1/me/application-access?applicationCode={COURSE}&operationId=TC"

        def check(expected):
            for base in (self.urls[3], *self.urls[:3]):
                allowed = self.api("GET", "/auth/api-permissions/TC", token=course_token, base=base)
                listing = self.api("GET", "/auth/api-permissions", token=course_token, base=base)
                own_access = self.api("GET", preview, token=center_token, base=base)
                self.assertIs(allowed["allowed"], expected)
                self.assertEqual(listing["operationIds"].count("TC"), int(expected))
                self.assertEqual(own_access["operationIds"], ["TC"] if expected else [])

        check(True)
        self.configure(first, [menu], base=self.urls[0])
        check(True)
        self.configure(second, [menu], base=self.urls[1])
        check(False)
        self.configure(first, [menu, tc], base=self.urls[2])
        check(True)

    def test_it_28_refresh_after_revoke(self):
        """IT-28 · ACC-02、OWN-01、USR-06　本人查询随授权、撤权而改变，停用后同一会话不能恢复身份。"""
        login, own, apps = self.permission_ids(CENTER, "application:login", "permission:viewOwn", "application:view")
        role = self.role("viewer", [login])
        user = self.user("viewer")
        self.assign(user, [role])
        token = self.login(self.base, self.prefix + "viewer", self.password)
        path = "/api/v1/me/permissions"
        self.api("GET", path, token=token, status=403)
        self.configure(role, [login, own, apps])
        detail = self.api("GET", path, token=token)
        self.assertEqual({p["code"] for p in detail["permissions"]},
                         {"application:login", "permission:viewOwn", "application:view"})
        self.configure(role, [login])
        me = self.api("GET", "/auth/me", token=token, base=self.urls[3])
        self.assertEqual(me["permissions"], ["application:login"])
        self.api("GET", path, token=token, status=403)
        try:
            self.api("PATCH", f"{USERS}/{user}/status", body={"status": "DISABLED"})
            self.api("GET", "/auth/me", token=token, base=self.urls[3], status=401)
        finally:
            self.api("PATCH", f"{USERS}/{user}/status", body={"status": "ACTIVE"})

    def test_it_29_reuse_api_after_conflict(self):
        """IT-29 · API-04、API-05、PER-02　权限重名后新接口仍独立存在，改名重试建立双向关联。"""
        app = self.application()
        self.permission(app, "existing")
        api = {"operationId": "lookup", "httpMethod": "GET", "path": "/lookup", "permissionIds": []}
        api_id = self.create(app + "/apis", api)
        path = f"{app}/apis/{api_id}"
        grants = app + "/permissions"
        permission = {"name": "查询", "code": "existing", "type": "BUTTON", "parentId": None,
                      "apiIds": [api_id]}
        self.api("POST", grants, body=permission, status=409)
        self.assertEqual(self.api("GET", path)["permissionIds"], [])
        self.assertEqual(len(self.api("GET", grants)), 1)
        permission["code"] = "lookup"
        permission_id = self.create(grants, permission)
        saved = f"{grants}/{permission_id}"
        self.before_delete[saved] = partial(self.api, "PUT", saved, body={**permission, "apiIds": []})
        self.assertEqual(self.api("GET", app + "/apis")["total"], 1)
        self.assertEqual(self.api("GET", saved)["apiIds"], [api_id])
        self.assertEqual(self.api("GET", path)["permissionIds"], [permission_id])
