#!/usr/bin/env bash
# 由 MySQL 8.4 官方入口在首次初始化空目录时加载。密码由 create-secrets.sh 生成。
course_password=$(cat /run/secrets/rbac2_course_db)
[[ $course_password =~ ^[a-f0-9]{48}$ ]] || { echo "课程数据库密码格式错误" >&2; exit 1; }
MYSQL_PWD="$(cat /run/secrets/rbac2_mysql_root)" mysql --protocol=socket -uroot <<SQL
CREATE DATABASE course_project CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'course_app'@'%' IDENTIFIED BY '$course_password';
GRANT ALL ON course_project.* TO 'course_app'@'%';
SQL
unset course_password
