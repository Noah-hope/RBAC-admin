-- 结构化服务使用配置的密钥填充已有用户密文与关联签名。
ALTER TABLE sys_user ADD COLUMN name_ciphertext VARBINARY(255),
    ADD COLUMN phone_ciphertext VARBINARY(255),
    ADD COLUMN profile_mac BINARY(32),
    ADD COLUMN role_set_mac BINARY(32);
ALTER TABLE sys_role ADD COLUMN permission_set_mac BINARY(32);
