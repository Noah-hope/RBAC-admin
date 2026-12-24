-- 只创建四个只读用例需要的列。每次运行使用独立的 H2 内存数据库。
CREATE TABLE sys_session(token_hash BINARY(32) PRIMARY KEY, user_id BIGINT, application_id BIGINT, expires_at TIMESTAMP);
CREATE TABLE sys_application(id BIGINT PRIMARY KEY, code VARCHAR(64), status VARCHAR(8));
CREATE TABLE sys_user(id BIGINT PRIMARY KEY, department_id BIGINT, username VARCHAR(32), password_hash VARCHAR(60),
  name_ciphertext VARBINARY(255), phone_ciphertext VARBINARY(255), status VARCHAR(8), profile_mac BINARY(32), role_set_mac BINARY(32));
CREATE TABLE sys_user_role(user_id BIGINT, role_id BIGINT);
CREATE TABLE sys_role(id BIGINT PRIMARY KEY, name VARCHAR(64), status VARCHAR(8), permission_set_mac BINARY(32));
CREATE TABLE sys_role_inheritance(role_id BIGINT, parent_role_id BIGINT);
CREATE TABLE sys_role_permission(role_id BIGINT, permission_id BIGINT);
CREATE TABLE sys_permission(id BIGINT PRIMARY KEY, application_id BIGINT, parent_id BIGINT, code VARCHAR(96), status VARCHAR(8));
CREATE TABLE sys_api(id BIGINT PRIMARY KEY, application_id BIGINT, operation_id VARCHAR(128));
CREATE TABLE sys_api_permission(api_id BIGINT, permission_id BIGINT);

INSERT INTO sys_application VALUES (1,'permission-center','ACTIVE'),(2,'course','ACTIVE');
INSERT INTO sys_role_inheritance VALUES (1,2);
INSERT INTO sys_permission VALUES (1,1,NULL,'application:login','ACTIVE'),(2,1,NULL,'users','ACTIVE'),
  (3,1,2,'users:view','ACTIVE'),(4,2,NULL,'course:read','ACTIVE'),(5,1,NULL,'users:edit','ACTIVE');
INSERT INTO sys_api VALUES (1,1,'listUsers'),(2,2,'readCourse'),(3,1,'editUser'),(4,1,'unbound');
INSERT INTO sys_api_permission VALUES (1,3),(1,5),(2,4),(3,5);
