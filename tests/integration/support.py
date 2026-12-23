"""集群测试共用的 HTTP 客户端。只访问显式配置的入口，不跟随重定向。"""

import http.client
import json
import os
import secrets
import unittest
from functools import cached_property
from urllib.parse import urlsplit


def env(name):
    value = os.getenv(name)
    if not value:
        raise unittest.SkipTest(f"未配置 {name}")
    return value


def endpoint(url):
    url = url.strip().rstrip("/")
    parts = urlsplit(url)
    if (parts.scheme not in ("http", "https") or not parts.hostname
            or parts.username is not None or parts.path or parts.query or parts.fragment):
        raise ValueError("入口须为不带账号、路径和查询参数的 HTTP(S) 地址")
    return url


class ClusterCase(unittest.TestCase):
    """一个方法独享一组登录会话。清理顺序与创建顺序相反。"""

    def setUp(self):
        if os.getenv("IT_RUN") != "1":
            self.skipTest("未启用真实入口测试")
        self.urls = tuple(endpoint(url) for url in env("IT_RBAC_URLS").split(","))
        self.assertEqual(len(self.urls), 4, "按 Structured、DDD、FullPower、组合入口的顺序提供四个地址")
        self.assertEqual(len(set(self.urls)), 4, "四个入口不能重复")
        self.base = self.urls[0]
        self.sessions = set()

    @cached_property
    def course(self):
        return endpoint(env("IT_COURSE_URL"))

    def request(self, base, method, path, *, token=None, body=None, status=200, backend=None, raw=False):
        url = urlsplit(base)
        connection = http.client.HTTPSConnection if url.scheme == "https" else http.client.HTTPConnection
        conn = connection(url.hostname, url.port, timeout=15)
        headers = {}
        if token is not None:
            headers["Authorization"] = "Bearer " + token
        data = None
        if body is not None:
            headers["Content-Type"] = "application/json"
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        try:
            conn.request(method, path, body=data, headers=headers)
            response = conn.getresponse()
            payload = response.read()
            # 诊断只展示路由、状态和分流结果，不输出请求体、凭证或身份资料。
            context = f"{method} {urlsplit(path).path}，入口 {url.netloc}"
            self.assertEqual(response.status, status, context)
            if backend is not None:
                self.assertEqual(response.getheader("X-RBAC-Backend"), backend, context)
            if status == 204:
                self.assertFalse(bool(payload), "204 响应应为空")
                return None
            return payload if raw else json.loads(payload)
        finally:
            conn.close()

    def sign_in(self, base, account, password, *, application="permission-center", role=None):
        if role is None:
            path = "/auth/login"
            body = {"username": account, "password": password, "systems": [application]}
        else:
            path = "/api/login"
            body = {"account": account, "password": password, "role": role}
        result = self.request(base, "POST", path, body=body)
        token = result["accessToken"]
        self.assertTrue(isinstance(token, str) and bool(token.strip()), "缺少有效的会话令牌")
        self.sessions.add(token)
        self.addCleanup(self._close_session, base, token)
        return result

    def login(self, base, account, password, **options):
        return self.sign_in(base, account, password, **options)["accessToken"]

    def logout(self, base, token):
        self.request(base, "POST", "/auth/logout", body={}, token=token, status=204)
        self.sessions.discard(token)

    def _close_session(self, base, token):
        if token in self.sessions:
            self.logout(base, token)


class IsolatedCase(ClusterCase):
    """允许建临时数据的隔离环境。每条用例使用自己的随机前缀。"""

    management_entry = 0

    def setUp(self):
        if os.getenv("IT_ISOLATED") != "1":
            self.skipTest("写入场景仅在专用隔离环境中运行")
        super().setUp()
        self.base = self.urls[self.management_entry]
        self.prefix = "it" + secrets.token_hex(5)
        self.admin = self.login(self.base, env("IT_ADMIN"), env("IT_ADMIN_PASSWORD"))

    def api(self, method, path, *, body=None, status=200, base=None, token=None):
        return self.request(base or self.base, method, path, body=body, status=status,
                            token=self.admin if token is None else token)

    @cached_property
    def root_id(self):
        roots = [d["id"] for d in self.api("GET", "/api/v1/departments") if d["parentId"] is None]
        self.assertEqual(len(roots), 1, "应当存在唯一根部门")
        return roots[0]
