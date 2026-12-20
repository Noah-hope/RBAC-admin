// 由官方 MongoDB 镜像在空目录中执行。MVC 仅使用 rbac 库的读写账号。
db.getSiblingDB("rbac").createUser({
  user: "rbac_log",
  pwd: require("fs").readFileSync("/run/secrets/rbac2_mongo_password", "utf8"),
  roles: [{ role: "readWrite", db: "rbac" }]
})
