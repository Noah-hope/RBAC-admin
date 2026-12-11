-- 旧共现为无方向成员组。先确认每条旧规则的方向，再升级；不改写旧规则或授权。
CREATE TEMPORARY TABLE rbac2_cooccurrence_precheck (
    legacy_rule_count BIGINT NOT NULL,
    CONSTRAINT chk_confirm_legacy_cooccurrence_direction CHECK (legacy_rule_count = 0)
);

INSERT INTO rbac2_cooccurrence_precheck (legacy_rule_count)
SELECT COUNT(*) FROM sys_constraint_rule WHERE rule_type = 'CO_OCCURRENCE';

DROP TEMPORARY TABLE rbac2_cooccurrence_precheck;

ALTER TABLE sys_constraint_member
    ADD COLUMN member_kind VARCHAR(12) NOT NULL DEFAULT 'MEMBER',
    ADD CONSTRAINT chk_constraint_member_kind CHECK (member_kind IN ('MEMBER', 'DEPENDENT', 'PREREQUISITE'));
