#!/usr/bin/env bash
# 在 Manager 首次部署时执行。只使用标准输入向 Docker 传递凭据。
set -euo pipefail
umask 077
dir=${HOME}/.config/rbac2/secrets
existing=$(docker secret ls --format '{{.Name}}' --filter name=rbac2_)
if [[ ! -d "$dir" ]]; then
  if [[ -n "$existing" ]]; then
    echo "集群已有 RBAC2 Secret，请先恢复 $dir 的原始备份。" >&2
    exit 1
  fi
  read -r -p '初始管理员手机号：' phone
  read -r -s -p '初始管理员密码：' password
  printf '\n'
  [[ "$phone" =~ [^[:space:]] && ${#phone} -le 24 && -n "$password" ]] || { echo '请检查手机号和密码' >&2; exit 1; }
  mkdir -p "$dir"
  printf '%s' "$phone" > "$dir/rbac2_admin_phone"
  printf '%s' "$password" > "$dir/rbac2_admin_password"
  for key in aes mac jwt; do
    openssl rand -base64 32 | tr -d '\n' > "$dir/rbac2_$key"
  done
  for key in mysql_root db course_db mongo_root mongo_password redis_password; do
    openssl rand -hex 24 | tr -d '\n' > "$dir/rbac2_$key"
  done
  printf 'mongodb://rbac_log:%s@rbac2-mongo:27017/rbac?authSource=rbac' \
    "$(cat "$dir/rbac2_mongo_password")" > "$dir/rbac2_mongo_uri"
  printf 'redis://:%s@rbac2-redis:6379/0' "$(cat "$dir/rbac2_redis_password")" > "$dir/rbac2_redis_url"
  printf 'requirepass %s\n' "$(cat "$dir/rbac2_redis_password")" > "$dir/rbac2_redis_conf"
fi

# 允许在同一 Manager 上继续中断的导入，保留已有 Secret。
for key in admin_phone admin_password aes mac jwt mysql_root db course_db mongo_root \
           mongo_password mongo_uri redis_password redis_url redis_conf; do
  name=rbac2_$key
  [[ -s "$dir/$name" ]] || { echo "缺少 $dir/$name，请恢复备份" >&2; exit 1; }
  if ! docker secret inspect "$name" >/dev/null 2>&1; then
    docker secret create "$name" - < "$dir/$name"
  fi
done
printf '请将 %s 加密备份到集群之外。\n' "$dir"
