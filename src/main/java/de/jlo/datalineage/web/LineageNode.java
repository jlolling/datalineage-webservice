package de.jlo.datalineage.web;

/**
 * A node of the lineage: Talend job, table, view, Python script ...
 *
 * @param id          unique key, composed of location and name; the edges refer to it
 * @param name        name that is displayed
 * @param location    where the node lives, e.g. the database of a table
 * @param type        e.g. Talend Job, Table, View, Python Script
 * @param responsible who to ask about the node
 * @param description free text
 */
public record LineageNode(String id, String name, String location, String type, String responsible, String description) {

	/** a node that is used in edges but missing in the nodes table */
	public static LineageNode unknown(String id) {
		return new LineageNode(id, id, null, LineageService.UNKNOWN_TYPE, null, null);
	}

}
