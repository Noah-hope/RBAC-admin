-- RBAC2 权限管理系统 · MySQL 8.4 空库初始化
-- 在 MVC 首次启动之前执行一次。已通过 Flyway 建表的环境请跳过。
-- 使用 mysql 客户端执行，发生错误立即停止。不要开启 --force 或忽略错误。
-- 已有空库时可以用拥有 rbac 库建表、建索引和创建临时表权限的部署账号执行。
-- 示例  mysql --default-character-set=utf8mb4 -u rbac_app -p < deploy/init-rbac.sql
--
-- 本文件对应 rbac2-MVC/src/main/resources/db/migration 的 V1。
-- 导入后保持 Flyway 启用。首次启动 MVC 时使用 stack-bootstrap.yml 创建管理员，
-- 或配置 RBAC_BOOTSTRAP_ENABLED=true、RBAC_ADMIN_PHONE、RBAC_ADMIN_PASSWORD。
-- 管理员初始化完成后撤下这三项配置，正常启动仍需保留应用使用的加密和签名密钥。
-- 两个应用的日志接口已登记。完成管理员初始化后，用 init-course-users.py 导入课程库名单。

SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS `rbac` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `rbac`;

-- 发现已有表或视图时在执行任何业务 DDL 前停止，防止向已有业务库追加初始数据。
CREATE TEMPORARY TABLE rbac_init_guard (
    is_empty TINYINT NOT NULL,
    CONSTRAINT rbac_requires_empty_database CHECK (is_empty = 1)
);
INSERT INTO rbac_init_guard (is_empty)
SELECT NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = DATABASE());
DROP TEMPORARY TABLE rbac_init_guard;

