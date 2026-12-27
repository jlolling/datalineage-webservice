# datalineage-webservice

Web application that shows data lineage as a graph. It reads the tables `nodes` and `edges`, which are filled by
[datalineage-analyse](https://github.com/jlolling/datalineage-analyse).

You pick a node from a list, and the page shows everything that flows into the node (its origin) and everything that
flows out of it (where it is used), across any number of steps.

## Screenshots

The lineage of the view `v_sales_by_region` (sample data, depth 2): where its data comes from on the left, where it
is used on the right. Shape and color show the type of a node.

![Lineage of a view in both directions](doc/images/lineage.png)

A click on a node shows its details with its inputs and outputs and highlights its neighbours.

![Details of a Talend job](doc/images/node-details.png)

The search narrows down the list of nodes. The page uses the language of the browser, here German, showing only the
origin of a table.

![German page with search and origin only](doc/images/search-german.png)

## Database tables

`nodes`

| Column        | Meaning                                                                                   |
|---------------|-------------------------------------------------------------------------------------------|
| `id`          | unique key, composed of location and name (e.g. `dwh/dim_customer`); the edges refer to it |
| `name`        | name that is displayed                                                                    |
| `location`    | where the node lives, e.g. the database of a table or the Talend project of a job          |
| `type`        | e.g. `Talend Job`, `Table`, `View`, `Python Script`                                       |
| `responsible` | who to ask about the node                                                                 |
| `description` | free text                                                                                 |

`edges`

| Column        | Meaning                                         |
|---------------|-------------------------------------------------|
| `input_node`  | id of the node the data comes from              |
| `output_node` | id of the node the data goes to                 |
| `type`        | `read`, `write`, `create`                       |
| `name`        | optional description, e.g. the component        |

The same name can exist in several locations (e.g. a table `customer` in two databases); these are different nodes
with different ids. The application only compares ids and does not build them itself.

Edges point in the direction the data flows: a job that reads a table is `table -> job` (`read`), a job that writes a
table is `job -> table` (`write`, `create`). Nodes that appear in `edges` but not in `nodes` are shown with their id
as name and the type `unknown`.

Scripts that create the tables (with comments on every column):

- MySQL 8.0 or later: [src/main/resources/sql/mysql/create_tables.sql](src/main/resources/sql/mysql/create_tables.sql)
- PostgreSQL: [src/main/resources/sql/postgresql/create_tables.sql](src/main/resources/sql/postgresql/create_tables.sql)
  (creates the tables in the current schema, can be run again)

There are no foreign keys from `edges` to `nodes` on purpose, so an edge can refer to a node that is not yet known.
For PostgreSQL add its JDBC driver with `-Dloader.path` (see below).

## MySQL database in Docker

`docker-compose.yml` starts MySQL 9.7 (compose project `datalineage-webservice`, container `datalineage-mysql`) with
the database `lineage`, user `lineage`, password `lineage`. On the first start it creates the tables with
`src/main/resources/sql/mysql/create_tables.sql` and loads the sample data from `docker/mysql/init/02-sample-data.sql`.

```bash
docker compose up -d --wait     # start
docker compose down             # stop, the data is kept in the volume
docker compose down -v          # stop and delete the data; the next start loads the sample data again
MYSQL_PORT=3307 docker compose up -d   # if port 3306 is taken
```

## Start the application

Requires Java 17 or later.

```bash
mvn clean install -Dmaven.install.skip=true
java -jar target/datalineage-webservice-1.1.0.jar
```

Then open http://localhost:8080/. Without further settings it connects to the MySQL container.

## Running as a service on Debian

[deploy/debian](deploy/debian) contains a systemd unit, so the service starts with the server and is restarted if it
fails. Tested on Debian 13 with OpenJDK 21 (Java 17 or later is required).

Layout on the server:

| Path                                                    | Content                                            |
|---------------------------------------------------------|----------------------------------------------------|
| `/opt/datalineage-webservice/datalineage-webservice.jar` | the application                                    |
| `/opt/datalineage-webservice/config/database.properties` | database connection (see below)                    |
| `/opt/datalineage-webservice/config/node-types.json`     | optional: look of the node types                   |
| `/opt/datalineage-webservice/drivers/`                   | optional: JDBC drivers of other databases          |
| `/etc/default/datalineage-webservice`                    | optional: `JAVA_OPTS` (memory ...) and `APP_ARGS` (e.g. `--server.port=8090`) |
| `/var/log/datalineage-webservice/`                       | log files (created by systemd)                     |

Installation (as root):

```bash
apt install openjdk-21-jre-headless
useradd --system --user-group --home-dir /opt/datalineage-webservice --no-create-home \
  --shell /usr/sbin/nologin datalineage
mkdir -p /opt/datalineage-webservice/config /opt/datalineage-webservice/drivers
install -m 644 datalineage-webservice-1.1.0.jar /opt/datalineage-webservice/datalineage-webservice.jar

# database connection, readable only by root and the service
cp src/main/resources/database.properties /opt/datalineage-webservice/config/   # then edit it
chown root:datalineage /opt/datalineage-webservice/config/database.properties
chmod 640 /opt/datalineage-webservice/config/database.properties

install -m 644 deploy/debian/datalineage-webservice.default /etc/default/datalineage-webservice
install -m 644 deploy/debian/datalineage-webservice.service /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now datalineage-webservice
```

Operation:

```bash
systemctl status datalineage-webservice
systemctl restart datalineage-webservice        # after a change of config/ or /etc/default/...
journalctl -u datalineage-webservice -f         # console output
tail -f /var/log/datalineage-webservice/datalineage-webservice.log
```

Update: copy the new jar to `/opt/datalineage-webservice/datalineage-webservice.jar` and restart the service.
The service runs as user `datalineage`, may only write its log directory and gets restarted 10 seconds after a crash.
Changes to the unit itself: `systemctl edit datalineage-webservice` (keeps them when the file is replaced).

## HTTPS with nginx

The application itself speaks plain HTTP. For HTTPS put nginx in front of it on the same server:
[deploy/debian/nginx-datalineage.conf](deploy/debian/nginx-datalineage.conf) redirects HTTP to HTTPS and passes the
requests on to `http://127.0.0.1:8080`. It works with nginx 1.22 (Debian 12) and 1.26 (Debian 13).

```bash
apt install nginx
cp deploy/debian/nginx-datalineage.conf /etc/nginx/sites-available/datalineage
# edit: server_name (twice), ssl_certificate, ssl_certificate_key
ln -s /etc/nginx/sites-available/datalineage /etc/nginx/sites-enabled/
nginx -t && systemctl reload nginx
```

Then let the application listen only locally, so it can be reached only through nginx. In
`/etc/default/datalineage-webservice`:

```bash
APP_ARGS="--server.address=127.0.0.1"
```

and `systemctl restart datalineage-webservice`.

The certificate:

- Internal server name (e.g. `lineage.firma.local`): ask your IT for a certificate of the internal certificate
  authority; the company computers trust it already. Put the certificate with the intermediate certificates into
  `/etc/ssl/certs/lineage.crt` and the key into `/etc/ssl/private/lineage.key` (`chmod 600`, owner root).
- Public DNS name: Let's Encrypt with `apt install certbot python3-certbot-nginx` and `certbot --nginx`.
- A self-signed certificate is only good for trying it out, browsers warn about it.

The configuration sends `Strict-Transport-Security`, so browsers use only HTTPS for this name once they have seen it.
Remove that line if the same name must still work without HTTPS. If your company already runs a central reverse
proxy, an entry there pointing to port 8080 of the server is enough (then do not restrict `server.address`).

## Database connection (generic JDBC)

The connection is configured in its own file `database.properties`. The copy in the jar
([src/main/resources/database.properties](src/main/resources/database.properties)) holds the defaults for the MySQL
container. To use another database without rebuilding, copy the file to `config/database.properties` in the folder
you start the application from, or give its path with `-Ddatalineage.database-config=<path>`, and edit it there.
Its values override the defaults. Environment variables (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_PASSWORD`, ...)
and arguments (`--spring.datasource.url=...`) override both.

| Property                              | Default                               | Meaning                                                |
|---------------------------------------|---------------------------------------|--------------------------------------------------------|
| `spring.datasource.url`               | `jdbc:mysql://localhost:3306/lineage` | JDBC URL                                               |
| `spring.datasource.username`          | `lineage`                             |                                                        |
| `spring.datasource.password`          | `lineage`                             |                                                        |
| `spring.datasource.driver-class-name` | from the URL                          | only needed if the driver is not detected from the URL |
| `datalineage.schema`                  | empty                                 | database (MySQL) or schema (PostgreSQL) of the tables; empty: the default of the connection |
| `datalineage.nodes-table`             | `nodes`                               | name of the nodes table, without schema                 |
| `datalineage.edges-table`             | `edges`                               | name of the edges table, without schema                 |

Example for an existing MySQL server where the tables are in the database `lineage_prod`, which is not the database
of the connection (`config/database.properties`):

```properties
spring.datasource.url=jdbc:mysql://dbserver:3306/
spring.datasource.username=lineage_reader
spring.datasource.password=secret
datalineage.schema=lineage_prod
```

The application then reads `lineage_prod.nodes` and `lineage_prod.edges` and needs only `SELECT` on them. It logs
the table names it uses at startup. Schema and table names must be plain names (letters, digits, `_`, `$`).

The MySQL driver is included in the jar. For another database put its driver jar into a folder and add the folder
with `loader.path`:

```bash
java -Dloader.path=drivers -Ddatalineage.database-config=/etc/datalineage/database.properties \
  -jar target/datalineage-webservice-1.1.0.jar
```

Other settings in `application.properties`: `server.port` (8080), `datalineage.max-nodes` (2000, the graph stops
growing at this number of nodes).

## Node types: shape and color

The look of the node types is configured in `node-types.json`. The copy in the jar
([src/main/resources/node-types.json](src/main/resources/node-types.json)) holds the defaults. An external file
`config/node-types.json` (setting `datalineage.node-types-file`) with the same structure replaces it. It is read
again on every page load, so a change needs no restart. If the external file has errors, they are logged and the
built-in configuration is used.

```json
{
	"types": [
		{ "match": ["job"],              "shape": "process",   "color": "#2f6fdf" },
		{ "match": ["view"],             "shape": "cylinder",  "color": "#8a5cf6" },
		{ "match": ["table"],            "shape": "cylinder",  "color": "#1f9d6b" },
		{ "match": ["report"],           "shape": "report",    "color": "#d6336c" },
		{ "match": ["sql"],              "shape": "document",  "color": "#5c940d" },
		{ "match": ["script", "python"], "shape": "document",  "color": "#d99a00" }
	],
	"default": { "shape": "ellipse", "color": "#8a94a6" }
}
```

- `match`: keywords. A node gets the entry if its `type` contains one of them (case ignored). The entries are
  checked in their order and the first match wins, so put more specific entries first (e.g. `sql` before
  `script`, otherwise an `SQL Script` would get the look of the other scripts).
- `default`: used for all nodes that match no entry (also for `unknown`).
- `color`: `#rrggbb`, used for the border; the fill is a light tint of it.
- `shape`: one shape name:
  - own shapes: `cylinder` (database drum), `process` (process arrow), `document` (sheet with a folded corner), `report` (sheet with a wavy
    bottom edge, the flowchart symbol for a report)
  - shapes of Cytoscape.js: `rectangle`, `round-rectangle`, `bottom-round-rectangle`, `cut-rectangle`, `ellipse`,
    `barrel`, `triangle`, `round-triangle`, `diamond`, `round-diamond`, `pentagon`, `round-pentagon`, `hexagon`,
    `round-hexagon`, `concave-hexagon`, `heptagon`, `round-heptagon`, `octagon`, `round-octagon`, `rhomboid`,
    `right-rhomboid`, `tag`, `round-tag`, `star`, `vee`

  An unknown name is shown as `ellipse` (with a warning in the browser console).

## Languages

The texts of the page come from `src/main/resources/messages_<lang>.properties` (UTF-8) and are chosen by the
language set in the browser (`Accept-Language`). Included: English (`messages.properties`, also used for every
language without its own file) and German (`messages_de.properties`).

Another language: copy `messages_de.properties` to e.g. `messages_fr.properties`, translate the values, set
`app.language=fr` and rebuild. `{0}`, `{1}` are replaced by values; keys ending with `.one` are used for the number 1.
The test `MessagesTest` checks that all language files have the same keys and that every key used in the page exists.

Data from the database (names, types, descriptions, edge types) is shown as it is stored.

## Logging

Logging uses Log4j2 (instead of Logback), configured in
[src/main/resources/log4j2-spring.xml](src/main/resources/log4j2-spring.xml): console and a daily rolling file
`logs/datalineage-webservice.log` (gzip, kept for 14 days, at most 20 MB per file).

- Folder: `logging.file.path` (default `logs`, relative to the working directory)
- Levels: `logging.level.<logger>`, e.g. `--logging.level.de.jlo.datalineage=DEBUG` logs every lineage query with
  its duration
- Own configuration: `--logging.config=/path/to/log4j2.xml`

At startup the application logs which database it is connected to and how many nodes it finds.

## Using the page

- Search field (name or location) and type filter narrow down the list of nodes. A click shows the lineage of that node.
- **Richtung** (direction): both, only origin (upstream), or only usage (downstream).
- **Tiefe** (depth): number of steps from the selected node, 0 = unlimited.
- Clicking a node shows location, type, responsible, id, description and its inputs and outputs, and highlights its
  neighbours. Clicking an edge shows its details. A double click on a node shows the lineage of that node.
- The URL holds the selection (`#node=<id>&direction=...&depth=...`), so a view can be bookmarked or sent to someone.
- **Refresh** reads the tables `nodes` and `edges` again (node list, type filter and the graph of the selected node),
  e.g. after a new run of `datalineage-analyse`. Selection, filters and the URL are kept.
- **PNG** saves the graph as an image.

## REST API

- `GET /api/messages`: the texts of the page in the language of the `Accept-Language` header
- `GET /api/node-types`: the content of `node-types.json`
- `GET /api/nodes`: all nodes `[{"id", "name", "location", "type", "responsible", "description"}]`
- `GET /api/lineage?node=<id>&direction=BOTH|UPSTREAM|DOWNSTREAM&depth=<n>`:
  `{"root": <id>, "nodes": [...], "edges": [{"inputNode", "outputNode", "type", "name"}], "truncated": false}`

## MCP server for AI assistants

The application is also an [MCP](https://modelcontextprotocol.io/) server, so AI assistants (Claude Code, Claude
Desktop, IDE plugins ...) can ask the lineage questions directly: where does the data of a table come from, what is
affected when a job changes, does the data of A reach B. Endpoint: `http://<host>:8080/mcp` (Streamable HTTP,
stateless). The tools only read.

| Tool | Purpose |
|------|---------|
| `search_nodes(text, type, location, limit)` | find nodes by id, name or description; the other tools need the id |
| `get_nodes(ids)` | all fields of nodes, including responsible and description |
| `get_lineage(nodeId, direction, depth, maxNodes)` | lineage `UPSTREAM`, `DOWNSTREAM` or `BOTH`, edges as `from -> to`; at most 200 nodes by default |
| `find_path(fromId, toId, maxDepth)` | shortest data flow path from one node to another |
| `list_node_types()` | node types and the number of nodes per type |

Register it in Claude Code:

```bash
claude mcp add --transport http datalineage http://localhost:8080/mcp
```

The endpoint has no authentication of its own, like the page. Behind nginx (see above) it is reachable under
`https://<server>/mcp`; protect it there if the lineage must not be visible to everybody. Switch it off with
`spring.ai.mcp.server.enabled=false`.

## License

Apache License 2.0, see [LICENSE](LICENSE). Bundled: [Cytoscape.js](https://js.cytoscape.org/) 3.35.1 and
[cytoscape-dagre](https://github.com/cytoscape/cytoscape.js-dagre) 4.1.0 (MIT).
