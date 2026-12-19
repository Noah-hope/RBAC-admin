-- 仅供 R2DBC H2 测试使用，表结构截取自 MVC 管理的业务库。
CREATE TABLE sys_application (id BIGINT PRIMARY KEY, code VARCHAR(64), status VARCHAR(8));
CREATE TABLE sys_session (token_hash BINARY(32) PRIMARY KEY, user_id BIGINT, application_id BIGINT, expires_at TIMESTAMP);
CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY, department_id BIGINT, username VARCHAR(32), password_hash CHAR(60),
  name_ciphertext VARBINARY(255), phone_ciphertext VARBINARY(255), status VARCHAR(8),
  profile_mac BINARY(32), role_set_mac BINARY(32)
);
CREATE TABLE sys_user_role (user_id BIGINT, role_id BIGINT);
CREATE TABLE sys_role (id BIGINT PRIMARY KEY, name VARCHAR(64), status VARCHAR(8), permission_set_mac BINARY(32));
CREATE TABLE sys_role_inheritance (role_id BIGINT, parent_role_id BIGINT);
CREATE TABLE sys_role_permission (role_id BIGINT, permission_id BIGINT);
CREATE TABLE sys_permission (id BIGINT PRIMARY KEY, application_id BIGINT, parent_id BIGINT, code VARCHAR(96), status VARCHAR(8));
CREATE TABLE sys_api (id BIGINT PRIMARY KEY, application_id BIGINT, operation_id VARCHAR(128));
CREATE TABLE sys_api_permission (api_id BIGINT, permission_id BIGINT);

INSERT INTO sys_application VALUES (1,'course','ACTIVE'), (2,'center','ACTIVE');
INSERT INTO sys_user_role VALUES (1,1), (1,3);
INSERT INTO sys_role_inheritance VALUES (1,2), (2,4);
INSERT INTO sys_role_permission VALUES (1,11), (1,22), (4,10), (3,12);
INSERT INTO sys_permission VALUES
  (10,1,NULL,'menu','ACTIVE'), (11,1,10,'course:edit','ACTIVE'),
  (12,1,NULL,'own','ACTIVE'), (13,1,NULL,'extra','ACTIVE'), (22,2,NULL,'secret','ACTIVE');
INSERT INTO sys_api VALUES (1,1,'CV'), (2,1,'READ'), (3,2,'ADMIN'), (4,1,'empty'), (5,2,'CV');
INSERT INTO sys_api_permission VALUES (1,11), (1,13), (2,12), (3,22), (5,22);
