# github-user-exporter

Lightweight Java 21 CLI application to fetch contributors from a GitHub repository via the GitHub REST API (using standard JDK `java.net.http.HttpClient`) and export them to **CSV** or **XLSX** using [Fugerit Venus Doc](https://github.com/fugerit-org/fj-doc).

## Requirements

- Java 21+
- Maven 3.9+

## Build

Build a self-contained executable JAR (includes all runtime dependencies) using the `singlepackage` profile:

```bash
mvn clean package -Psinglepackage
```

This produces `target/dist-github-user-exporter-1.0.0.jar`.

To build only the standard library JAR and run tests:

```bash
mvn clean package
```

## Usage

Run the CLI directly with `java -jar`:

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
| `-t`, `--token` | No | — | GitHub Personal Access Token (recommended for higher rate limits or private repositories; never logged). |
| `-l`, `--lang` | No | `en` | Language tag for CLI messages, logs, and table headers (`en` or `it`). |
| `-h`, `--help` | No | — | Show help message and exit. |
| `-V`, `--version` | No | — | Print version information and exit. |

### Examples

Export contributors of `fugerit-org/fj-doc` to CSV (English):

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar \
  --owner fugerit-org \
  --repo fj-doc \
  --format csv \
  --output target/user-export.csv
```

Export contributors to XLSX with Italian headers/logs and a GitHub token:

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar \
  -o fugerit-org \
  -r fj-doc \
  -f xlsx \
  -out target/contributori.xlsx \
  -l it \
  -t "$GITHUB_TOKEN"
```

Display localized help in Italian:

```bash
java -jar target/dist-github-user-exporter-1.0.0.jar --lang it --help
```

## Exported Columns

Each contributor row includes the following GitHub REST API fields:

| API Field | English Header | Italian Header |
| --- | --- | --- |
| `login` | Login | Utente |
| `id` | ID | ID |
| `html_url` | Profile URL | URL Profilo |
| `type` | Type | Tipo |
| `contributions` | Contributions | Contributi |

In XLSX output, the data is written to the `Contributors` worksheet with automatic column resizing enabled.

## Configuration & Customization

- **Venus Doc process configuration**: `src/main/resources/fm-doc-process-config.xml` (registers `OpenCSVTypeHandler` and `XlsxPoiTypeHandler` and the `users-report` FreeMarker chain).
- **Venus Doc template**: `src/main/resources/templates/users-report.ftlx` (XML-escaped FreeMarker template rendering `<table id="users-table">`).
- **Localization bundles**: `src/main/resources/messages_en.properties` and `src/main/resources/messages_it.properties`.

## Testing

```bash
mvn test
```

## License

Licensed under the [Apache License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt).
