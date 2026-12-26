package de.jlo.datalineage.web;

import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the lineage tables.
 *
 * @param schema        where the tables are: the database in MySQL, the schema in PostgreSQL;
 *                      empty means the default of the connection (database in the JDBC URL, search_path)
 * @param nodesTable    name of the nodes table, without schema
 * @param edgesTable    name of the edges table, without schema
 * @param maxNodes      the traversal stops when a graph has reached this number of nodes
 * @param nodeTypesFile external node-types.json; if it does not exist, the one in the jar is used
 */
@ConfigurationProperties(prefix = "datalineage")
public record LineageProperties(
		@DefaultValue("") String schema,
		@DefaultValue("nodes") String nodesTable,
		@DefaultValue("edges") String edgesTable,
		@DefaultValue("2000") int maxNodes,
		@DefaultValue("./config/node-types.json") String nodeTypesFile) {

	/** names are put into the SQL, so only plain identifiers are allowed */
	private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");

	public LineageProperties {
		schema = schema == null ? "" : schema.trim();
		if (schema.isEmpty() == false) {
			checkName("datalineage.schema", schema);
		}
		checkName("datalineage.nodes-table", nodesTable);
		checkName("datalineage.edges-table", edgesTable);
		if (maxNodes < 1) {
			throw new IllegalArgumentException("datalineage.max-nodes must be at least 1");
		}
	}

	/** nodes table with the schema, as used in the SQL */
	public String qualifiedNodesTable() {
		return qualify(nodesTable);
	}

	/** edges table with the schema, as used in the SQL */
	public String qualifiedEdgesTable() {
		return qualify(edgesTable);
	}

	private String qualify(String table) {
		return schema.isEmpty() ? table : schema + "." + table;
	}

	private static void checkName(String property, String value) {
		if (value == null || NAME.matcher(value).matches() == false) {
			throw new IllegalArgumentException(property + " must be a plain name (letters, digits, _ and $, "
					+ "no schema or quotes), found: " + value);
		}
	}

}
