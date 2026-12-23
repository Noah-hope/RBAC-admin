-- 只读核对。连接隔离 MySQL 的权限库后，选中相应段落执行。
-- IT-30 · ACC-01、QUA-06。分别在首次启动及保留数据重启后执行，比较两次输出。
SELECT version, success, COUNT(*) AS migration_count
FROM flyway_schema_history
WHERE version IS NOT NULL
GROUP BY version, success ORDER BY version;

SELECT (SELECT COUNT(*) FROM sys_application) AS applications,
       (SELECT COUNT(*) FROM sys_permission) AS permissions,
       (SELECT COUNT(*) FROM sys_api) AS apis,
       (SELECT COUNT(*) FROM sys_user) AS users,
       (SELECT COUNT(*) FROM sys_role) AS roles,
       (SELECT COUNT(*) FROM sys_department WHERE parent_id IS NULL) AS roots;

-- IT-31 · ORG-02、APP-02、ROL-02。检查根部门表达式、应用编码、角色名的唯一索引及部门外键。
-- 这里仅核对结构。冲突写入、事务回滚及错误号另在一次性测试库中验证。
SELECT TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX, COLUMN_NAME, EXPRESSION
FROM information_schema.STATISTICS
WHERE TABLE_SCHEMA = DATABASE() AND NON_UNIQUE = 0
  AND TABLE_NAME IN ('sys_department', 'sys_application', 'sys_role')
  AND INDEX_NAME <> 'PRIMARY'
ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX;

SELECT COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME
FROM information_schema.KEY_COLUMN_USAGE
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_department'
  AND COLUMN_NAME = 'parent_id' AND REFERENCED_TABLE_NAME IS NOT NULL;

SELECT COUNT(*) AS departments FROM sys_department;
