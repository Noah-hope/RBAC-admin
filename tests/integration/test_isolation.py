"""隔离环境专项检查。操作员负责环境状态，脚本只发 HTTP 请求。"""

import os
import sys
import unittest

from support import IsolatedCase, env


class IndependentServicesTests(IsolatedCase):
    # 整个 MVC 阶段只依赖 FullPower，包括登录、查询根部门和退出。
    management_entry = 2

    @unittest.skipUnless(os.getenv("IT_MANUAL") == "32" and sys.stdin.isatty(),
                         "仅在交互终端手动选择 IT-32 时运行")
    def test_it_32_independent_services(self):
        """IT-32 · QUA-02、QUA-06　切换服务前后，用原令牌核对两端独立读取的数据。"""
        mvc, flux = self.urls[2:]
        paths = ["/auth/me", "/auth/permissions/application:login",
                 "/auth/api-permissions", "/auth/api-permissions/listUsers"]

        def snapshot(base, backend):
            results = [self.request(base, "GET", path, token=self.admin, backend=backend) for path in paths]
            for field in ("roles", "permissions"):
                results[0][field] = sorted(results[0][field])
            self.assertIs(results[1]["allowed"], True)
            self.assertIs(results[3]["allowed"], "listUsers" in results[2]["operationIds"])
            return results

        departments = "/api/v1/departments"
        created = self.api("POST", departments, base=mvc, status=201,
                           body={"name": self.prefix, "parentId": self.root_id})
        self.addCleanup(self.api, "DELETE", f"{departments}/{created['id']}", base=mvc, status=204)
        before = snapshot(mvc, "mvc-fullpower:8080")
        try:
            input("请在隔离环境中切换到只有 WebFlux 的状态，确认数据源就绪后按回车。")
            after = snapshot(flux, "webflux:8081")
            self.assertTrue(before == after, "切换服务后，同一令牌的四项查询结果不一致")
        finally:
            input("请复核缓存并恢复 MVC，确认入口可用后按回车，以清理临时部门和本次会话。")


class IntegrityTests(IsolatedCase):
    @unittest.skipUnless(os.getenv("IT_MANUAL") == "35", "需预备隔离样本并指定 IT-35")
    def test_it_35_integrity_response(self):
        """IT-35 · SEC-03、ERR-06　逐项检查已准备的异常样本或恢复后的样本，不修改校验字段。"""
        sample = env("IT_SAMPLE")
        self.assertIn(sample, ("profile", "user_roles", "role_permissions"))
        kind = "roles" if sample == "role_permissions" else "users"
        item_id = int(env("IT_SAMPLE_ID"))
        self.assertGreater(item_id, 0)
        state = env("IT_SAMPLE_STATE")
        self.assertIn(state, ("invalid", "restored"))
        url = f"/api/v1/{kind}/{item_id}"
        if state == "restored":
            self.assertEqual(self.api("GET", url)["id"], item_id)
            return
        problem = self.api("GET", url, status=500)
        self.assertEqual(problem["code"], "INTERNAL_ERROR")
        self.assertEqual(problem["status"], 500)
        sensitive = {"name", "phone", "username", "roleIds", "permissionIds", "passwordHash"}

        def check_fields(value):
            if isinstance(value, dict):
                self.assertFalse(sensitive.intersection(value), "错误响应包含资料或授权明细")
                for child in value.values():
                    check_fields(child)
            elif isinstance(value, list):
                for child in value:
                    check_fields(child)

        check_fields(problem)
