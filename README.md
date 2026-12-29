# CI/CD Health Monitor

**Is your pipeline healthy?** A self-hosted dashboard for GitHub Actions: success rate, p50 and p95 build times, queue time, **MTTR** (how long `main` stays broken), **flaky commits** (same SHA fails then passes, or passes on re-run), a 14-day trend, and an **alert when the default branch stays red** too long.

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3-6DB33F?logo=springboot&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-API-2088FF?logo=githubactions&logoColor=white)
![CI](https://github.com/shritej1808/cicd-health-monitor/actions/workflows/ci.yml/badge.svg)

> **AI assistants and new contributors:** read [`AGENTS.md`](AGENTS.md) first. It has exact metric definitions, the GitHub API usage, the file map, gotchas and the roadmap.

## Why
Teams feel CI pain (slow builds, random failures, main red for a day) but rarely measure it. These four numbers (success rate, duration, MTTR and flakiness) are what engineering managers and platform teams track, and GitHub doesn't show them across repos.

## Metrics
| Metric | Definition |
|---|---|
| Success rate | success ÷ (success + failure + timed_out); cancelled and skipped are ignored |
| p50 / p95 duration | `run_started_at` → `updated_at` of completed runs |
| Queue time | `created_at` → `run_started_at` |
| MTTR | default branch: first failure of a red streak → the run that turned it green |
| Flaky commits | same workflow + SHA with both failure and success, **or** success on `run_attempt > 1` |
| Score and grade | 60·success + 20·(1 − 5·flakyShare) + 20·(green now) → A–F |

## Quick start
```bash
mvn spring-boot:run                       # demo data, no token needed → http://localhost:8080
```
Your real repos:
```bash
export MONITOR_SOURCE=github
export MONITOR_REPOS=you/repo-a,you/repo-b
export GITHUB_TOKEN=github_pat_...        # fine-grained, read-only "Actions" + "Metadata"; optional for public repos
export MONITOR_WEBHOOK_URL=https://hooks.slack.com/services/...   # optional red-main alerts
mvn spring-boot:run
```

## API
| Method | Path | |
|---|---|---|
| GET | `/api/summary` | Overall numbers |
| GET | `/api/workflows` | Per-workflow health, worst first, with 14-day trend |
| GET | `/api/failures` | Failures in the last 7 days |
| GET | `/api/alerts` | Red-main alerts |
| POST | `/api/sync` | Pull from GitHub now |

## Local development (IDE)
1. Install JDK 21 and Maven 3.9+. IntelliJ: open `pom.xml` and run `CiHealthApplication`. VS Code: use the Java and Spring Boot packs.
2. `mvn verify`: metric unit tests, a GitHub client test against a mock server, and a demo-mode integration test; no network.

## License
MIT
