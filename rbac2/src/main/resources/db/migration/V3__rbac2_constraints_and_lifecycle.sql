-- RBAC2 状态和授权约束，保留 RBAC1 已执行的迁移。
ALTER TABLE sys_application ADD COLUMN status VARCHAR(8) NOT NULL DEFAULT 'ACTIVE',
    ADD CONSTRAINT chk_application_status CHECK (status IN ('ACTIVE', 'DISABLED'));
ALTER TABLE sys_role ADD COLUMN status VARCHAR(8) NOT NULL DEFAULT 'ACTIVE',
    ADD CONSTRAINT chk_role_status CHECK (status IN ('ACTIVE', 'DISABLED'));
ALTER TABLE sys_permission ADD COLUMN status VARCHAR(8) NOT NULL DEFAULT 'ACTIVE',
    ADD CONSTRAINT chk_permission_status CHECK (status IN ('ACTIVE', 'DISABLED'));
ALTER TABLE sys_permission DROP CHECK chk_permission_parent;
ALTER TABLE sys_permission ADD CONSTRAINT chk_permission_parent CHECK (
    (type IN ('MENU', 'LOGIN') AND parent_id IS NULL) OR (type = 'BUTTON' AND parent_id IS NOT NULL)
);
ALTER TABLE sys_user ADD COLUMN deleted_at DATETIME(6) NULL;

CREATE TABLE sys_constraint_rule (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(24) NOT NULL,
    rule_type VARCHAR(16) NOT NULL,
    relation_type VARCHAR(16) NOT NULL,
    status VARCHAR(8) NOT NULL,
    limit_value INT,
    CONSTRAINT chk_rule_type CHECK (rule_type IN ('CARDINALITY','MUTUAL_EXCLUSION','CO_OCCURRENCE')),
    CONSTRAINT chk_rule_relation CHECK (relation_type IN ('USER_ROLE','ROLE_PERMISSION')),
    CONSTRAINT chk_rule_status CHECK (status IN ('ACTIVE','DISABLED')),
    CONSTRAINT chk_rule_limit CHECK ((rule_type = 'CARDINALITY' AND limit_value IS NOT NULL AND limit_value >= 0)
                                   OR (rule_type <> 'CARDINALITY' AND limit_value IS NULL)),
    INDEX idx_constraint_status (status)
);

CREATE TABLE sys_constraint_member (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    constraint_id BIGINT NOT NULL,
    role_id BIGINT,
    permission_id BIGINT,
    CONSTRAINT fk_constraint_member_rule FOREIGN KEY (constraint_id) REFERENCES sys_constraint_rule (id),
    CONSTRAINT fk_constraint_member_role FOREIGN KEY (role_id) REFERENCES sys_role (id),
    CONSTRAINT fk_constraint_member_permission FOREIGN KEY (permission_id) REFERENCES sys_permission (id),
    CONSTRAINT chk_constraint_member CHECK ((role_id IS NULL) <> (permission_id IS NULL)),
    UNIQUE KEY uq_constraint_member_role (constraint_id, role_id),
    UNIQUE KEY uq_constraint_member_permission (constraint_id, permission_id)
);
