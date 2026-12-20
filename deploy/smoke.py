"""在 Manager 本机验证登录、Nginx 分流、权限查询和退出，无第三方依赖。"""

import argparse
import getpass
import http.client
import json
import os


def request(port, path, *, body=None, token=None, status=200):
    headers = {}
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        headers["Content-Type"] = "application/json"
    method = "GET" if body is None else "POST"
    conn = http.client.HTTPConnection("127.0.0.1", port, timeout=15)
    try:
        conn.request(method, path, None if body is None else json.dumps(body), headers)
        response = conn.getresponse()
        data = response.read()
        print(f"{port} {method} {path} -> {response.status}")
        if response.status != status:
            raise SystemExit(f"预期 HTTP {status}，请检查服务日志和测试账号。")
        if status == 200 and path != "/healthz":
            return json.loads(data)
    finally:
        conn.close()


def verify(course):
    port = int(os.getenv("COURSE_HTTP_PORT", "8089") if course else os.getenv("RBAC_HTTP_PORT", "8088"))
    request(port, "/healthz")
    request(port, "/auth/me", status=401)
    if course:
        account = input("课程教师工号：").strip()
        login = "/api/login"
        body = {"account": account, "role": "teacher"}
    else:
        account = "admin"
        login = "/auth/login"
        body = {"username": account, "systems": ["permission-center"]}
    body["password"] = getpass.getpass("密码：")
    token = request(port, login, body=body)["accessToken"]
    try:
        user = request(port, "/auth/me", token=token)
        if user["no"] != account:
            raise SystemExit("返回的账号与登录账号不一致。")
        check = request(port, "/auth/permissions/application:login", token=token)
        if check["allowed"] is not True:
            raise SystemExit("当前账号没有应用登录权限。")
        operations = request(port, "/auth/api-permissions", token=token)["operationIds"]
        operation = operations[0] if operations else "unregistered"
        check = request(port, "/auth/api-permissions/" + operation, token=token)
        if check["allowed"] != bool(operations):
            raise SystemExit("接口列表和单项鉴权结果不一致。")
    finally:
        request(port, "/auth/logout", body={}, token=token, status=204)
    request(port, "/auth/me", token=token, status=401)
    print("登录、四个高频查询和会话注销验证通过。")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--course", action="store_true", help="通过课程前端验证教师登录")
    verify(parser.parse_args().course)
