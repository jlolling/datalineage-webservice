# CLAUDE.md

## Purpose
Spring Boot web application (Spring Boot 4.2, Java 17) that shows the data lineage stored in the tables `nodes` and `edges`
(written by `datalineage-analyse`) as a graph. Not a Talend component: no cimt maven plugin, no `src/main/components`.

## Data model
- `nodes(id, name, location, type, responsible, description)`: `id` is composed of location and name and is the only
  key; the same `name` can exist in several locations. The application never builds ids, it only compares them.
- `edges(input_node, output_node, type, name)`: `input_node`/`output_node` are node ids, direction = data flow.
- DDL: `src/main/resources/sql/mysql/create_tables.sql` (single source: mounted into the MySQL container and used by
  the tests on H2 in MySQL mode) and `src/main/resources/sql/postgresql/create_tables.sql` (`if not exists`,
  repeatable). A change to the tables must be made in both. No foreign keys from edges to nodes on purpose.
- Sample data: `docker/mysql/init/02-sample-data.sql` (plain inserts, also runs on PostgreSQL).

## Structure
- `src/main/java/de/jlo/datalineage/web/`
  - `LineageRepository`: JDBC (`JdbcTemplate`) access to the two tables, IN lists chunked at 500. Table names come from
    `LineageProperties` (`datalineage.*`): `schema` (MySQL database / PostgreSQL schema, empty = default of the
    connection) plus `nodes-table`/`edges-table`, joined by `qualifiedNodesTable()`/`qualifiedEdgesTable()`. All
    three are checked as plain identifiers because they are put into the SQL (no quoting).
  - `LineageService`: breadth first search, upstream (edges whose `output_node` is in the frontier) and downstream
    (edges whose `input_node` is in the frontier) separately, so the siblings of a node are not included. Depth and
    `max-nodes` limit it; then `truncated` is true. Ids missing in `nodes` become `LineageNode.unknown(id)`.
  - `LineageController`: `GET /api/nodes`, `GET /api/lineage?node=<id>`, `GET /api/node-types`.
  - `LineageMcpTools`: MCP server tools (`@McpTool` of Spring AI 2.1, `spring-ai-starter-mcp-server-webmvc`),
    endpoint `/mcp`, protocol `STATELESS` (settings `spring.ai.mcp.server.*` in `application.properties`, server
    version from `spring.application.version`). Tools: `search_nodes` (LIKE on id, name, description, `!` as escape
    character), `get_nodes`, `get_lineage` (nodes without description, default limit 200, capped by `max-nodes`),
    `find_path` (`LineageService.findPath`, BFS downstream), `list_node_types`. Unknown ids throw
    `IllegalArgumentException`, which the client gets as error result. Tool parameter names are the Java parameter
    names (camelCase). Tool descriptions are English only (not in the message files). `McpEndpointTest` talks to the
    real server with the client of the MCP Java SDK.
  - `NodeTypeService` / `NodeTypeConfig` / `NodeType`: look of the node types from `node-types.json` (external
    `datalineage.node-types-file`, default `./config/node-types.json`, else the one in the jar), read on every call,
    validated (shape name, `#rrggbb`, non-empty `match`); an invalid external file falls back to the built-in one.
- `src/main/resources/static/`: the page (`index.html`, `app.js`, `app.css`), plain JavaScript without a build step.
  `lib/` holds Cytoscape.js and cytoscape-dagre as downloaded files (no CDN, so it works in closed networks).
  `app.js` loads `/api/node-types` before the nodes; matching: first entry with a keyword contained in the type
  (case ignored), else `default`. Own shapes (`cylinder`, `process`, `document`, `report`) are polygons in `CUSTOM_SHAPES`
  (points -1..1, y down); such nodes get `shape: polygon` in their data plus `shapeName`, and a style per shape name
  sets `shape-polygon-points`. `cylinder` also gets the front edge of its lid as SVG background image
  (`cylinderLid`, data field `lid`, one per color) and is taller (`CYLINDER_HEIGHT`). A new own shape needs an entry there (and in the README list). Layout spacing:
  dagre `nodeSep`/`rankSep`/`edgeSep` in `drawGraph`.

## Languages (i18n)
- Texts: `src/main/resources/messages.properties` (English, fallback) and `messages_<lang>.properties` (UTF-8),
  Spring `MessageSource` with `spring.messages.fallback-to-system-locale=false` (otherwise an English browser on a
  German server would get German). `MessagesController` (`GET /api/messages`) returns all keys of
  `messages.properties` resolved for the `Accept-Language` locale, raw (placeholders `{0}` are replaced in the
  browser), with `Content-Language` and `Vary: Accept-Language`. `app.language` names the language of the file.
- Page: `index.html` uses `data-i18n`, `data-i18n-placeholder`, `data-i18n-title`; `app.js` uses `t(key, ...args)`
  and `tCount(key, n)` (key `.one` for 1). Messages and node types load before the nodes.
