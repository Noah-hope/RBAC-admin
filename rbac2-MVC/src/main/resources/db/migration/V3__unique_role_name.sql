-- 停用角色仍占用名称。已有重名时终止迁移，由管理者确认并更名。
ALTER TABLE sys_role ADD UNIQUE KEY uq_role_name (name);
