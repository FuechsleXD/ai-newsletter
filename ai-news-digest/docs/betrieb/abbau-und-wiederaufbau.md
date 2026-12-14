# Runbook: AWS abbauen und wieder aufbauen

Wenn die Produktion länger nicht gebraucht wird, wird die ganze AWS-Umgebung per Terraform abgebaut statt nur pausiert. Pausieren (Instanz gestoppt, Zeitplan aus) kostet weiter etwa 13–14 USD im Monat (öffentliche IPv4-Adresse, 50 GB EBS, 9 Secrets, Alarme, Snapshots, ECR). Nach dem Abbau bleiben nur die Route53-Zone (0,50 USD) und der State-Bucket (Cent-Beträge).

Befehle in **Git Bash**, Terraform im Ordner `ai-news-digest/infra/terraform`, AWS-CLI mit:

```bash
export AWS_PROFILE=newsdigest AWS_REGION=eu-central-1
```

Die Alarmadresse nur in der Sitzung setzen. Für den Abbau reicht ein Platzhalter, denn die SNS-Subscription wird ohnehin gelöscht:

```bash
export TF_VAR_alarm_email=placeholder@example.com
```

## Was bleibt, was geht

| Bleibt | Geht (mit Daten) |
|---|---|
| Domain und Route53-Zone `fuechslexd.com` (nicht von Terraform verwaltet, `data "aws_route53_zone"`) | EC2-Instanz, Root- und Datenvolume, öffentliche IP, VPC |
| State-Bucket `newsdigest-tfstate-<account>` (von Hand angelegt, `aws-bootstrap.md` §3) | Buckets für PDFs, Backups und Deploy-Dateien |
| Verifizierte SES-Empfängeradressen (von Hand angelegt, kostenlos) | ECR mit allen Images |
| Zero-Spend-Budget (kostenlos) | Secrets (nach 7 Tagen Wartezeit endgültig) |
| | Alarme, SNS, Zeitplan, DLM, Log-Gruppe, SES-Domain, DNS-Einträge |
| | IAM-Rollen für GitHub (Plan, Apply, CD), Server, Scheduler |

## Abbau

### 1. Daten lokal sichern
Die Instanz schreibt bei jedem Start und vor jedem Stopp ein Backup (`zeitfenster.md`). Der neueste Dump im Bucket ist deshalb auf dem Stand des letzten Laufs. Alle drei Buckets in einen Ordner außerhalb des Repos laden:

```bash
A=~/Documents/newsdigest-archiv-$(date +%F)
for b in backups pdfs deploy; do aws s3 sync "s3://newsdigest-prod-$b-<account>" "$A/$b" --only-show-errors; done
find "$A" -type f | wc -l
```

Prüfen, dass die Anzahl der Dateien zu `aws s3 ls --recursive --summarize` je Bucket passt. Wichtig sind die neuesten `postgres/newsdigest-*.dump` und `postgres/keycloak-*.dump`.

### 2. Schutz vor dem Löschen vorübergehend aufheben
Der Code schützt Daten absichtlich. Diese Änderungen nur lokal machen und **nicht committen**:

- `storage.tf`: in `aws_s3_bucket.pdfs` und `aws_s3_bucket.backups` den Block `lifecycle { prevent_destroy = true }` durch `force_destroy = true` ersetzen, in `aws_s3_bucket.deploy` `force_destroy = true` ergänzen (die Buckets sind versioniert, ohne `force_destroy` scheitert das Löschen)
- `storage.tf`: in `aws_ecr_repository.app` `force_delete = true` ergänzen
- `compute.tf`: in `aws_ebs_volume.data` den Block `lifecycle { prevent_destroy = true }` entfernen, in `aws_instance.server` `disable_api_termination = false` setzen

Die geänderten Flags zuerst in den State schreiben, sonst greifen sie beim Löschen nicht:

```bash
terraform init -backend-config=backend.hcl
terraform apply -var-file=prod.tfvars -target=aws_s3_bucket.pdfs -target=aws_s3_bucket.backups \
  -target=aws_s3_bucket.deploy -target=aws_ecr_repository.app -target=aws_instance.server
```

Erwartet: nur `~ update in-place` an diesen fünf Ressourcen.

### 3. Abbauen

```bash
terraform plan -destroy -var-file=prod.tfvars -out=destroy.tfplan
terraform apply destroy.tfplan
terraform state list   # leer
rm destroy.tfplan
```

Der Plan zeigt etwa 90 Ressourcen. Das Profil `newsdigest` ist ein IAM-User, keine der gelöschten Rollen. Der Abbau sperrt sich also nicht selbst aus.

