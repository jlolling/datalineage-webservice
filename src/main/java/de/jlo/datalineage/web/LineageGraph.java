package de.jlo.datalineage.web;

import java.util.List;

/**
 * The lineage around one node.
 *
 * @param root      id of the selected node
 * @param nodes     all nodes of the graph, root included
 * @param edges     the edges between them
 * @param truncated true if the traversal stopped because of the depth or the node limit
 */
public record LineageGraph(String root, List<LineageNode> nodes, List<LineageEdge> edges, boolean truncated) {
}
