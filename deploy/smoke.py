"""从 Manager 访问应用 Worker，验证登录、Nginx 分流、权限查询和退出。"""

import argparse
import getpass
import http.client
import json
import os
from urllib.parse import quote


def request(host, port, path, *, body=None, token=None, status=200, backend=None):
    headers = {}
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        headers["Content-Type"] = "application/json"
    method = "GET" if body is None else "POST"
    conn = http.client.HTTPConnection(host, port, timeout=15)
    try:
        conn.request(method, path, None if body is None else json.dumps(body), headers)
        response = conn.getresponse()
        data = response.read()
        actual = response.getheader("X-RBAC-Backend")
        print(f"{host}:{port} {method} {path} -> {response.status} {actual or ''}")
        if response.status != status:
            raise SystemExit(f"预期 HTTP {status}，请检查服务日志和测试账号。")
        if backend and actual != backend:
            raise SystemExit(f"预期 X-RBAC-Backend 为 {backend}，请检查 Nginx 分流。")
        if status == 200 and path != "/healthz":
            return json.loads(data)
    finally:
        conn.close()


def verify(host, port, mvc, query, account, password, course):
    request(host, port, "/healthz")
    request(host, port, "/auth/me", status=401, backend=query)
    if course:
        login = "/api/login"
        body = {"account": account, "role": "teacher"}
    else:
        login = "/auth/login"
        body = {"username": account, "systems": ["permission-center"]}
    body["password"] = password
    token = request(host, port, login, body=body, backend=None if course else mvc)["accessToken"]

    def read(path):
        return request(host, port, path, token=token, backend=query)

    try:
        user = read("/auth/me")
        if user["no"] != account:
            raise SystemExit("返回的账号与登录账号不一致。")
        check = read("/auth/permissions/application:login")
        if check["allowed"] is not True:
            raise SystemExit("当前账号没有应用登录权限。")
        operations = read("/auth/api-permissions")["operationIds"]
        operation = operations[0] if operations else "unregistered"
        check = read("/auth/api-permissions/" + quote(operation, safe=""))
        if check["allowed"] != bool(operations):
            raise SystemExit("接口列表和单项鉴权结果不一致。")
    finally:
        request(host, port, "/auth/logout", body={}, token=token, status=204, backend=mvc)
    request(host, port, "/auth/me", token=token, status=401, backend=query)
    print("登录、四个高频查询和会话注销验证通过。")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--course", action="store_true", help="通过课程前端验证教师登录")
    course = parser.parse_args().course
    host_var = "COURSE_HOST" if course else "RBAC_HOST"
    host = os.getenv(host_var)
    if not host:
        parser.error(f"请先加载 .env 并设置 {host_var} 为目标 Worker 地址")

    fullpower = "mvc-fullpower:8080"
    webflux = "webflux:8081"
    if course:
        targets = [(os.getenv("COURSE_HTTP_PORT", "8089"), fullpower, webflux)]
        account = input("课程教师工号：").strip()
    else:
        targets = [
            (os.getenv("RBAC_STRUCTURED_PORT", "8088"), "mvc-structured:8080", "mvc-structured:8080"),
            (os.getenv("RBAC_DDD_PORT", "8089"), "mvc-ddd:8080", "mvc-ddd:8080"),
            (os.getenv("RBAC_FULLPOWER_PORT", "8090"), fullpower, fullpower),
            (os.getenv("RBAC_WEBFLUX_PORT", "8091"), fullpower, webflux),
        ]
        account = "admin"
    password = getpass.getpass(f"{host} 上 {account} 的密码：")
    for port, mvc, query in targets:
        verify(host, int(port), mvc, query, account, password, course)


if __name__ == "__main__":
    main()