- A new text needs its key in every language file; `MessagesTest` fails otherwise (it also scans `index.html` and
  `app.js` for used keys, comment lines in `app.js` are ignored).

## Database
Generic JDBC via `spring.datasource.*`, kept in `src/main/resources/database.properties` (defaults for the MySQL
container). `application.properties` imports it with `spring.config.import`, followed by the optional external file
`${datalineage.database-config:./config/database.properties}`, which overrides it (`config/database.properties` is
in `.gitignore`). Only the MySQL driver is in the jar (`mysql-connector-j`); the spring-boot-maven-plugin uses
`layout ZIP` (PropertiesLauncher), so other drivers are added with `java -Dloader.path=<folder> -jar ...`.
H2 is test scope only. `DatabaseCheck` logs the database and the node count at startup and does not stop the
application if it fails.

`docker-compose.yml`: compose project `datalineage-webservice`, MySQL 9.7, database/user/password `lineage`, port
`${MYSQL_PORT:-3306}`. The table script and the sample data run only when the volume is new (`docker compose down -v` to reload).

## Logging
Log4j2: `spring-boot-starter-logging` is excluded from every starter in `pom.xml` (also the test starters and the
MCP starter), and `spring-boot-starter-log4j2` is added. Code logs with the Log4j API (`org.apache.logging.log4j.LogManager`).
`log4j2-spring.xml`: console + rolling file `${LOG_PATH}` (= `logging.file.path`, default `logs`).
Tests use `src/test/resources/log4j2-test.xml` (console only, no files).

## Static files and browsers
- Files in the jar carry the fixed date 1980 (reproducible build), so `Last-Modified` is switched off
  (`spring.web.resources.cache.*` in `application.properties`) and `WebConfig` registers a `ShallowEtagHeaderFilter`
  with `Cache-Control: no-cache`. Never put `/` into that filter: `/` is forwarded to `index.html` and the filter
  then sends an empty body. `StartPageTest` checks `/` against a real server (MockMvc does not run the forward).
- `index.html` is filtered by Maven (only this file, see `<resources>` in `pom.xml`): `@build.version@` (build
  time) is appended to the URLs of `app.js`, `app.css` and `lib/*`, so a new build is always loaded under new URLs.
  This was needed because Safari kept copies cached from before the `no-cache` change and never asked again.
  Keep `?v=@build.version@` on every script or style added to `index.html`.
- Favicon: `static/favicon.svg` is the source (red dot with an arrow going out), `static/favicon.ico` (16, 32, 48 px,
  PNG entries) is rendered from it. After changing the SVG regenerate the ICO, e.g.
  `magick favicon.svg -background none -define icon:auto-resize=48,32,16 favicon.ico`. Both are linked in
  `index.html` with `?v=@build.version@`.
- The page declares `color-scheme: only light` (meta tag and CSS); without it Safari and Chrome darken it in macOS
  dark mode. Node fills are opaque tints (`tint()` in `app.js`), not transparent colors.

## Screenshots in the README
`doc/images/*.png` (1600x900): headless Chrome against the running application with the sample data, controlled
over the DevTools protocol (`state.cy` for fit and `emit('tap')` for the detail panel, `Accept-Language: de-DE` for
the German one). Retake them after visible changes to the page.

## Deployment (Debian, systemd)
`deploy/debian/datalineage-webservice.service` (unit) and `datalineage-webservice.default` (becomes
`/etc/default/datalineage-webservice`: `JAVA_OPTS`, `APP_ARGS`, unbraced in `ExecStart` so systemd splits them).
Layout `/opt/datalineage-webservice` (jar renamed to `datalineage-webservice.jar`, `config/`, `drivers/` via
`-Dloader.path`), working directory there so `./config/...` resolves; logs via `LogsDirectory` and
`--logging.file.path=/var/log/datalineage-webservice`. `ProtectSystem=strict`: the service can only write its log
directory. `SuccessExitStatus=143` (Java after SIGTERM). User is created with `useradd` (not `adduser`, which is
missing on minimal systems). Tested in a Debian 13 container with systemd as PID 1: enable, boot start, crash
restart, clean stop, user, environment file, log directory.
`deploy/debian/nginx-datalineage.conf`: HTTPS reverse proxy to `127.0.0.1:8080`, HTTP redirects to HTTPS, HSTS.
No `http2 on;` (needs nginx 1.25.1, Debian 12 has 1.22). Tested with nginx 1.22 and 1.26 (config test, redirect,
page and API over HTTPS). Works behind a proxy without changes because the page uses only relative URLs; keep it so
(also under a sub path).

## Build and run
```bash
docker compose up -d --wait
mvn clean install -Dmaven.install.skip=true
java -jar target/datalineage-webservice-1.1.0.jar     # http://localhost:8080/
```
Tests run on H2 in MySQL mode with `sql/mysql/create_tables.sql`, the sample data plus `src/test/resources/test-data.sql`
(a cycle and an id missing in `nodes`). Each Spring test context gets its own H2 database (`${random.uuid}`);
otherwise the second context fails on `create table`.
