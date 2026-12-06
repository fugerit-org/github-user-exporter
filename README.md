# github-user-exporter

See [CHANGELOG.md](CHANGELOG.md) for a history of notable changes.


[![Keep a Changelog v1.1.0 badge](https://img.shields.io/badge/changelog-Keep%20a%20Changelog%20v1.1.0-%23E05735)](https://github.com/fugerit-org/github-user-exporter/blob/master/CHANGELOG.md)
[![Maven Central](https://img.shields.io/maven-central/v/org.fugerit.java/github-user-exporter.svg)](https://central.sonatype.com/artifact/org.fugerit.java/github-user-exporter)
[![Fugerit JBang Catalog](https://img.shields.io/badge/jbang%20catalog-github--user--exporter-0052cc?logo=jbang&logoColor=white)](https://jbang.fugerit.org/docs/tools/github-user-exporter.html)
[![license](https://img.shields.io/badge/License-Apache%20License%202.0-teal.svg)](https://opensource.org/licenses/Apache-2.0)
[![code of conduct](https://img.shields.io/badge/conduct-Contributor%20Covenant-purple.svg)](https://github.com/fugerit-org/fj-universe/blob/main/CODE_OF_CONDUCT.md)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=fugerit-org_github-user-exporter&metric=alert_status&branch=main)](https://sonarcloud.io/summary/new_code?id=fugerit-org_github-user-exporter&branch=main)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=fugerit-org_github-user-exporter&metric=coverage)](https://sonarcloud.io/summary/new_code?id=fugerit-org_github-user-exporter)


Lightweight Java 21 CLI application to fetch contributors, collaborators, and optionally issue/PR authors and assignees from a GitHub repository via the GitHub REST API (using standard JDK `java.net.http.HttpClient`), enrich each unique account with public profile metadata (`/users/{login}`), and export the aggregated dataset to **CSV** or **XLSX** using [Fugerit Venus Doc](https://github.com/fugerit-org/github-user-exporter).

## Requirements

- Java 21+
- Maven 3.9+

## Build

Build a self-contained executable JAR (includes all runtime dependencies) using the `singlepackage` profile:

```bash
mvn clean package -Psinglepackage
```

This produces `target/dist-github-user-exporter-1.0.0.jar`.

To build the standard JAR (with `Main-Class` in `META-INF/MANIFEST.MF` for JBang / Maven distribution) and run tests:

```bash
mvn clean package
```

## Usage

Run via [JBang](https://www.jbang.dev/):

```bash
jbang github-user-exporter@fugerit-org \
  --owner <owner> \
  --repo <repo> \
  --format <csv|xlsx> \
  --output <path>
```

Or run the self-contained JAR directly with `java -jar`:

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar \
  --owner <owner> \
  --repo <repo> \
  --format <csv|xlsx> \
  --output <path>
```

### CLI Options

| Option | Required | Default | Description |
| --- | :---: | --- | --- |
| `-o`, `--owner` | Yes | — | GitHub repository owner (user or organization). |
| `-r`, `--repo` | Yes | — | GitHub repository name. |
| `-f`, `--format` | Yes | — | Export format: `csv` or `xlsx`. |
| `-out`, `--output` | Yes | — | Destination output file path (parent directories are created automatically). |
| `-t`, `--token` | No | `GITHUB_TOKEN` env var | GitHub Personal Access Token (**recommended**; falls back to `GITHUB_TOKEN` environment variable when omitted; enables collaborator detection, higher rate limits, and private repositories; never logged). |
| `-im`, `-iim`, `--include-issues-mode` | No | `NONE` | Selectively include users from issues/PRs and append issue columns: `NONE`, `AUTHOR`, `ASSIGNEE`, `ALL` (or `BOTH`). |
| `-l`, `--lang` | No | `en` | Language tag for CLI messages, logs, role/activity values, and table headers (`en` or `it`). |
| `-h`, `--help`, `help` | No | — | Show help message and exit cleanly without network/file access. |
| `-v`, `-V`, `--version` | No | — | Print tool version and exit. |

> [!TIP]
> **Using a GitHub Token (`--token` / `-t` or `GITHUB_TOKEN` env var) is strongly recommended.**
> Unauthenticated GitHub REST API calls are limited to **60 requests per hour**, which can be quickly exhausted because the exporter enriches each unique user via `/users/{login}` and paginates contributors/issues. Passing a Personal Access Token (e.g., `-t "$GITHUB_TOKEN"` or exporting `GITHUB_TOKEN`) raises the limit to **5,000 requests per hour**, enables **Collaborator** role detection (for tokens with repository access), and supports **private repositories**. The token is never logged.

### Examples

Export contributors of `fugerit-org/github-user-exporter` to CSV (English):

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar \
  --owner fugerit-org \
  --repo github-user-exporter \
  --format csv \
  --output target/user-export.csv \
  --token "$GITHUB_TOKEN"
```

Export contributors, collaborators, issue authors, and assignees (with authored/assigned issue counts) to XLSX in Italian:

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar \
  -o fugerit-org \
  -r github-user-exporter \
  -f xlsx \
  -out target/contributori.xlsx \
  --include-issues-mode ALL \
  -l it \
  -t "$GITHUB_TOKEN"
```

Display localized help in Italian:

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar --lang it --help
```

## User Discovery & Exported Columns

The tool aggregates and deduplicates accounts across:
- Commit contributors (`/repos/{owner}/{repo}/contributors`)
- Repository collaborators (`/repos/{owner}/{repo}/collaborators`, when `--token` or `GITHUB_TOKEN` has access; otherwise falls back gracefully to `Contributor`)
- Issue and Pull Request authors and/or assignees (`/repos/{owner}/{repo}/issues?state=all`), selectively enabled via `--include-issues-mode` (`NONE`, `AUTHOR`, `ASSIGNEE`, `ALL`/`BOTH`) with per-user authored and assigned issue counts
- Public user profile metadata (`/users/{login}`, cached per unique user; falls back to `-` when `name` or `email` is not publicly exposed)

| API Field | English Header | Italian Header | Included When |
| --- | --- | --- | --- |
| `login` | Login | Utente | Always |
| `id` | ID | ID | Always |
| `name` | Name | Nome | Always |
| `email` | Email | Email | Always |
| computed role | Role (`Collaborator` / `Contributor`) | Ruolo (`Collaboratore` / `Contributore`) | Always |
| `html_url` | Profile URL | URL Profilo | Always |
| `type` | Type | Tipo | Always |
| `contributions` | Contributions | Contributi | Always |
| issue involvement | Activity (`Issue Author`, `Assignee`, or `-`) | Attività (`Autore Issue`, `Assegnatario`, o `-`) | `--include-issues-mode` != `NONE` |
| authored issue count | Authored Issues | Issue Create | `--include-issues-mode` != `NONE` |
| assigned issue count | Assigned Issues | Issue Assegnate | `--include-issues-mode` != `NONE` |

In XLSX output, the data is written to the `Users` worksheet with automatic column resizing enabled.

## Configuration & Customization

- **Venus Doc process configuration**: `src/main/resources/fm-doc-process-config.xml` (registers `OpenCSVTypeHandler` and `XlsxPoiTypeHandler` and the `users-report` FreeMarker chain).
- **Venus Doc template**: `src/main/resources/templates/users-report.ftlx` (XML-escaped FreeMarker template rendering `<table id="users-table">`).
- **Localization bundles**: `src/main/resources/messages_en.properties` and `src/main/resources/messages_it.properties`.

## Testing

```bash
mvn test
```

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) for guidelines on pull requests, reporting issues, and our [Code of Conduct](CODE_OF_CONDUCT.md).

## License

Licensed under the [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt).
