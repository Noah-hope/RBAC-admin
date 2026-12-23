"""隔离环境临时目录数据。只清理本次创建并登记的资源。"""

from functools import partial
from secrets import token_urlsafe

from support import IsolatedCase


USERS = "/api/v1/users"
ROLES = "/api/v1/roles"
DEPARTMENTS = "/api/v1/departments"
APPS = "/api/v1/applications"
RULES = "/api/v1/constraints"
BATCH = "/api/v1/user-role-assignments"
CENTER = "permission-center"
COURSE = "course-project-management"


class DirectoryCase(IsolatedCase):
    def setUp(self):
        super().setUp()
        self.password = token_urlsafe(24)
        self.role_names = {}
        self.before_delete = {}

    def create(self, collection, body):
        # 只登记 201 返回的编号，按依赖关系逆序清理，不通过名称查找和删除。
        resource_id = self.api("POST", collection, body=body, status=201)["id"]
        path = f"{collection}/{resource_id}"
        self.before_delete[path] = None
        self.addCleanup(self._cleanup_resource, path)
        return resource_id

    def _cleanup_resource(self, path):
        if path in self.before_delete:
            self.remove(path)

    def remove(self, path, *, invalidated=()):
        """先解除引用再删除。已由删除操作注销的会话不再重复退出。"""
        release = self.before_delete[path]
        if release:
            release()
        self.api("DELETE", path, status=204)
        del self.before_delete[path]
        self.sessions.difference_update(invalidated)
        self.api("GET", path, status=404)

    def department(self, suffix, parent):
        return self.create(DEPARTMENTS, {"name": self.prefix + suffix, "parentId": parent})

    def profile(self, suffix, department):
        return {"username": self.prefix + suffix, "name": self.prefix + suffix,
                "phone": "10000", "departmentId": department}

    def user(self, suffix, department=None):
        profile = self.profile(suffix, department or self.root_id)
        user = self.create(USERS, {**profile, "initialPassword": self.password})
        self.before_delete[f"{USERS}/{user}"] = partial(self.assign, user, [])
        return user

    def assign(self, user, roles):
        self.api("PUT", f"{USERS}/{user}/roles", body={"roleIds": roles})

    def assert_roles(self, user, expected):
        self.assertCountEqual(self.api("GET", f"{USERS}/{user}")["roleIds"], expected)

    def role_body(self, suffix, permissions=(), parents=()):
        return {"name": self.prefix + suffix, "description": "",
                "permissionIds": list(permissions), "parentRoleIds": list(parents)}

    def role(self, suffix, permissions=(), parents=()):
        role = self.create(ROLES, self.role_body(suffix, permissions, parents))
        self.role_names[role] = suffix
        self.before_delete[f"{ROLES}/{role}"] = partial(self.configure, role)
        return role

    def configure(self, role, permissions=(), parents=(), *, base=None, status=200):
        body = self.role_body(self.role_names[role], permissions, parents)
        return self.api("PUT", f"{ROLES}/{role}", body=body, base=base, status=status)

    def assert_grants(self, role, permissions=(), parents=()):
        saved = self.api("GET", f"{ROLES}/{role}")
        self.assertCountEqual(saved["permissionIds"], permissions)
        self.assertCountEqual(saved["parentRoleIds"], parents)

    def rule(self, target, kind, **fields):
        rule = self.create(RULES, {"name": self.prefix + kind, "targetType": target,
                                   "kind": kind, **fields})
        self.before_delete[f"{RULES}/{rule}"] = partial(
            self.api, "PATCH", f"{RULES}/{rule}/status", body={"status": "DISABLED"})
        return rule

    def assert_violation(self, error, rule):
        self.assertEqual(error["code"], "CONSTRAINT_VIOLATION")
        self.assertIn(rule, [v["ruleId"] for v in error["violations"]])

    def application(self):
        app = self.create(APPS, {"code": self.prefix, "name": self.prefix})
        return f"{APPS}/{app}"

    def permission_ids(self, application, *codes):
        """按应用读取已登记的权限；临时角色仅引用这些编号，不改变原配置。"""
        apps = {item["code"]: item["id"] for item in self.api("GET", APPS)}
        self.assertIn(application, apps, "隔离环境缺少预置应用")
        path = f"{APPS}/{apps[application]}/permissions"
        active = {p["code"]: p["id"] for p in self.api("GET", path) if p["status"] == "ACTIVE"}
        self.assertFalse(set(codes) - active.keys(), "预置权限缺失或未启用")
        return [active[code] for code in codes]

    def permission(self, app, code):
        return self.create(f"{app}/permissions", {
            "name": code, "code": code, "type": "BUTTON", "parentId": None, "apiIds": [],
        })

    def linked_api(self, app, p, q):
        config = {"operationId": "listItems", "httpMethod": "GET", "path": "/items"}
        api = self.create(f"{app}/apis", {**config, "permissionIds": [p, q]})
        path = f"{app}/apis/{api}"
        self.before_delete[path] = partial(self.api, "PUT", path, body={**config, "permissionIds": []})
        return path
