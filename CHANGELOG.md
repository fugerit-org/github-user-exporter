# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.0.0] - 2026-12-06

### Added

- Java 21 LTS CLI application (`GithubUserExporterCli`) using Picocli, standard JDK `java.net.http.HttpClient`, and Fugerit Venus Doc (`fj-doc`) for CSV (`OpenCSVTypeHandler`) and XLSX (`XlsxPoiTypeHandler`) export.
- Core CLI options: `--owner` (`-o`), `--repo` (`-r`), `--format` (`-f`), `--output` (`-out`), `--token` (`-t`, with `GITHUB_TOKEN` environment variable fallback), and `--lang` (`-l`).
- Early CLI help (`-h`, `--help`, `help`) and version (`-v`, `-V`, `--version`) flag handling with lazy report exporter initialization (no network, environment, or Venus Doc bootstrap during help/version/invalid-argument runs) and dual JBang + standalone JAR usage synopsis.
- Internationalization (`ResourceBundle`) supporting English (`en`, default) and Italian (`it`) for CLI usage/help, console logs, error messages, and report table headers.
- GitHub REST API client (`GithubApiClient`) with pagination (`Link: rel="next"`), cycle protection, rate-limit/HTTP error handling, and user deduplication by login/ID.
- Role classification distinguishing repository **Collaborators** (when an authorized `--token` is provided) from **Contributors**.
- Cached public profile enrichment via `/users/{login}` to extract display `Name` and public `Email` (with graceful `"-"` fallback).
- Optional `--include-issues-mode` (`-im` / `-iim`) flag supporting `NONE` (default), `AUTHOR`, `ASSIGNEE`, and `ALL` / `BOTH` to discover issue/PR authors and assignees via `/repos/{owner}/{repo}/issues?state=all`.
- Per-user issue metrics (`Activity`, `Authored Issues`, `Assigned Issues`) conditionally appended as the last 3 report columns only when `--include-issues-mode` is active (11 columns when active, 8 columns when `NONE`), preserving Venus Doc table integrity.
- Standard JAR `Main-Class` and implementation version manifest entries (`maven-jar-plugin`) for JBang readiness, plus executable shaded JAR packaging via Maven `-Psinglepackage` (`java -jar target/dist-github-user-exporter-1.0.0.jar`).
- Unit and integration test suite covering `GithubApiClient`, `UserReportExporter`, `MessageResolver`, and `GithubUserExporterCli`.
- Usage and configuration documentation in `README.md`.

[Unreleased]: https://github.com/fugerit-org/github-user-exporter/commits/main