### 4. Reste löschen, die Terraform nicht kennt
DLM-Snapshots des Datenvolumes gehören nicht zum State und bleiben nach dem Abbau stehen:

```bash
aws ec2 describe-snapshots --owner-ids self --query 'Snapshots[].SnapshotId' --output text
aws ec2 delete-snapshot --snapshot-id <id>   # je Snapshot
```

Dann prüfen, dass nichts Kostenpflichtiges übrig ist: `describe-instances` (nur `terminated`), `describe-volumes`, `describe-addresses`, `describe-snapshots`, `ecr describe-repositories`, `s3 ls` (nur State-Bucket), `logs describe-log-groups`, `cloudwatch describe-alarms`.

### 5. Code zurücksetzen und Nacharbeiten

```bash
git checkout -- infra/terraform/compute.tf infra/terraform/storage.tf
```

- **Anthropic-API-Key** der Produktion in der Anthropic-Konsole widerrufen. Das Secret ist in AWS nur zum Löschen vorgemerkt, der Key selbst bleibt sonst gültig.
- **GitHub:** `cd.yml` startet nach jedem Merge auf `main` weiter und wartet auf die Freigabe für `prod`. Nicht freigeben, das Deployment scheitert ohne die AWS-Rollen. `infra.yml` scheitert bei Pull Requests unter `infra/`, solange die Plan-Rolle fehlt.

## Wiederaufbau

### 1. Secrets nach dem Abbau
Gelöschte Secrets bleiben 7 Tage zum Löschen vorgemerkt (`recovery_window_in_days` in `security.tf`). In dieser Zeit scheitert `terraform apply` an denselben Namen. Entweder die Frist abwarten oder die Secrets wiederherstellen und in den State übernehmen:

```bash
aws secretsmanager restore-secret --secret-id newsdigest/prod/ai/anthropic   # je Secret
ARN=$(aws secretsmanager describe-secret --secret-id newsdigest/prod/ai/anthropic --query ARN --output text)
terraform import -var-file=prod.tfvars 'aws_secretsmanager_secret.app["ai/anthropic"]' "$ARN"
```

Wiederhergestellte Secrets behalten ihre Werte. Ein widerrufener Anthropic-Key muss trotzdem durch einen neuen ersetzt werden.

### 2. Infrastruktur und Deployment
Wie beim ersten Aufbau, ab `aws-bootstrap.md` §4 (State-Bucket und Domain gibt es noch):

1. `terraform apply` (§4), SNS-Bestätigungsmail bestätigen
2. Secret-Werte eintragen (§5), wenn sie nicht wiederhergestellt wurden. Die DB-Passwörter dürfen neu sein, der PostgreSQL-Cluster ist neu.
3. SES-Domain wird per DKIM neu verifiziert (§6)
4. GitHub (§7): Die Rollennamen sind gleich, `terraform output github_role_arns` mit den Repository-Variablen vergleichen
5. Deployen über `cd.yml` (`deployment.md`) oder von Hand (§8)

### 3. Daten zurückspielen
Der Server darf den Backup-Bucket nicht lesen (`wiederherstellung.md`). Deshalb die lokalen Dumps zuerst in den neuen Backup-Bucket legen:

```bash
aws s3 cp "$A/backups/postgres/newsdigest-<zeitpunkt>.dump" "s3://$BACKUP_BUCKET/postgres/"
aws s3 cp "$A/backups/postgres/keycloak-<zeitpunkt>.dump" "s3://$BACKUP_BUCKET/postgres/"
```

Dann `newsdigest` nach `wiederherstellung.md` Variante A und `keycloak` nach `keycloak.md` "Backup und Wiederherstellung" einspielen. Nach dem Keycloak-Restore gilt wieder das Client-Secret der Engine-UI aus dem Dump. Das Secret `newsdigest/prod/keycloak/bpm` muss dazu passen (`keycloak.md` "Engine-UI").

Alte PDFs bei Bedarf mit `aws s3 sync "$A/pdfs" "s3://<pdf-bucket>"` zurücklegen. Die Deploy-Dateien kommen mit dem nächsten Deployment neu.

## Protokoll

| Datum | Was | Ergebnis |
|---|---|---|
| 14.12.2026 | Abbau nach erfolgreichem PoC | 652 Dateien lokal gesichert (Dumps vom 14.12.), 90 Ressourcen gelöscht, 5 DLM-Snapshots von Hand gelöscht; der Termination-Schutz der Instanz fiel erst beim Löschen auf und ist jetzt in Schritt 2 enthalten |
