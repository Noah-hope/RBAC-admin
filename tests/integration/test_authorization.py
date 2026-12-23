"""隔离环境授权联调。通过管理接口复查持久化结果，数据库原表仍按测试文档单独核验。"""

from fixtures import BATCH, CENTER, DEPARTMENTS, ROLES, RULES, USERS, DirectoryCase


class AuthorizationTests(DirectoryCase):
    def test_it_08_department_scope(self):
        """IT-08 · ACC-04、USR-02、USR-05、ASN-06、ERR-03。跨部门调动后，原会话不得越界或部分授权。"""
        a = self.department("a", self.root_id)
        child = self.department("child", a)
        peer = self.department("peer", self.root_id)
        permissions = self.permission_ids(CENTER, "application:login", "user:view", "assignment:view", "assignment:batch")
        manager = self.role("manager", permissions)
        target = self.role("target")
        self.assign(self.user("manager", a), [manager])
        inside, moved = self.user("b", a), self.user("c", child)
        token = self.login(self.base, self.prefix + "manager", self.password)
        path = f"{USERS}/{moved}"
        self.assertEqual(self.api("GET", path, token=token)["departmentId"], child)
        self.api("PUT", path, body=self.profile("c", peer))
        self.assertEqual(self.api("GET", path)["departmentId"], peer)
        denied = self.api("GET", path, token=token, status=403)
        self.assertEqual(denied["code"], "FORBIDDEN")
        body = {"userIds": [inside, moved], "roleIds": [target], "action": "GRANT"}
        denied = self.api("POST", BATCH, token=token, body=body, status=403)
        self.assertEqual(denied["code"], "FORBIDDEN")
        self.assert_roles(inside, [])
        self.assert_roles(moved, [])

    def test_it_09_batch_limit(self):
        """IT-09 · UR-01、CST-05、ASN-05、ASN-06、ERR-05、QUA-01。仅余一席时整批拒绝，重复增撤只返回实际变更。"""
        role = self.role("limit")
        a, b = self.user("a"), self.user("b")
        rule = self.rule("UR", "CARDINALITY", memberId=role, maxCount=1)
        grant = {"userIds": [a, b], "roleIds": [role], "action": "GRANT"}
        for base in self.urls[:3]:
            with self.subTest(entry=base):
                error = self.api("POST", BATCH, base=base, body=grant, status=409)
                self.assert_violation(error, rule)
                self.assert_roles(a, [])
                self.assert_roles(b, [])
                for body, saved in [({**grant, "userIds": [b]}, [role]),
                                    ({**grant, "action": "REVOKE"}, [])]:
                    for changed in ([b], []):
                        result = self.api("POST", BATCH, body=body, base=base)
                        self.assertEqual(result["changedUserIds"], changed)
                        self.assert_roles(a, [])
                        self.assert_roles(b, saved)

    def test_it_10_inherited_roles(self):
        """IT-10 · UR-02、UR-03、EFF-01、CST-09、QUA-01。继承的 A 与 B 互斥，也能满足 D 的前置条件。"""
        a, b = self.role("a"), self.role("b")
        c, d = self.role("c", parents=[a]), self.role("d")
        user = self.user("u")
        mutex = self.rule("UR", "MUTEX", memberIds=[a, b])
        co = self.rule("UR", "COOCCURRENCE", dependentId=d, requiredIds=[a])
        for base in self.urls[:3]:
            with self.subTest(entry=base):
                self.assign(user, [])
                for roles, rule in [([b, c], mutex), ([d], co)]:
                    error = self.api("PUT", f"{USERS}/{user}/roles", base=base,
                                     body={"roleIds": roles}, status=409)
                    self.assert_violation(error, rule)
                    self.assert_roles(user, [])
                self.api("PUT", f"{USERS}/{user}/roles", base=base, body={"roleIds": [d, c]})
                self.assert_roles(user, [d, c])
                roles = self.api("GET", f"{USERS}/{user}/authorization")["roles"]
                self.assertCountEqual([r["roleId"] for r in roles if r["effective"]], [a, c, d])

    def test_it_11_direct_permission_limit(self):
        """IT-11 · RP-01、CST-05、CST-09、QUA-01。继承不占名额，停用不释放名额，撤销直接授权才释放。"""
        p = self.permission(self.application(), "p")
        first, second = self.role("first", [p]), self.role("second")
        rule = self.rule("RP", "CARDINALITY", memberId=p, maxCount=1)
        for base in self.urls[:3]:
            with self.subTest(entry=base):
                self.configure(second)
                self.assert_violation(self.configure(second, [p], base=base, status=409), rule)
                self.assert_grants(second)
                self.configure(second, parents=[first], base=base)
                self.assert_grants(second, parents=[first])
                grants = self.api("GET", f"{ROLES}/{second}/authorization")["permissions"]
                self.assertEqual([g["permissionId"] for g in grants if g["effective"]], [p])

        fullpower = self.urls[2]
        self.configure(second)
        path = f"{ROLES}/{first}/status"
        self.api("PATCH", path, body={"status": "DISABLED"}, base=fullpower)
        self.assert_violation(self.configure(second, [p], base=fullpower, status=409), rule)
        self.assert_grants(second)
        self.api("PATCH", path, body={"status": "ACTIVE"}, base=fullpower)
        self.configure(first, base=fullpower)
        self.configure(second, [p], base=fullpower)
        self.assert_grants(first)
        self.assert_grants(second, [p])

    def test_it_12_permission_rules(self):
        """IT-12 · RP-02、RP-03、EFF-02、QUA-01。继承 P 和直接授予 Q 冲突，授予 R 时必须同时具备 Q。"""
        app = self.application()
        p, q, r = [self.permission(app, code) for code in ("p", "q", "r")]
        parent, target = self.role("parent", [p]), self.role("target")
        mutex = self.rule("RP", "MUTEX", memberIds=[p, q])
        co = self.rule("RP", "COOCCURRENCE", dependentId=r, requiredIds=[q])
        for base in self.urls[:3]:
            with self.subTest(entry=base):
                self.configure(target)
                error = self.configure(target, [q], [parent], base=base, status=409)
                self.assert_violation(error, mutex)
                self.assert_grants(target)
                self.assert_violation(self.configure(target, [r], base=base, status=409), co)
                self.assert_grants(target)
                self.configure(target, [r, q], base=base)
                self.assert_grants(target, [r, q])

    def test_it_15_two_permissions_one_api(self):
        """IT-15 · API-04、PER-05、CHK-02、CHK-03、CHK-04、EFF-02、QUA-03。P 或 Q 之一有效即可调用，清单只出现一次。"""
        app = self.application()
        login, p, q = [self.permission(app, code) for code in ("application:login", "p", "q")]
        self.linked_api(app, p, q)
        role = self.role("reader", [login, p, q])
        self.assign(self.user("reader"), [role])
        token = self.login(self.base, self.prefix + "reader", self.password, application=self.prefix)
        # 使用同一令牌，写后先查 WebFlux，再查三套 MVC，避免只验证其中一个入口。
        self.check_access(token, True, True)
        for granted in ([q], [], [p], [p, q]):
            self.configure(role, [login, *granted])
            self.check_access(token, p in granted, q in granted)
        self.api("PATCH", f"{app}/permissions/{p}/status", body={"status": "DISABLED"})
        self.check_access(token, False, True)

    def check_access(self, token, p, q):
        for base in (self.urls[3], *self.urls[:3]):
            with self.subTest(entry=base, p=p, q=q):
                for code, expected in [("p", p), ("q", q)]:
                    decision = self.api("GET", f"/auth/permissions/{code}", base=base, token=token)
                    self.assertIs(decision["allowed"], expected)
                operations = self.api("GET", "/auth/api-permissions", base=base, token=token)
                self.assertEqual(operations["operationIds"], ["listItems"] if p or q else [])
                single = self.api("GET", "/auth/api-permissions/listItems", base=base, token=token)
                self.assertIs(single["allowed"], p or q)

    def test_it_16_unique_and_referenced(self):
        """IT-16 · ORG-04、USR-03、USR-07、APP-05、PER-06、API-03、API-06、ROL-08、CST-04、ERR-05。拒绝重复写入及删除被引用的资源。"""
        app = self.application()
        login, p, q = [self.permission(app, code) for code in ("application:login", "p", "q")]
        api = self.linked_api(app, p, q)
        role = self.role("reader", [login, p])
        department = self.department("dept", self.root_id)
        user = self.user("reader", department)
        self.assign(user, [role])
        rule = self.rule("UR", "CARDINALITY", memberId=self.role("quota"), maxCount=1)
        token = self.login(self.base, self.prefix + "reader", self.password, application=self.prefix)
        duplicate = {**self.profile("reader", department), "initialPassword": self.password}
        self.assertEqual(self.api("POST", USERS, body=duplicate, status=409)["code"], "CONFLICT")
        for operation, path in [("listItems", "/other"), ("other", "/items")]:
            body = {"operationId": operation, "httpMethod": "GET", "path": path, "permissionIds": []}
            error = self.api("POST", f"{app}/apis", body=body, status=409)
            self.assertEqual(error["code"], "CONFLICT")
        self.assertEqual(self.api("GET", f"{app}/apis")["total"], 1)
        for path in [f"{DEPARTMENTS}/{department}", f"{USERS}/{user}", f"{ROLES}/{role}",
                     app, f"{app}/permissions/{q}", api, f"{RULES}/{rule}"]:
            self.assertEqual(self.api("DELETE", path, status=409)["code"], "CONFLICT")
        self.assert_roles(user, [role])
        self.assertCountEqual(self.api("GET", api)["permissionIds"], [p, q])
        self.check_access(token, True, False)
