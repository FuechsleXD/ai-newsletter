#!/usr/bin/env bash
# Database backup 10 minutes after boot, daily and before shutdown (newsdigest-backup.timer,
# newsdigest-backup-on-stop.service; docs/11-deployment-cicd.md):
# pg_dump of the app database (schemas app and bpm) and of the Keycloak database (users, sessions,
# realm) in the custom format, encrypted in S3.
# Every success is reported as the metric NewsDigest/BackupSucceeded; the alarm
# newsdigest-prod-backup-missing fires when it is missing for a day (7 days with the run window).
set -euo pipefail

# shellcheck source=/dev/null
source /etc/newsdigest/deploy.env
export AWS_REGION

container="$(docker ps -q \
  --filter label=com.docker.compose.project=ai-news-digest-prod \
  --filter label=com.docker.compose.service=postgres)"
[[ -n "$container" ]] || { echo "BACKUP FAILED: postgres container is not running" >&2; exit 1; }

stamp="$(date -u +%Y%m%dT%H%M%SZ)"
# The local socket of the official image allows the superuser without password
dump() {
  local database="$1" key="postgres/$1-$stamp.dump"
  docker exec "$container" pg_dump -U postgres -d "$database" --format=custom --compress=9 \
    | aws s3 cp - "s3://$BACKUP_BUCKET/$key" --sse AES256 --only-show-errors
  echo "Backup stored as s3://$BACKUP_BUCKET/$key"
}

dump newsdigest
# The Keycloak database exists from roadmap step 20b on. The answer goes into a variable instead
# of a pipe into "grep -q": with pipefail an early exit of grep can make the check false, and a
# failing psql (database shutting down) must stop the backup instead of skipping the dump.
keycloak_exists="$(docker exec "$container" psql -U postgres -tAc \
  "SELECT count(*) FROM pg_database WHERE datname = 'keycloak'")"
if [[ "$keycloak_exists" == "1" ]]; then
  dump keycloak
else
  echo "No Keycloak database, skipping its dump"
fi

aws cloudwatch put-metric-data --namespace NewsDigest --metric-name BackupSucceeded --value 1
