# AGENTS.md: full context for AI assistants and contributors

Everything needed to continue **cicd-health-monitor** with no prior conversation. Read it fully and keep it current.

## 1. Purpose
- **Problem:** CI health (reliability, speed, flakiness, time-to-fix) is felt but not measured, especially across many repos. GitHub's UI shows runs, not trends.
- **Solution:** pull GitHub Actions runs, store them, compute per-workflow health, show a dashboard, and alert when the default branch stays red.
- **Non-goals now:** job- and step-level analysis, test-level flake detection (needs JUnit reports), other CI systems.

## 2. Stack
Java 21, Spring Boot 3.3 (web, JPA, validation, actuator), H2 file DB (Postgres driver included), `RestClient` for GitHub, static HTML and JS dashboard (bento CSS).

## 3. Data flow
```
@Scheduled (monitor.sync-interval-ms, default 10 min) or POST /api/sync
  → for each repo in monitor.repos: RunSource.fetch(repo, now − syncDays)
       DemoRunSource (default) | GitHubRunSource (monitor.source=github)
  → WorkflowRunRepository.saveAll (upsert by GitHub run id; re-runs update the same row)
  → raiseAlerts(): for each workflow currently red on the default branch ≥ red-alert-hours → Alert (dedupe repo|workflow|redSince) → webhook or log
GET /api/* → MonitorService.health() = MetricsCalculator.compute(runs in window, now, 14)
```

## 4. GitHub API usage (`source/GitHubRunSource`)
- `GET /repos/{owner}/{name}`: `default_branch` (cached per repo for the app's lifetime).
- `GET /repos/{owner}/{name}/actions/runs?per_page=100&page=N&created=>=YYYY-MM-DD`: up to 10 pages.
- Headers: `Accept: application/vnd.github+json`, `X-GitHub-Api-Version: 2022-11-28`, and `Authorization: Bearer` if a token is set.
- **Gotcha (fixed, keep the test):** never pass `owner/name` as a single URI variable; `{repo}` encodes the slash as `%2F` and GitHub returns 404. Use two variables. `GitHubRunSourceTest` guards this.
- Fields mapped: id, name→workflow, head_branch, head_sha, event, status, conclusion (nullable), run_attempt, created_at, run_started_at, updated_at, html_url. `defaultBranch = head_branch == default_branch`.
- Rate limits: 5,000 requests per hour with a token, 60 without. One sync costs `repos × (1 + pages)` requests.

## 5. Metric definitions (`metrics/MetricsCalculator`, pure and unit-tested)
- Groups by (repo, workflow).
- `decided` runs = completed with success, failure or timed_out. `failed()` = failure or timed_out.
- Success rate = success ÷ decided (1.0 if there are none), rounded to 3 decimals.
- Durations = `startedAt → updatedAt` for completed runs; p50 and p95 by nearest rank on sorted seconds.
- Average queue = mean of `createdAt → startedAt`.
- **Flaky commits** = SHAs (within the workflow) where decided runs include both failure and success, OR any success with `runAttempt > 1`.
- **MTTR**: walk default-branch decided runs in time order. The first failure starts a streak; the next success ends it, and repair time = streak start → that success's `updatedAt`. MTTR is the mean in minutes, rounded to 0.1.
- **redSince** = start of an open streak (null when green). `lastConclusion` = last default-branch decided run (or the last decided run of any branch if there is no default-branch data).
- Score = round(60·rate + 20·(1 − min(1, 5·flakyShare)) + 20·green), where flakyShare = flaky SHAs ÷ distinct decided SHAs. Grades: A ≥ 90, B ≥ 75, C ≥ 60, D ≥ 40, F.
- Trend = per UTC day for the last 14 days, success and failure counts.
- Results are sorted by score ascending (worst first).

## 6. Demo source
`DemoRunSource` is deterministic per repo (seeded by `repo.hashCode()`). It makes "CI" runs every 5–15h (about 12% failure, some cancelled, some passing on a re-run), occasional feature-branch runs, and "Deploy" after some successful CI runs. **For `*cloud-cost-guardrail`** the normal loop stops 6h before now and two failures at now−5h and now−2h are added, giving a guaranteed red streak (an alert after 2h). `DemoIntegrationTest` relies on this.

## 7. File map
| Path | Purpose |
|---|---|
| `MonitorProperties.java` | `monitor.*` (source, repos, github.token/apiUrl, syncDays, interval, redAlertHours, webhookUrl) |
| `domain/WorkflowRun*.java` | Entity (id = GitHub run id) and repository |
| `domain/Alert*.java` | Alert entity with a unique dedupe key, and repository |
| `source/*` | `RunSource`, GitHub, Demo |
| `metrics/*` | `WorkflowHealth` record and `MetricsCalculator` |
| `service/MonitorService.java` | Sync, health, summary, failures, alerts |
| `web/ApiController.java` | REST |
| `resources/static/*` | Dashboard (sparkline bars per day: lime all-green, yellow mixed, red all-failed) |

## 8. Tests
- `MetricsCalculatorTest`: rate (cancelled excluded), flaky (mixed SHA and re-run), MTTR 65.5 min, p50/p95/queue, trend size; current red streak, score 40 (D).
- `GitHubRunSourceTest`: `MockRestServiceServer` bound to `RestClient.Builder`; checks the URLs (incl. the encoded `created` filter), the auth header, the mapping, and a null conclusion while in progress.
- `DemoIntegrationTest`: 3 demo repos; first sync gives over 100 runs and exactly 1 alert, a second sync gives 0 new alerts; summary `red=1`, `workflows=6`; the worst workflow is cloud-cost-guardrail CI.
- Also verified manually against the live GitHub API on the owner's repos.

## 9. Roadmap
1. **Job- and step-level drill-down:** `GET /actions/runs/{id}/jobs`; find the slowest steps and the steps that fail most.
2. **Test-level flakiness:** download JUnit XML artifacts and track test cases that flip on the same SHA.
3. **DORA metrics:** deployment frequency and change lead time (commit → successful Deploy workflow) and change failure rate.
4. **GitHub App plus webhooks** (`workflow_run` events) instead of polling.
5. **Org mode:** discover all repos of an org or user automatically.
6. **Weekly digest** to Slack or email with week-over-week changes.
7. **Flyway and Postgres**, retention of old runs.

## 10. Verify a change
```bash
mvn -B verify
mvn spring-boot:run                     # demo → http://localhost:8080 → "Sync now"
MONITOR_SOURCE=github MONITOR_REPOS=shritej1808/dr-drill-simulator mvn spring-boot:run   # live check (public repo, no token needed)
```

## UI theme
The UI uses the shared kit `bento.css` + `theme.js` (identical copies in all of the owner's repos; edit the master copy and re-copy). This app uses `<html data-theme="ops">`; themes: bento, ops, finance, bank, chat, ai, link. `theme.js` sets `data-mode` (light/dark) from localStorage key `ui-mode`, falling back to the OS preference, and injects the toggle into `.top`. **Never hard-code colours** in pages or JS: use variables (`--ink`, `--muted`, `--surface`, `--surface-2`, `--line`, `--accent`, `--ok`, `--warn`, `--bad`, `--c1`..`--c5`). For SVG use `style="stroke:var(--c1)"`, because CSS variables don't work in presentation attributes. All URLs in the UI are relative so the app also works behind a path prefix (e.g. `/shritej1808/<app>/`).
