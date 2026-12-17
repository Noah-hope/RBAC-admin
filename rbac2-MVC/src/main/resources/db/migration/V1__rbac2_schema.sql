-- MySQL 8.4。部门根节点由 V2 创建，函数唯一索引限制最多一个根节点。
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
