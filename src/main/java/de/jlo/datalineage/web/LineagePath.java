package de.jlo.datalineage.web;

import java.util.List;

/**
 * The shortest way from one node to another, following the data flow.
 *
 * @param from      id of the start node
 * @param to        id of the target node
 * @param edges     the edges of the path in the order of the data flow, empty if no path was found
 * @param truncated true if the search stopped at datalineage.max-nodes before it found the target
 */
public record LineagePath(String from, String to, List<LineageEdge> edges, boolean truncated) {

	public boolean found() {
		return edges.isEmpty() == false || from.equals(to);
	}

}
