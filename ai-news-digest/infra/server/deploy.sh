#!/usr/bin/env bash
# Deploys a release on the server (run as root, via SSM; docs/betrieb/aws-bootstrap.md).
#   deploy.sh <image-tag>     e.g. deploy.sh 4a7a43e
# 1. Fetches the deploy files of the release from S3 (upload-deploy-files.sh): releases/<tag>/,
#    otherwise current/
# 2. Reads the start secrets from AWS Secrets Manager into an env file in /run (memory only,
#    never on disk), creates the Keycloak database if needed and starts docker-compose.prod.yml
#    with the AWS override
# 3. Installs the backup timer (after boot and daily) and the backup before shutdown
# Non-secret settings come from /etc/newsdigest/deploy.env (written by the Terraform user data).
set -euo pipefail

tag="${1:?usage: deploy.sh <image-tag>}"
[[ "$tag" =~ ^[A-Za-z0-9._-]+$ ]] || { echo "Invalid image tag: $tag" >&2; exit 1; }

# shellcheck source=/dev/null
source /etc/newsdigest/deploy.env
app_dir=/opt/newsdigest
env_dir=/run/newsdigest
env_file="$env_dir/prod.env"
export AWS_REGION

secret() {
  aws secretsmanager get-secret-value --secret-id "newsdigest/prod/$1" \
    --query SecretString --output text
}

# The deploy files of exactly this release if they exist (cd.yml, rollback), otherwise the
# latest ones (releases deployed by hand before roadmap step 12)
files="s3://$DEPLOY_BUCKET/releases/$tag/"
if ! aws s3 ls "${files}infra/server/deploy.sh" >/dev/null 2>&1; then
  files="s3://$DEPLOY_BUCKET/current/"
fi
echo "Fetching deploy files from $files"
mkdir -p "$app_dir"
# --exact-timestamps: by default a download skips a file of the same size unless the local copy is
# newer. A new index.html of the UI often has the same size (only the hash in the script name
# changes), stayed old and pointed to a script that --delete had removed: blank UI (02.12.2026).
aws s3 sync "$files" "$app_dir/" --delete --exact-timestamps --only-show-errors
chmod 0755 "$app_dir"/infra/server/*.sh

echo "Reading start secrets"
# Separate assignments: a failing read stops the script (set -e) instead of writing an empty value
postgres_password="$(secret db/postgres)"
migration_password="$(secret db/migration)"
app_password="$(secret db/app)"
operator="$(secret mail/operator)"
smtp="$(secret mail/smtp)"
keycloak_db_password="$(secret keycloak/db)"
keycloak_admin_password="$(secret keycloak/admin)"
bpm_client_secret="$(secret keycloak/bpm)"
smtp_username="$(jq -er '.username' <<<"$smtp")"
smtp_password="$(jq -er '.password' <<<"$smtp")"
install -d -m 0700 "$env_dir"
umask 077
cat >"$env_file" <<EOF
DOMAIN=$DOMAIN
APP_IMAGE=$ECR_REPOSITORY_URL:$tag
AWS_REGION=$AWS_REGION
LOG_GROUP=$LOG_GROUP
NEWSDIGEST_STORAGE_S3BUCKET=$PDF_BUCKET
POSTGRES_PASSWORD=$postgres_password
DB_MIGRATION_PASSWORD=$migration_password
DB_APP_PASSWORD=$app_password
SPRING_MAIL_HOST=email-smtp.$AWS_REGION.amazonaws.com
SPRING_MAIL_PORT=587
SPRING_MAIL_USERNAME=$smtp_username
SPRING_MAIL_PASSWORD=$smtp_password
NEWSDIGEST_MAIL_FROM=digest@$DOMAIN
NEWSDIGEST_MAIL_OPERATOR=$operator
KEYCLOAK_DB_PASSWORD=$keycloak_db_password
KEYCLOAK_ADMIN_PASSWORD=$keycloak_admin_password
NEWSDIGEST_BPM_CLIENT_SECRET=$bpm_client_secret
EOF
unset postgres_password migration_password app_password operator smtp smtp_username smtp_password   keycloak_db_password keycloak_admin_password bpm_client_secret

echo "Logging in to ECR"
aws ecr get-login-password | docker login --username AWS --password-stdin \
  "${ECR_REPOSITORY_URL%%/*}" >/dev/null

cd "$app_dir"
compose() {
  docker compose -f docker-compose.prod.yml -f docker-compose.aws.yml --env-file "$env_file" "$@"
}
compose pull --quiet
# Keycloak needs its database before it starts; the existing volume never runs the init scripts
# again, so the script runs here (idempotent, also applies a rotated password)
compose up -d --wait --wait-timeout 120 postgres
compose exec -T postgres sh /docker-entrypoint-initdb.d/02-create-keycloak-db.sh
# Stops the old app container before the new one starts: never two schedulers (docs/11)
compose up -d --wait --wait-timeout 300 --remove-orphans
# Compose only recreates a container when its own settings change, not when a mounted file does.
# Caddy may still run with the Caddyfile it read at boot (before the sync above): reload it without
# downtime, so routes changed by this release apply (e.g. /health on the management port, step 20a)
compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile --adapter caddyfile

echo "Installing the backups"
install -m 0644 infra/server/newsdigest-backup.service infra/server/newsdigest-backup.timer \
  infra/server/newsdigest-backup-on-stop.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now newsdigest-backup.timer newsdigest-backup-on-stop.service

echo "$tag" >/etc/newsdigest/current-tag
docker image prune -f >/dev/null
echo "Deployed $tag"
