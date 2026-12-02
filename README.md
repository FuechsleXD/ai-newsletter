# AI News Digest

AI News Digest asks several AI models in parallel for the news of the past period on topics you define, checks what they return (period, reachable sources, duplicates), lets an aggregator model condense it and sends the result as an HTML mail with a one-page PDF infographic. A BPMN process in [CIB seven](https://cibseven.org) runs every digest; models, topics, schedules and recipients live in PostgreSQL, never in the process or the code. Every AI call is costed, and a monthly budget limits the spending.

The project is also a learning exercise: how to combine business process management with LLM calls in a clean way.

> The detailed documentation in [`ai-news-digest/docs/`](ai-news-digest/docs/README.md) is written in German. This README is the English overview.

## Status

Proof of concept, running in production on AWS (`eu-central-1`) since November 2026. Two research models (Claude Sonnet 5.5 and Claude Haiku 5.5) search in parallel; the aggregator model is set per topic in the database. All steps of the [roadmap](ai-news-digest/docs/13-roadmap.md) are done.

| Done | Later |
|---|---|
| BPMN process with parallel research, checks, aggregation, PDF, mail | More AI providers (the `NewsProvider` interface is ready; dropped for the PoC, see ADR-007) |
| Anthropic via Spring AI with web search, cost per call, monthly budget | Engine UI stage 2 (deeper integration into the React UI) |
| URL check with SSRF protection, duplicates across runs | |
| Scheduler from the database, catch-up after downtime, instance runs only in a weekly window | |
| Final infographic design, metrics and CloudWatch alarms | |
| REST API with OpenAPI, JWT security with Keycloak roles | |
| AWS with Terraform, CI (tests, coverage, Trivy) and CD (approval, SSM, smoke test, rollback) | |
| React UI: dashboard, topics, runs, costs, settings; dark/light, German/English | |
| Engine UI (CIB seven web client) under `/bpm` with Keycloak single sign-on | |

## Architecture

```mermaid
flowchart LR
  admin(["Operator<br/>browser"])
  inbox(["Recipients"])
  anthropic["Anthropic API<br/>Claude Sonnet 5.5 / Haiku 5.5<br/>+ web search"]
  web(["News sources<br/>on the web"])

  subgraph aws["AWS eu-central-1"]
    r53["Route 53<br/>DNS"]
    subgraph ec2["EC2 t4g (Graviton) · Docker Compose"]
      caddy["Caddy<br/>TLS (Let's Encrypt)<br/>reverse proxy"]
      ui["React UI<br/>static files"]
      app["Spring Boot app<br/>CIB seven engine<br/>Spring AI"]
      kc["Keycloak<br/>realm newsdigest"]
      pg[("PostgreSQL 18<br/>newsdigest: app + bpm<br/>keycloak")]
      gotenberg["Gotenberg<br/>HTML → PDF"]
    end
    ebs[("EBS<br/>data volume<br/>weekly snapshot")]
    s3[("S3<br/>PDFs, backups,<br/>release files")]
    sm["Secrets Manager"]
    ses["SES<br/>SMTP"]
    cw["CloudWatch<br/>logs, metrics, alarms"]
    sns["SNS<br/>alarm mails"]
    ecr["ECR<br/>app image"]
    evb["EventBridge Scheduler<br/>start / stop"]
    ssm["SSM<br/>deploy, port forwarding"]
  end

  admin -- HTTPS --> r53 -.-> caddy
  caddy -- "/" --> ui
  caddy -- "/api, /bpm" --> app
  caddy -- "/auth" --> kc
  app --> pg
  kc --> pg
  pg --- ebs
  app --> gotenberg
  app --> anthropic
  app -- "URL check<br/>(SSRF-safe)" --> web
  app --> s3
  app --> sm
  app --> ses --> inbox
  app -. logs, metrics .-> cw -.-> sns
  ecr -. image .-> ec2
  evb -. "Mon 06:30 / 08:00" .-> ec2
  ssm -. commands .-> ec2
```

- **Spring Boot backend** with the embedded **CIB seven** engine (Camunda 7 fork). The process `digestRun` orchestrates a run; thin delegates call services.
- **PostgreSQL** holds the configuration (providers, models with prices, topics, schedules, recipients, prompts) and all results in schema `app`, and the engine tables in schema `bpm`, both created by Flyway. Keycloak has its own database in the same server.
- **AI providers** sit behind a `NewsProvider` interface. A new model of a connected provider is a database row; a new provider is one more implementation. Anthropic is connected through Spring AI with its server-side web search.
- **Gotenberg** (headless Chromium) renders the PDF from the same Thymeleaf data as the mail.
- **Caddy** is the only public entry point. It serves the React UI, forwards `/api/*` and `/bpm` to the app and only the realm paths of `/auth` to Keycloak. Actuator, `/engine-rest`, the dev endpoints and the Keycloak admin console are not reachable from the outside.
- **One EC2 instance, no load balancer** (ADR-005). Containers restart on their own when the instance boots.

### AWS services

| Service | Used for |
|---|---|
| EC2 (t4g, Graviton) + EBS | The server: Docker Compose with Caddy, app, Keycloak, PostgreSQL, Gotenberg; data on its own encrypted EBS volume |
| EventBridge Scheduler | Starts the instance Monday 06:30 and stops it at 08:00 (Europe/Berlin), so it runs about 1.5 h a week |
| Data Lifecycle Manager | Weekly EBS snapshot of the data volume |
| S3 | PDFs of the digests, nightly and on-stop database dumps, deployment files (`releases/<tag>/`) |
| SES (SMTP interface) | Digest mails and operator mails; bounces and complaints go to SNS |
| Secrets Manager | Anthropic API key, database, SMTP and Keycloak secrets; the DB only stores secret names |
| ECR | arm64 app images, with a lifecycle policy |
| Route 53 | DNS of the domain, SES verification and mail-from records |
| CloudWatch | Logs (`/newsdigest/prod`), app metrics via Micrometer, alarms: incident open, run failed, budget warning, app missing, backup missing |
| SNS | Alarm and bounce notifications by mail |
| Systems Manager (SSM) | Deployments and admin commands without SSH; port forwarding to the Keycloak admin console |
| IAM + GitHub OIDC | Instance role, CD and Terraform roles for GitHub Actions without stored keys |
| AWS Budgets | Warns when the monthly AWS costs rise |

The whole infrastructure is Terraform in [`ai-news-digest/infra/terraform/`](ai-news-digest/infra/terraform/).

## How a run is started

A run always belongs to one topic. Every way to start one ends in the same place: `DigestProcessStarter.start(topicId)`, which refuses a second run while one of the topic is still active and starts the process `digestRun` with the topic ID as business key and variable.

```mermaid
flowchart LR
  subgraph window["Weekly time window (AWS)"]
    evb["EventBridge Scheduler<br/>Mon 06:30 start instance"] --> boot["Containers start<br/>app ready ~06:33"]
  end
  boot --> catchup["Catch-up on startup<br/>scheduled time missed ≤ 6 h<br/>and no run since?"]

  db[("Table schedule<br/>cron + time zone per topic<br/>reloaded every 60 s")] --> sched["DigestScheduler<br/>(Spring TaskScheduler)"]
  db --> catchup

  ui["React UI<br/>'Run now' (ADMIN)"] --> api["POST /api/v1/topics/{id}/runs<br/>404 unknown · 409 inactive or running<br/>422 budget reached · 429 rate limit"]
  dev["POST /dev/topics/{id}/runs<br/>(profile dev only)"]

  sched --> starter
  catchup --> starter
  api --> starter
  dev --> starter
  starter["DigestProcessStarter<br/>start(topicId)"] --> engine(["CIB seven<br/>process digestRun"])
```

- **On schedule:** the `DigestScheduler` reads cron expression and time zone of every active topic from the database and picks up changes without a restart. Production: one topic, Mondays at 07:00 Europe/Berlin.
- **Catch-up:** because the instance is off most of the week, the app checks on startup whether a scheduled time in the last 6 hours was missed and starts that run once (ADR-019).
- **By hand:** an `ADMIN` clicks "Jetzt ausführen" (run now) on a topic in the React UI.
- **Locally:** `POST /dev/topics/{topicId}/runs` without login, profile `dev` only.

Starting the process from the CIB seven Tasklist or Cockpit does not work: it has no `topicId`, and the first service task needs it.

## How a run works

```mermaid
flowchart TD
  start(["Run requested<br/>topicId"]) --> prepare["Prepare run<br/>period, models, prompt version"]
  prepare --> budget{"Monthly budget<br/>left?"}
  budget -- no --> skipped(["SKIPPED_BUDGET<br/>operator informed"])
  budget -- yes --> fork(("+"))
  fork --> r1["Research<br/>Claude Sonnet 5.5"]
  fork --> r2["Research<br/>Claude Haiku 5.5"]
  fork --> rn["Research<br/>model n"]
  r1 --> join(("+"))
  r2 --> join
  rn --> join
  join --> check["Check items<br/>in period · URL reachable (SSRF-safe)<br/>duplicate in run · duplicate of last 90 days"]
  check --> outcome{"Result?"}
  outcome -- no model succeeded --> failed(["FAILED"])
  outcome -- no valid item --> nonews(["NO_NEWS"])
  outcome -- valid items --> aggregate["Aggregate<br/>JSON contract,<br/>last headlines as context"]
  aggregate --> render["Render HTML + PDF<br/>PDF to S3"]
  render --> mail["Send mails<br/>one log entry per recipient"]
  mail --> done(["COMPLETED"])
```

1. The run is prepared (period, research models of the topic, current prompt version) and the monthly budget is checked.
2. All research models search the web **in parallel** (parallel multi-instance between two parallel gateways, each instance an asynchronous job) with the same versioned prompt. A limit per provider keeps concurrent calls in check. Each model returns news items as JSON: headline, summary, URL, publication date.
3. A failing model is recorded as `FAILED` after its retries; the others go on. Only when all have ended does the process continue.
4. The items are checked: outside the period, source not reachable (fetched with SSRF protection), duplicate within the run, already reported in the last 90 days.
5. The aggregator model condenses the valid items into a structured digest and sees the headlines of the last successful run to avoid repeating them.
6. HTML mail and PDF are rendered from the same data and sent to the recipients of the topic. A retried mail job never sends a mail twice.
7. After the run, a budget warning goes out when spending crosses the threshold. A maintenance job cancels runs stuck for more than 3 hours (`CANCELLED`).

Everything an LLM returns is treated as untrusted: texts are escaped in HTML and PDF, and URLs are only fetched with SSRF protection.

Details: [process](ai-news-digest/docs/04-prozess-bpmn.md), [architecture and packages](ai-news-digest/docs/02-architektur.md), [data model](ai-news-digest/docs/03-datenmodell.md), [prompts and eval history](ai-news-digest/src/main/resources/prompts/README.md).

## Sign-in and roles

```mermaid
sequenceDiagram
  autonumber
  actor U as Operator
  participant UI as React UI
  participant KC as Keycloak<br/>realm newsdigest
  participant API as Spring Boot app
  participant BPM as Engine UI /bpm

  U->>UI: open the start page
  UI->>KC: login (client newsdigest-ui,<br/>authorization code + PKCE)
  KC-->>UI: access token with realm roles
  UI->>API: request + Bearer token
  API-->>UI: data (VIEWER reads, ADMIN changes)
  U->>BPM: "Engine" link (ADMIN only)
  BPM->>KC: single sign-on (client newsdigest-bpm)
  KC-->>BPM: session, no second login
  BPM->>API: engine REST with the user's token
```

| Role | May |
|---|---|
| `VIEWER` | Read everything, open PDFs and mail previews, see costs |
| `ADMIN` | Also change configuration and budget, start runs, use the engine UI (Cockpit) |

The API is a stateless OAuth2 resource server; roles come from the Keycloak token. Brute-force protection and a password policy are on; there is no self-registration.

## Security

| Area | Measures |
|---|---|
| Network | Only Caddy is public (80/443, HTTPS with HSTS). No SSH port; admin access via SSM only. PostgreSQL and Gotenberg sit in a Docker network without internet access. Actuator, `/engine-rest`, the dev endpoints and the Keycloak admin console are not reachable from the outside; the smoke test checks this after every deployment |
| Authentication | Keycloak with authorization code + PKCE, brute-force lockout, password policy, optional TOTP. Tokens stay in browser memory only; refresh tokens rotate |
| Authorization | Default deny. The backend checks signature (RS256 only), issuer, audience, expiry and token type. `VIEWER` reads, `ADMIN` changes; a test makes sure no changing endpoint lacks the admin check. Engine UI and engine REST for `ADMIN` only, with engine authorizations on |
| Secrets | Only in AWS Secrets Manager; the database stores secret names. The instance role may read `newsdigest/prod/*` only; GitHub Actions uses OIDC, no stored keys |
| LLM output | Treated as untrusted: escaped in mail and PDF, shown as text in the UI. Source URLs are checked with SSRF protection (no private, loopback, link-local, metadata or special IPv6 ranges, re-checked after every redirect). Gotenberg may neither load URLs nor run JavaScript |
| Browser | CSP without inline scripts, `frame-ancestors 'none'`; the mail preview runs in a sandboxed frame. Same origin for UI, API, Keycloak and engine UI, so no CORS |
| AWS | IMDSv2 required, encrypted volumes, private versioned S3 buckets with TLS only, least-privilege IAM roles |
| Supply chain | Dependency review, Trivy image scan, Dependabot; the app container runs as non-root and contains no secrets |

Known trade-offs of the proof of concept: one server without a WAF (it runs only about 1.5 hours a week), no CSP on `/bpm` (the CIB seven web client needs an inline import map), `style-src 'unsafe-inline'` for the UI components, and a theoretical DNS-rebinding window in the URL check (only the status code is read; IMDSv2 blocks the metadata service). Details in [`docs/06-security.md`](ai-news-digest/docs/06-security.md).

## Tech stack

| Area | Choice |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Web, Spring Data JPA, Spring Mail, Jackson 3, Micrometer |
| Process engine | CIB seven 3.0 (embedded), web client under `/bpm` |
| AI | Spring AI 2.x with Anthropic: Claude Sonnet 5.5 and Claude Haiku 5.5 with web search |
| Database | PostgreSQL 18, Flyway, Hibernate `ddl-auto=validate` |
| PDF and mail | Thymeleaf HTML; PDF rendered by Gotenberg |
| API and security | REST API with springdoc OpenAPI, RFC 9457 problem details, Spring Security resource server, Keycloak 26 |
| Frontend | React 19, TypeScript (strict), Vite, Tailwind 4, shadcn/ui, TanStack Query, client generated from OpenAPI, react-oidc-context, German/English, dark/light |
| Tests | JUnit 5, Testcontainers, JaCoCo thresholds, Vitest + MSW; never real AI, mail or AWS calls |
| Runtime | Docker Compose, Caddy 2 |
| Infrastructure | Terraform with an S3 backend |
| CI/CD | GitHub Actions: CI, Terraform plan/apply, CD with approval via OIDC; Dependabot |

## Deployment

```mermaid
flowchart LR
  pr["Pull request"] --> ci["CI<br/>build, tests, coverage,<br/>lint, Trivy, Compose smoke test"]
  ci --> merge["Squash merge<br/>to main"]
  merge --> ci2["CI on main"]
  ci2 --> approve{"Approval<br/>environment prod"}
  approve --> build["Build arm64 image<br/>push to ECR<br/>release files to S3"]
  build --> start["Start the instance<br/>if it is stopped"]
  start --> deploy["Deploy via SSM<br/>docker compose up --wait"]
  deploy --> smoke{"HTTPS smoke test<br/>health, UI, API 401,<br/>realm, engine UI"}
  smoke -- ok --> stop["Stop the instance again<br/>if it was stopped"]
  smoke -- fails --> rollback["Roll back to the<br/>previous release"] --> stop
```

- **CI** (`ci.yml`): backend and frontend build, tests, coverage thresholds, lint and formatting, dependency review, image build with Trivy scan and a smoke test of the production Compose file.
- **CD** (`cd.yml`): after a green CI on `main`, it waits for approval in the GitHub environment `prod`, then builds, deploys and checks as shown above. AWS access uses OIDC only, no stored keys.
- **Infrastructure** (`infra.yml`): Terraform plan on pull requests, apply by hand with approval.

Runbooks (German): [AWS bootstrap](ai-news-digest/docs/betrieb/aws-bootstrap.md), [deployment and rollback](ai-news-digest/docs/betrieb/deployment.md), [time window](ai-news-digest/docs/betrieb/zeitfenster.md), [Keycloak](ai-news-digest/docs/betrieb/keycloak.md), [alarms](ai-news-digest/docs/betrieb/alarme.md), [first production run](ai-news-digest/docs/betrieb/erster-produktionslauf.md), [restore](ai-news-digest/docs/betrieb/wiederherstellung.md).

## Repository layout

```
.github/workflows/      ci.yml, cd.yml, infra.yml
ai-news-digest/
  src/main/java/        de.fuechsle.ainewsletter (packages in docs/02-architektur.md)
  src/main/resources/   processes/digest-run.bpmn, prompts/, templates/, db/migration/
  frontend/             React UI (served by Caddy from frontend/dist)
  docker/               Caddy, PostgreSQL init, Keycloak, smoke test
  infra/terraform/      AWS infrastructure
  infra/keycloak/       realm export for production
  infra/server/         deploy, backup and SSM helper scripts
  infra/cd/             scripts used by cd.yml
  docs/                 concept, architecture, ADRs, runbooks (German)
```

## Run it locally

Requirements: Java 21, Node 24, Docker. In `ai-news-digest/`:

```bash
cp .env.example .env              # add your Anthropic API key
docker compose up -d              # PostgreSQL, Keycloak, Mailpit, Gotenberg
./mvnw clean verify               # build, tests, coverage (Docker must run)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
cd frontend && npm ci && npm run dev   # UI on http://localhost:5173
```

Sign in with the local test users `admin` / `admin-local-only` or `viewer` / `viewer-local-only`. Models, topics, schedules and recipients are managed in the UI. Start a run with "Jetzt ausführen" in the UI or with `POST /dev/topics/{topicId}/runs`; the mail shows up in Mailpit at http://localhost:8025. The full walkthrough, including the `eval` profile that exports results and search traces for prompt work, is in the runbook [lokaler-testlauf.md](ai-news-digest/docs/betrieb/lokaler-testlauf.md).

## Design decisions

The reasons behind the main choices are recorded as ADRs in [`docs/entscheidungen/`](ai-news-digest/docs/entscheidungen/), for example:
- CIB seven as process engine, Spring Boot 4
- model choice and configuration in the database, not in BPMN or code
- parallel research as multi-instance
- Claude as the only provider for the PoC
- Gotenberg as PDF renderer, Keycloak as identity provider
- hosting without a load balancer, Terraform, instance only in a time window with catch-up
- English prompts and digest
