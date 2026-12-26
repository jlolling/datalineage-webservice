package de.jlo.datalineage.web;

import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the lineage tables.
 *
 * @param nodesTable name of the nodes table (columns name, type), may contain a schema: schema.nodes
 * @param edgesTable name of the edges table (columns input_node, output_node, type, name)
 * @param maxNodes   the traversal stops when a graph has reached this number of nodes
 */
@ConfigurationProperties(prefix = "datalineage")
public record LineageProperties(
		@DefaultValue("nodes") String nodesTable,
		@DefaultValue("edges") String edgesTable,
		@DefaultValue("2000") int maxNodes) {

	private static final Pattern TABLE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*(\\.[A-Za-z_][A-Za-z0-9_$]*)?");

	public LineageProperties {
		checkTableName("datalineage.nodes-table", nodesTable);
		checkTableName("datalineage.edges-table", edgesTable);
		if (maxNodes < 1) {
			throw new IllegalArgumentException("datalineage.max-nodes must be at least 1");
		}
	}

	private static void checkTableName(String property, String value) {
		if (value == null || TABLE_NAME.matcher(value).matches() == false) {
			throw new IllegalArgumentException(property + " is not a valid table name: " + value);
		}
	}

}