-- 1. V1__rbac2_schema.sql
-- MySQL 8.4。下方初始数据创建根部门，函数唯一索引限制最多一个根节点。
CREATE TABLE sys_department (
    id BIGINT NOT NULL AUTO_INCREMENT,
    parent_id BIGINT NULL,
    name VARCHAR(64) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_department_root ((IF(parent_id IS NULL, 1, NULL))),
    FOREIGN KEY (parent_id) REFERENCES sys_department (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_application (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    name VARCHAR(64) NOT NULL,
    status VARCHAR(8) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (code),
    CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    department_id BIGINT NOT NULL,
    username VARCHAR(32) NOT NULL,
    password_hash CHAR(60) NOT NULL,
    name_ciphertext VARBINARY(255) NOT NULL,
    phone_ciphertext VARBINARY(255) NOT NULL,
    status VARCHAR(8) NOT NULL,
    profile_mac BINARY(32) NOT NULL,
    role_set_mac BINARY(32) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (username),
    FOREIGN KEY (department_id) REFERENCES sys_department (id),
    CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL,
    description VARCHAR(255) NULL,
    status VARCHAR(8) NOT NULL,
    permission_set_mac BINARY(32) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_role_name (name),
    CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_permission (
    id BIGINT NOT NULL AUTO_INCREMENT,
    application_id BIGINT NOT NULL,
    parent_id BIGINT NULL,
    code VARCHAR(96) COLLATE utf8mb4_bin NOT NULL,
    name VARCHAR(64) NOT NULL,
    type VARCHAR(8) NOT NULL,
    status VARCHAR(8) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (application_id, code),
    FOREIGN KEY (application_id) REFERENCES sys_application (id),
    FOREIGN KEY (parent_id) REFERENCES sys_permission (id),
    CHECK (status IN ('ACTIVE', 'DISABLED')),
    CHECK (type IN ('MENU', 'BUTTON')),
    CHECK (type = 'BUTTON' OR parent_id IS NULL)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_api (
    id BIGINT NOT NULL AUTO_INCREMENT,
    application_id BIGINT NOT NULL,
    operation_id VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    path VARCHAR(512) COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (application_id, operation_id),
    UNIQUE (application_id, http_method, path),
    FOREIGN KEY (application_id) REFERENCES sys_application (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_session (
    token_hash BINARY(32) NOT NULL,
    user_id BIGINT NOT NULL,
    application_id BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    PRIMARY KEY (token_hash),
    INDEX ix_session_expiry (expires_at),
    FOREIGN KEY (user_id) REFERENCES sys_user (id) ON DELETE CASCADE,
    FOREIGN KEY (application_id) REFERENCES sys_application (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    INDEX ix_user_role_reverse (role_id),
    FOREIGN KEY (user_id) REFERENCES sys_user (id),
    FOREIGN KEY (role_id) REFERENCES sys_role (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_role_permission (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    INDEX ix_role_permission_reverse (permission_id),
    FOREIGN KEY (role_id) REFERENCES sys_role (id),
    FOREIGN KEY (permission_id) REFERENCES sys_permission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_role_inheritance (
    role_id BIGINT NOT NULL,
    parent_role_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, parent_role_id),
    INDEX ix_role_inheritance_reverse (parent_role_id),
    FOREIGN KEY (role_id) REFERENCES sys_role (id),
    FOREIGN KEY (parent_role_id) REFERENCES sys_role (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_api_permission (
    api_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (api_id, permission_id),
    INDEX ix_api_permission_reverse (permission_id),
    FOREIGN KEY (api_id) REFERENCES sys_api (id),
    FOREIGN KEY (permission_id) REFERENCES sys_permission (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_constraint_rule (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(24) NOT NULL,
    kind VARCHAR(24) NOT NULL,
    max_count INT UNSIGNED NULL,
    status VARCHAR(8) NOT NULL,
    target_type CHAR(2) NOT NULL,
    PRIMARY KEY (id),
    CHECK (status IN ('ACTIVE', 'DISABLED')),
    CHECK (target_type IN ('UR', 'RP')),
    CHECK ((kind = 'CARDINALITY') = (max_count IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_constraint_member (
    rule_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    member_kind VARCHAR(12) NOT NULL,
    PRIMARY KEY (rule_id, member_id),
    FOREIGN KEY (rule_id) REFERENCES sys_constraint_rule (id),
    CHECK (member_kind IN ('MEMBER', 'DEPENDENT', 'REQUIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 仅在全新库执行。初始账号与授权集合需由程序使用部署密钥创建。
START TRANSACTION;
INSERT INTO sys_department (id, parent_id, name) VALUES (1, NULL, '根部门');
INSERT INTO sys_application (id, code, name, status) VALUES (1, 'permission-center', '权限管理系统', 'ACTIVE');

INSERT INTO sys_permission (id, application_id, parent_id, code, name, type, status) VALUES
    (1, 1, NULL, 'application:login', '登录应用', 'BUTTON', 'ACTIVE'),
    (2, 1, NULL, 'application:view', '应用与权限', 'MENU', 'ACTIVE'),
    (3, 1, 2, 'application:create', '新增应用', 'BUTTON', 'ACTIVE'),
    (4, 1, 2, 'application:edit', '修改应用', 'BUTTON', 'ACTIVE'),
    (5, 1, 2, 'application:status', '启停应用', 'BUTTON', 'ACTIVE'),
    (6, 1, 2, 'application:delete', '删除应用', 'BUTTON', 'ACTIVE'),
    (7, 1, 2, 'permission:create', '新增权限', 'BUTTON', 'ACTIVE'),
    (8, 1, 2, 'permission:edit', '修改权限', 'BUTTON', 'ACTIVE'),
    (9, 1, 2, 'permission:status', '启停权限', 'BUTTON', 'ACTIVE'),
    (10, 1, 2, 'permission:delete', '删除权限', 'BUTTON', 'ACTIVE'),
    (11, 1, 2, 'api:manage', '管理接口', 'BUTTON', 'ACTIVE'),
    (12, 1, NULL, 'role:view', '角色管理', 'MENU', 'ACTIVE'),
    (13, 1, 12, 'role:create', '创建角色', 'BUTTON', 'ACTIVE'),
    (14, 1, 12, 'role:edit', '修改角色', 'BUTTON', 'ACTIVE'),
    (15, 1, 12, 'role:delete', '删除角色', 'BUTTON', 'ACTIVE'),
    (16, 1, 12, 'role:status', '启停角色', 'BUTTON', 'ACTIVE'),
    (17, 1, NULL, 'user:view', '用户与部门', 'MENU', 'ACTIVE'),
    (18, 1, 17, 'user:create', '新增用户', 'BUTTON', 'ACTIVE'),
    (19, 1, 17, 'user:edit', '修改用户', 'BUTTON', 'ACTIVE'),
    (20, 1, 17, 'user:status', '启停用户', 'BUTTON', 'ACTIVE'),
    (21, 1, 17, 'user:delete', '删除用户', 'BUTTON', 'ACTIVE'),
    (22, 1, 17, 'department:create', '新增部门', 'BUTTON', 'ACTIVE'),
    (23, 1, 17, 'department:edit', '修改部门', 'BUTTON', 'ACTIVE'),
    (24, 1, 17, 'department:delete', '删除部门', 'BUTTON', 'ACTIVE'),
    (25, 1, NULL, 'assignment:view', '用户授权', 'MENU', 'ACTIVE'),
    (26, 1, 25, 'assignment:edit', '分配角色', 'BUTTON', 'ACTIVE'),
    (27, 1, 25, 'assignment:batch', '批量授权', 'BUTTON', 'ACTIVE'),
    (28, 1, NULL, 'constraint:view', '约束管理', 'MENU', 'ACTIVE'),
    (29, 1, 28, 'constraint:create', '新增约束', 'BUTTON', 'ACTIVE'),
    (30, 1, 28, 'constraint:edit', '修改约束', 'BUTTON', 'ACTIVE'),
    (31, 1, 28, 'constraint:status', '启停约束', 'BUTTON', 'ACTIVE'),
    (32, 1, 28, 'constraint:delete', '删除约束', 'BUTTON', 'ACTIVE'),
    (33, 1, NULL, 'permission:viewOwn', '我的权限', 'MENU', 'ACTIVE');

INSERT INTO sys_api (id, application_id, operation_id, http_method, path) VALUES
    (1, 1, 'login', 'POST', '/auth/login'),
    (2, 1, 'logout', 'POST', '/auth/logout'),
    (3, 1, 'getIdentityCurrentUser', 'GET', '/auth/me'),
    (4, 1, 'checkIdentityPermission', 'GET', '/auth/permissions/{permission}'),
    (5, 1, 'listApiAuthorities', 'GET', '/auth/api-permissions'),
    (6, 1, 'getApiAuthority', 'GET', '/auth/api-permissions/{operationId}'),
    (7, 1, 'listIdentityDepartments', 'GET', '/auth/departments'),
    (8, 1, 'listIdentityDepartmentUsers', 'GET', '/auth/departments/{departmentId}/users'),
    (9, 1, 'lookupIdentityUser', 'GET', '/auth/users/{userId}'),
    (10, 1, 'listUsers', 'GET', '/api/v1/users'),
    (11, 1, 'createUser', 'POST', '/api/v1/users'),
    (12, 1, 'getUser', 'GET', '/api/v1/users/{userId}'),
    (13, 1, 'updateUser', 'PUT', '/api/v1/users/{userId}'),
    (14, 1, 'deleteUser', 'DELETE', '/api/v1/users/{userId}'),
    (15, 1, 'changeUserStatus', 'PATCH', '/api/v1/users/{userId}/status'),
    (16, 1, 'listDepartments', 'GET', '/api/v1/departments'),
    (17, 1, 'createDepartment', 'POST', '/api/v1/departments'),
    (18, 1, 'getDepartment', 'GET', '/api/v1/departments/{departmentId}'),
    (19, 1, 'updateDepartment', 'PUT', '/api/v1/departments/{departmentId}'),
    (20, 1, 'deleteDepartment', 'DELETE', '/api/v1/departments/{departmentId}'),
    (21, 1, 'listRoles', 'GET', '/api/v1/roles'),
    (22, 1, 'createRole', 'POST', '/api/v1/roles'),
    (23, 1, 'getRole', 'GET', '/api/v1/roles/{roleId}'),
    (24, 1, 'updateRole', 'PUT', '/api/v1/roles/{roleId}'),
    (25, 1, 'deleteRole', 'DELETE', '/api/v1/roles/{roleId}'),
    (26, 1, 'changeRoleStatus', 'PATCH', '/api/v1/roles/{roleId}/status'),
    (27, 1, 'listApplications', 'GET', '/api/v1/applications'),
    (28, 1, 'createApplication', 'POST', '/api/v1/applications'),
    (29, 1, 'getApplication', 'GET', '/api/v1/applications/{applicationId}'),
    (30, 1, 'updateApplication', 'PUT', '/api/v1/applications/{applicationId}'),
    (31, 1, 'deleteApplication', 'DELETE', '/api/v1/applications/{applicationId}'),
    (32, 1, 'changeApplicationStatus', 'PATCH', '/api/v1/applications/{applicationId}/status'),
    (33, 1, 'listPermissions', 'GET', '/api/v1/applications/{applicationId}/permissions'),
    (34, 1, 'createPermission', 'POST', '/api/v1/applications/{applicationId}/permissions'),
    (35, 1, 'getPermission', 'GET', '/api/v1/applications/{applicationId}/permissions/{permissionId}'),
    (36, 1, 'updatePermission', 'PUT', '/api/v1/applications/{applicationId}/permissions/{permissionId}'),
    (37, 1, 'deletePermission', 'DELETE', '/api/v1/applications/{applicationId}/permissions/{permissionId}'),
    (38, 1, 'changePermissionStatus', 'PATCH', '/api/v1/applications/{applicationId}/permissions/{permissionId}/status'),
    (39, 1, 'listApis', 'GET', '/api/v1/applications/{applicationId}/apis'),
    (40, 1, 'createApi', 'POST', '/api/v1/applications/{applicationId}/apis'),
    (41, 1, 'getApi', 'GET', '/api/v1/applications/{applicationId}/apis/{apiId}'),
    (42, 1, 'updateApi', 'PUT', '/api/v1/applications/{applicationId}/apis/{apiId}'),
    (43, 1, 'deleteApi', 'DELETE', '/api/v1/applications/{applicationId}/apis/{apiId}'),
    (44, 1, 'listConstraints', 'GET', '/api/v1/constraints'),
    (45, 1, 'createConstraint', 'POST', '/api/v1/constraints'),
    (46, 1, 'getConstraint', 'GET', '/api/v1/constraints/{constraintId}'),
    (47, 1, 'updateConstraint', 'PUT', '/api/v1/constraints/{constraintId}'),
    (48, 1, 'deleteConstraint', 'DELETE', '/api/v1/constraints/{constraintId}'),
    (49, 1, 'changeConstraintStatus', 'PATCH', '/api/v1/constraints/{constraintId}/status'),
    (50, 1, 'replaceUserRoles', 'PUT', '/api/v1/users/{userId}/roles'),
    (51, 1, 'batchAssignRoles', 'POST', '/api/v1/user-role-assignments'),
    (52, 1, 'getUserAuthorization', 'GET', '/api/v1/users/{userId}/authorization'),
    (53, 1, 'getRoleAuthorization', 'GET', '/api/v1/roles/{roleId}/authorization'),
    (54, 1, 'getMyAuthorization', 'GET', '/api/v1/me/permissions'),
    (55, 1, 'previewMyAccess', 'GET', '/api/v1/me/application-access');

INSERT INTO sys_api_permission (api_id, permission_id) VALUES
    (1, 1),
    (2, 1),
    (3, 1),
    (4, 1),
    (5, 1),
    (6, 1),
    (27, 2),
    (29, 2),
    (33, 2),
    (35, 2),
    (39, 2),
    (41, 2),
    (28, 3),
    (30, 4),
    (32, 5),
    (31, 6),
    (34, 7),
    (36, 8),
    (38, 9),
    (37, 10),
    (40, 11),
    (42, 11),
    (43, 11),
    (21, 12),
    (23, 12),
    (53, 12),
    (22, 13),
    (24, 14),
    (25, 15),
    (26, 16),
    (10, 17),
    (12, 17),
    (16, 17),
    (18, 17),
    (7, 17),
    (8, 17),
    (9, 17),
    (11, 18),
    (13, 19),
    (15, 20),
    (14, 21),
    (17, 22),
    (19, 23),
    (20, 24),
    (52, 25),
    (50, 26),
    (51, 27),
    (44, 28),
    (46, 28),
    (45, 29),
    (47, 30),
    (49, 31),
    (48, 32),
    (54, 33),
    (55, 33);

INSERT INTO sys_application (id, code, name, status) VALUES
    (2, 'course-project-management', '课程管理系统', 'ACTIVE');
INSERT INTO sys_permission (id, application_id, parent_id, code, name, type, status) VALUES
    (34, 1, NULL, 'audit:write', '写入本应用操作日志', 'BUTTON', 'ACTIVE'),
    (35, 1, NULL, 'audit:read', '查询本应用操作日志', 'BUTTON', 'ACTIVE'),
    (36, 2, NULL, 'application:login', '登录课程管理系统', 'BUTTON', 'ACTIVE'),
    (37, 2, NULL, 'MCO', '课程管理', 'MENU', 'ACTIVE'),
    (38, 2, 37, 'MCOR', '审核课程', 'BUTTON', 'ACTIVE'),
    (39, 2, 37, 'MCOE', '编辑课程', 'BUTTON', 'ACTIVE'),
    (40, 2, 37, 'MCOD', '删除课程', 'BUTTON', 'ACTIVE'),
    (41, 2, 37, 'MCOT', '管理教学组', 'BUTTON', 'ACTIVE'),
    (42, 2, NULL, 'MTR', '学期管理', 'MENU', 'ACTIVE'),
    (43, 2, 42, 'MTRC', '新增学期', 'BUTTON', 'ACTIVE'),
    (44, 2, 42, 'MTRE', '编辑学期', 'BUTTON', 'ACTIVE'),
    (45, 2, 42, 'MTRD', '删除学期', 'BUTTON', 'ACTIVE'),
    (46, 2, 42, 'MTRM', '设置当前学期', 'BUTTON', 'ACTIVE'),
    (47, 2, NULL, 'MTE', '教师管理', 'MENU', 'ACTIVE'),
    (48, 2, 47, 'MTEC', '新增教师', 'BUTTON', 'ACTIVE'),
    (49, 2, 47, 'MTEE', '编辑教师', 'BUTTON', 'ACTIVE'),
    (50, 2, 47, 'MTED', '删除教师', 'BUTTON', 'ACTIVE'),
    (51, 2, 47, 'MTEL', '查询统一身份', 'BUTTON', 'ACTIVE'),
    (52, 2, NULL, 'MLG', '审计日志', 'MENU', 'ACTIVE'),
    (53, 2, NULL, 'audit:write', '写入本应用操作日志', 'BUTTON', 'ACTIVE'),
    (54, 2, 52, 'audit:read', '查询本应用操作日志', 'BUTTON', 'ACTIVE'),
    (55, 2, NULL, 'course:read', '课程及教学信息', 'BUTTON', 'ACTIVE'),
    (56, 2, NULL, 'teacher:courses', '教师课程与开课申请', 'BUTTON', 'ACTIVE'),
    (57, 2, NULL, 'teacher:classes', '教学班及名单管理', 'BUTTON', 'ACTIVE'),
    (58, 2, NULL, 'teacher:group', '班级分组管理', 'BUTTON', 'ACTIVE'),
    (59, 2, NULL, 'teacher:grade', '材料评阅、口试及成绩管理', 'BUTTON', 'ACTIVE'),
    (60, 2, NULL, 'leader:classes', '开设教学班及分配教师', 'BUTTON', 'ACTIVE'),
    (61, 2, NULL, 'leader:course', '课程分组规则与里程碑管理', 'BUTTON', 'ACTIVE'),
    (62, 2, NULL, 'student:courses', '学生课程与成绩', 'BUTTON', 'ACTIVE'),
    (63, 2, NULL, 'student:group', '学生组队与成员管理', 'BUTTON', 'ACTIVE'),
    (64, 2, NULL, 'student:submission', '提交材料与预约口试', 'BUTTON', 'ACTIVE'),
    (65, 2, NULL, 'group:manage', '维护本人课程内的小组', 'BUTTON', 'ACTIVE'),
    (66, 2, 42, 'TC', '接口：新增学期', 'BUTTON', 'ACTIVE'),
    (67, 2, 42, 'TE', '接口：编辑学期', 'BUTTON', 'ACTIVE'),
    (68, 2, 42, 'TD', '接口：删除学期', 'BUTTON', 'ACTIVE'),
    (69, 2, 42, 'TCM', '接口：设置当前学期', 'BUTTON', 'ACTIVE'),
    (70, 2, 37, 'CV', '接口：查看全部课程', 'BUTTON', 'ACTIVE'),
    (71, 2, 37, 'CR', '接口：审核课程', 'BUTTON', 'ACTIVE'),
    (72, 2, 37, 'CRS', '接口：重置课程', 'BUTTON', 'ACTIVE'),
    (73, 2, 37, 'CE', '接口：修改课程和刷新汇总', 'BUTTON', 'ACTIVE'),
    (74, 2, 37, 'CD', '接口：删除课程', 'BUTTON', 'ACTIVE'),
    (75, 2, 37, 'CC', '接口：复制课程', 'BUTTON', 'ACTIVE'),
    (76, 2, 37, 'CTM', '接口：管理课程负责人', 'BUTTON', 'ACTIVE'),
    (77, 2, 47, 'TV', '接口：查询教师', 'BUTTON', 'ACTIVE'),
    (78, 2, 47, 'TEC', '接口：新增教师', 'BUTTON', 'ACTIVE'),
    (79, 2, 47, 'TEE', '接口：修改教师', 'BUTTON', 'ACTIVE'),
    (80, 2, 47, 'TED', '接口：删除教师', 'BUTTON', 'ACTIVE'),
    (81, 2, 52, 'AV', '接口：查询课程审计日志', 'BUTTON', 'ACTIVE'),
    (82, 2, 47, 'UL', '接口：查询人员目录', 'BUTTON', 'ACTIVE');

INSERT INTO sys_api (id, application_id, operation_id, http_method, path) VALUES
    (56, 1, 'writeAuditLog', 'POST', '/auth/audit-logs'),
    (57, 1, 'listAuditLogs', 'GET', '/auth/audit-logs'),
    (58, 2, 'AV', 'GET', '/audit-logs'),
    (59, 2, 'courseLogin', 'POST', '/login'),
    (60, 2, 'CV', 'GET', '/admin/courses'),
    (61, 2, 'createCourse', 'POST', '/terms/{termId}/courses'),
    (62, 2, 'CC', 'POST', '/courses/copy'),
    (63, 2, 'getCourse', 'GET', '/courses/{courseId}'),
    (64, 2, 'refreshCourseSummary', 'PUT', '/courses/{courseId}/summary'),
    (65, 2, 'CE', 'PATCH', '/courses/{courseId}'),
    (66, 2, 'submitCourseReview', 'POST', '/courses/{courseId}/submit-review'),
    (67, 2, 'CRS', 'POST', '/courses/{courseId}/reset-to-application'),
    (68, 2, 'CR', 'POST', '/courses/{courseId}/review'),
    (69, 2, 'CD', 'DELETE', '/courses/{courseId}'),
    (70, 2, 'CTM', 'PUT', '/courses/{courseId}/leaders'),
    (71, 2, 'listStudentCourses', 'GET', '/me/courses'),
    (72, 2, 'listTeacherCourses', 'GET', '/teacher/courses'),
    (73, 2, 'getCurrentUser', 'GET', '/me'),
    (74, 2, 'getClassGrades', 'GET', '/classes/{classId}/grades'),
    (75, 2, 'exportClassGrades', 'POST', '/classes/{classId}/grades/export'),
    (76, 2, 'getMyGrades', 'GET', '/me/courses/{courseId}/grades'),
    (77, 2, 'listCourseGroups', 'GET', '/courses/{courseId}/groups'),
    (78, 2, 'createGroupAsStudent', 'POST', '/courses/{courseId}/groups'),
    (79, 2, 'createGroupJoinRequest', 'POST', '/groups/{groupId}/join-requests'),
    (80, 2, 'listGroupJoinRequests', 'GET', '/groups/{groupId}/join-requests'),
    (81, 2, 'decideGroupJoinRequest', 'PATCH', '/join-requests/{requestId}'),
    (82, 2, 'cancelGroupJoinRequest', 'DELETE', '/join-requests/{requestId}'),
    (83, 2, 'transferGroupLeader', 'PUT', '/groups/{groupId}/leader'),
    (84, 2, 'leaveGroup', 'POST', '/groups/{groupId}/leave'),
    (85, 2, 'removeGroupMemberAsLeader', 'DELETE', '/groups/{groupId}/members/{studentId}'),
    (86, 2, 'listClassGroups', 'GET', '/classes/{classId}/groups'),
    (87, 2, 'createGroupAsTeacher', 'POST', '/classes/{classId}/groups'),
    (88, 2, 'updateGroup', 'PATCH', '/groups/{groupId}'),
    (89, 2, 'dissolveGroup', 'DELETE', '/groups/{groupId}'),
    (90, 2, 'getClassGroupRule', 'GET', '/classes/{classId}/group-rule'),
    (91, 2, 'setClassGroupRule', 'POST', '/classes/{classId}/group-rule'),
    (92, 2, 'deleteClassGroupRule', 'DELETE', '/classes/{classId}/group-rule'),
    (93, 2, 'getCourseGroupRule', 'GET', '/courses/{courseId}/group-rule'),
    (94, 2, 'updateCourseGroupRule', 'PATCH', '/courses/{courseId}/group-rule'),
    (95, 2, 'listMilestones', 'GET', '/courses/{courseId}/milestones'),
    (96, 2, 'createMilestone', 'POST', '/courses/{courseId}/milestones'),
    (97, 2, 'updateMilestone', 'PATCH', '/milestones/{milestoneId}'),
    (98, 2, 'deleteMilestone', 'DELETE', '/milestones/{milestoneId}'),
    (99, 2, 'createGroupOralRecord', 'POST', '/milestones/{milestoneId}/groups/{groupId}/oral-records'),
    (100, 2, 'updateOralRecord', 'PATCH', '/oral-records/{oralRecordId}'),
    (101, 2, 'listOralStatus', 'GET', '/classes/{classId}/milestones/{milestoneId}/oral-status'),
    (102, 2, 'listOralSlots', 'GET', '/classes/{classId}/milestones/{milestoneId}/oral-slots'),
    (103, 2, 'createOralSlot', 'POST', '/classes/{classId}/milestones/{milestoneId}/oral-slots'),
    (104, 2, 'deleteOralSlot', 'DELETE', '/oral-slots/{slotId}'),
    (105, 2, 'bookOralSlot', 'POST', '/oral-slots/{slotId}/bookings'),
    (106, 2, 'cancelBooking', 'DELETE', '/bookings/{bookingId}'),
    (107, 2, 'listClassStudents', 'GET', '/classes/{classId}/students'),
    (108, 2, 'addStudent', 'POST', '/classes/{classId}/students'),
    (109, 2, 'removeStudent', 'DELETE', '/classes/{classId}/students/{studentId}'),
    (110, 2, 'importRoster', 'POST', '/classes/{classId}/roster/import'),
    (111, 2, 'searchStudentCandidates', 'GET', '/classes/{classId}/student-candidates'),
    (112, 2, 'submitMaterials', 'POST', '/groups/{groupId}/milestones/{milestoneId}/submissions'),
    (113, 2, 'submitMyMaterials', 'POST', '/me/courses/{courseId}/milestones/{milestoneId}/submissions'),
    (114, 2, 'getMyMilestoneSubmission', 'GET', '/me/courses/{courseId}/milestones/{milestoneId}/submission'),
    (115, 2, 'getGroupSubmission', 'GET', '/groups/{groupId}/milestones/{milestoneId}/submission'),
    (116, 2, 'listSubmissions', 'GET', '/classes/{classId}/milestones/{milestoneId}/submissions'),
    (117, 2, 'getSubmissionById', 'GET', '/submissions/{submissionId}'),
    (118, 2, 'reviewSubmission', 'POST', '/submissions/{submissionId}/review'),
    (119, 2, 'downloadFile', 'GET', '/files/{fileId}'),
    (120, 2, 'TV', 'GET', '/teachers'),
    (121, 2, 'TEC', 'POST', '/teachers'),
    (122, 2, 'TEE', 'PATCH', '/teachers/{teacherId}'),
    (123, 2, 'TED', 'DELETE', '/teachers/{teacherId}'),
    (124, 2, 'listClasses', 'GET', '/courses/{courseId}/classes'),
    (125, 2, 'createClasses', 'POST', '/courses/{courseId}/classes'),
    (126, 2, 'updateClass', 'PATCH', '/classes/{classId}'),
    (127, 2, 'deleteClass', 'DELETE', '/classes/{classId}'),
    (128, 2, 'setClassTeachers', 'PUT', '/classes/{classId}/teachers'),
    (129, 2, 'TCM', 'PUT', '/current-term'),
    (130, 2, 'clearCurrentTerm', 'DELETE', '/current-term'),
    (131, 2, 'listTerms', 'GET', '/terms'),
    (132, 2, 'TC', 'POST', '/terms'),
    (133, 2, 'TE', 'PATCH', '/terms/{termId}'),
    (134, 2, 'TD', 'DELETE', '/terms/{termId}'),
    (135, 2, 'login', 'POST', '/auth/login'),
    (136, 2, 'logout', 'POST', '/auth/logout'),
    (137, 2, 'getIdentityCurrentUser', 'GET', '/auth/me'),
    (138, 2, 'checkIdentityPermission', 'GET', '/auth/permissions/{permission}'),
    (139, 2, 'listApiAuthorities', 'GET', '/auth/api-permissions'),
    (140, 2, 'getApiAuthority', 'GET', '/auth/api-permissions/{operationId}'),
    (141, 2, 'listIdentityDepartments', 'GET', '/auth/departments'),
    (142, 2, 'listIdentityDepartmentUsers', 'GET', '/auth/departments/{departmentId}/users'),
    (143, 2, 'lookupIdentityUser', 'GET', '/auth/users/{userId}'),
    (144, 2, 'writeAuditLog', 'POST', '/auth/audit-logs'),
    (145, 2, 'listAuditLogs', 'GET', '/auth/audit-logs');

INSERT INTO sys_api_permission (api_id, permission_id) VALUES
    (56, 34),
    (57, 35),
    (58, 81),
    (59, 36),
    (60, 70),
    (61, 56),
    (62, 75),
    (63, 55),
    (64, 73),
    (65, 73),
    (66, 56),
    (67, 72),
    (68, 71),
    (69, 74),
    (70, 76),
    (71, 62),
    (72, 56),
    (73, 55),
    (74, 59),
    (75, 59),
    (76, 62),
    (77, 55),
    (78, 63),
    (79, 63),
    (80, 63),
    (81, 63),
    (82, 63),
    (83, 63),
    (84, 63),
    (85, 63),
    (86, 58),
    (87, 58),
    (88, 65),
    (89, 65),
    (90, 55),
    (91, 58),
    (92, 58),
    (93, 55),
    (94, 61),
    (95, 55),
    (96, 61),
    (97, 61),
    (98, 61),
    (99, 59),
    (100, 59),
    (101, 59),
    (102, 55),
    (103, 59),
    (104, 59),
    (105, 64),
    (106, 64),
    (107, 57),
    (108, 57),
    (109, 57),
    (110, 57),
    (111, 57),
    (112, 64),
    (113, 64),
    (114, 64),
    (115, 64),
    (116, 59),
    (117, 55),
    (118, 59),
    (119, 55),
    (120, 77),
    (121, 78),
    (122, 79),
    (123, 80),
    (124, 57),
    (125, 60),
    (126, 57),
    (127, 60),
    (128, 60),
    (129, 69),
    (130, 69),
    (131, 55),
    (132, 66),
    (133, 67),
    (134, 68),
    (135, 36),
    (136, 36),
    (137, 36),
    (138, 36),
    (139, 36),
    (140, 36),
    (141, 82),
    (142, 82),
    (143, 82),
    (144, 53),
    (145, 54);

COMMIT;

-- 2. 同步 Flyway 版本。表结构和校验和来自 MVC 使用 Flyway 11.7.2 迁移的空库。
-- 手动导入无法取得每条迁移的独立耗时，execution_time 记为 0。
-- 如果迁移文件发生变化，应从新的空库迁移结果重新生成快照。
CREATE TABLE flyway_schema_history (
    installed_rank INT NOT NULL,
    `version` VARCHAR(50) DEFAULT NULL,
    description VARCHAR(200) NOT NULL,
    `type` VARCHAR(20) NOT NULL,
    script VARCHAR(1000) NOT NULL,
    checksum INT DEFAULT NULL,
    installed_by VARCHAR(100) NOT NULL,
    installed_on TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    execution_time INT NOT NULL,
    success TINYINT(1) NOT NULL,
    PRIMARY KEY (installed_rank),
    KEY flyway_schema_history_s_idx (success)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO flyway_schema_history
    (installed_rank, `version`, description, `type`, script, checksum, installed_by, execution_time, success)
VALUES
    (1, '1', 'rbac2 schema', 'SQL', 'V1__rbac2_schema.sql', -1440782399, CURRENT_USER(), 0, 1);

-- 3. 首次导入预期为 13 张业务表、1 个根部门、2 个应用、82 项权限、
-- 145 个接口、145 条关联、1 条成功迁移记录、0 个用户。
SELECT
    (SELECT COUNT(*) FROM information_schema.tables
        WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE'
          AND table_name <> 'flyway_schema_history') AS business_tables,
    (SELECT COUNT(*) FROM sys_department WHERE parent_id IS NULL) AS root_departments,
    (SELECT COUNT(*) FROM sys_application) AS applications,
    (SELECT COUNT(*) FROM sys_permission) AS permissions,
    (SELECT COUNT(*) FROM sys_api) AS apis,
    (SELECT COUNT(*) FROM sys_api_permission) AS api_permissions,
    (SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1) AS migrations,
    (SELECT COUNT(*) FROM sys_user) AS users_before_bootstrap;
