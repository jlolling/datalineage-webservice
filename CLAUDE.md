# CLAUDE.md

## Purpose
Spring Boot web application (Spring Boot 4.2, Java 17) that shows the data lineage stored in the tables `nodes` and `edges`
(written by `datalineage-analyse`) as a graph. Not a Talend component: no cimt maven plugin, no `src/main/components`.

## Data model
- `nodes(id, name, location, type, responsible, description)`: `id` is composed of location and name and is the only
  key; the same `name` can exist in several locations. The application never builds ids, it only compares them.
- `edges(input_node, output_node, type, name)`: `input_node`/`output_node` are node ids, direction = data flow.
- DDL and sample data: `docker/mysql/init/` (used by the MySQL container and by the tests).

## Structure
- `src/main/java/de/jlo/datalineage/web/`
  - `LineageRepository`: JDBC (`JdbcTemplate`) access to the two tables, IN lists chunked at 500. Table names come from
    `LineageProperties` (`datalineage.*`) and are checked against a regex because they are put into the SQL.
  - `LineageService`: breadth first search, upstream (edges whose `output_node` is in the frontier) and downstream
    (edges whose `input_node` is in the frontier) separately, so the siblings of a node are not included. Depth and
    `max-nodes` limit it; then `truncated` is true. Ids missing in `nodes` become `LineageNode.unknown(id)`.
  - `LineageController`: `GET /api/nodes`, `GET /api/lineage?node=<id>`.
- `src/main/resources/static/`: the page (`index.html`, `app.js`, `app.css`), plain JavaScript without a build step.
  `lib/` holds Cytoscape.js and cytoscape-dagre as downloaded files (no CDN, so it works in closed networks).
  Node types get their look from `NODE_STYLES` in `app.js` (matched by keyword in the type, case ignored). Layout
  spacing: dagre `nodeSep`/`rankSep`/`edgeSep` in `drawGraph`.

## Database
Generic JDBC via `spring.datasource.*`, kept in `src/main/resources/database.properties` (defaults for the MySQL
container). `application.properties` imports it with `spring.config.import`, followed by the optional external file
`${datalineage.database-config:./config/database.properties}`, which overrides it (`config/database.properties` is
in `.gitignore`). Only the MySQL driver is in the jar (`mysql-connector-j`); the spring-boot-maven-plugin uses
`layout ZIP` (PropertiesLauncher), so other drivers are added with `java -Dloader.path=<folder> -jar ...`.
H2 is test scope only. `DatabaseCheck` logs the database and the node count at startup and does not stop the
application if it fails.

`docker-compose.yml`: compose project `datalineage-webservice`, MySQL 9.7, database/user/password `lineage`, port
`${MYSQL_PORT:-3306}`. Init scripts run only when the volume is new (`docker compose down -v` to reload).

## Logging
Log4j2: `spring-boot-starter-logging` is excluded from every starter in `pom.xml` (also the test starters), and
`spring-boot-starter-log4j2` is added. Code logs with the Log4j API (`org.apache.logging.log4j.LogManager`).
`log4j2-spring.xml`: console + rolling file `${LOG_PATH}` (= `logging.file.path`, default `logs`).
Tests use `src/test/resources/log4j2-test.xml` (console only, no files).

## Static files and browsers
- Files in the jar carry the fixed date 1980 (reproducible build), so `Last-Modified` is switched off
  (`spring.web.resources.cache.*` in `application.properties`) and `WebConfig` registers a `ShallowEtagHeaderFilter`
  with `Cache-Control: no-cache`. Never put `/` into that filter: `/` is forwarded to `index.html` and the filter
  then sends an empty body. `StartPageTest` checks `/` against a real server (MockMvc does not run the forward).
- The page declares `color-scheme: only light` (meta tag and CSS); without it Safari and Chrome darken it in macOS
  dark mode. Node fills are opaque tints (`tint()` in `app.js`), not transparent colors.

## Build and run
```bash
docker compose up -d --wait
mvn clean install -Dmaven.install.skip=true
java -jar target/datalineage-webservice-0.1.0.jar     # http://localhost:8080/
```
Tests run on H2 in MySQL mode with the scripts from `docker/mysql/init` plus `src/test/resources/test-data.sql`
(a cycle and an id missing in `nodes`). Each Spring test context gets its own H2 database (`${random.uuid}`);
otherwise the second context fails on `create table`.
