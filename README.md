# Apache Jira → JSONL Scraper (Java)

A production-ready **Java 17** CLI that:
1) Scrapes issues (with comments & metadata) from **Apache’s public Jira** projects
2) Handles pagination, timeouts, 429/5xx with **exponential backoff** and **Retry-After**
3) Supports **resumable** runs via JSON checkpoints
4) Transforms raw issue JSON → **normalized JSONL** corpus, plus **derived task** records (summarization, classification, Q&A)

> Built with: **Maven**, **Picocli**, **Jackson**, Java **HttpClient**.

---

## Quick Start

### Prereqs
- Java 17+
- Maven 3.8+

### Setup
```bash
git clone <your-repo-url>
cd apache-jira-scraper-java
mvn -q -DskipTests package
```

### Scrape (3+ projects)
```bash
java -jar target/jira-scraper-jar-with-dependencies.jar scrape   --projects KAFKA,SPARK,HADOOP   --since 2022-01-01   --page-size 100   --out-dir data
```

### Transform → JSONL
```bash
java -jar target/jira-scraper-jar-with-dependencies.jar transform   --projects KAFKA,SPARK,HADOOP   --in-dir data/raw   --out-dir data/processed
```

### Merge JSONL
```bash
java -jar target/jira-scraper-jar-with-dependencies.jar merge-jsonl   --inputs data/processed/KAFKA.jsonl data/processed/SPARK.jsonl data/processed/HADOOP.jsonl   --output data/processed/apache-all.jsonl
```

### Docker (optional)
```bash
docker build -t apache-jira-scraper-java .
docker run --rm -v $(pwd)/data:/app/data apache-jira-scraper-java   java -jar app.jar scrape --projects KAFKA,SPARK,HADOOP --since 2022-01-01 --out-dir data
```

---

## Configuration

Environment variables (with defaults):

- `JIRA_BASE_URL` (default `https://issues.apache.org/jira`)
- `HTTP_TIMEOUT_SECONDS` (default `20`)
- `HTTP_MAX_RETRIES` (default `5`)
- `HTTP_BACKOFF_BASE_SECONDS` (default `1.0`)
- `HTTP_BACKOFF_MAX_SECONDS` (default `60.0`)

> You can also pass these as system properties, e.g., `-DJIRA_BASE_URL=...`

---

## Data Layout

```
data/
  raw/<PROJECT>/<ISSUE_KEY>.json     # one file per issue
  checkpoints/<PROJECT>.state.json   # { last_updated, last_start_at }
  processed/<PROJECT>.jsonl          # normalized + derived tasks
```

---

## Notes

- Uses `/rest/api/2/search` with **JQL** and **pagination** (`startAt`, `maxResults`)
- **429 aware**: honors `Retry-After`
- **Idempotent writes**: raw JSON overwrites safely
- **Resumable**: on re-run, JQL uses `updated >= last_updated` and dedupe by file existence
- **Derived tasks** are heuristic and deterministic—plug in LLM later if needed

## License
MIT
