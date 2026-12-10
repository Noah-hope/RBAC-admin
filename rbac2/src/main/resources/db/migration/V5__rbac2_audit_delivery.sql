-- 原日志表作为审计投递队列，MongoDB 成功写入后标记已投递。
ALTER TABLE sys_operation_log MODIFY actor_name VARCHAR(255) NOT NULL,
    ADD COLUMN mongo_exported BOOLEAN NOT NULL DEFAULT FALSE,
    ADD INDEX idx_operation_log_delivery (mongo_exported, id);
ALTER TABLE sys_operation_log_target MODIFY target_name VARCHAR(512) NOT NULL;
