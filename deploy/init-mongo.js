// MongoDB 镜像首次初始化空数据目录时执行。再次执行时保留已有账号、日志和序号。
const rbac = db.getSiblingDB("rbac")
if (!rbac.getUser("rbac_log")) {
  rbac.createUser({
    user: "rbac_log",
    pwd: require("fs").readFileSync("/run/secrets/rbac2_mongo_password", "utf8"),
    roles: [{ role: "readWrite", db: "rbac" }]
  })
}

const collections = rbac.getCollectionNames()
for (const name of ["operation_logs", "counters"]) {
  if (!collections.includes(name)) {
    rbac.createCollection(name)
  }
}

// MVC 先递增再取号，第一条日志编号为 1。seq 必须是 BSON Int64。
rbac.counters.updateOne(
  { _id: "operation_logs" },
  { $setOnInsert: { seq: NumberLong("0") } },
  { upsert: true }
)

// 与 OperationLogDocument 的复合索引一致。内部日志不参与请求去重。
rbac.operation_logs.createIndex(
  { application_id: 1, request_id: 1 },
  { name: "uk_app_request", unique: true, partialFilterExpression: { source: "EXTERNAL" } }
)
rbac.operation_logs.createIndex(
  { application_id: 1, source: 1, occurred_at: -1, _id: -1 },
  { name: "idx_app_time" }
)
rbac.operation_logs.createIndex(
  { application_id: 1, source: 1, "actor.id": 1, occurred_at: -1, _id: -1 },
  { name: "idx_app_actor_time" }
)
