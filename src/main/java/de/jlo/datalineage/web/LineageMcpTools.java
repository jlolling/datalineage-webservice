package de.jlo.datalineage.web;

import java.util.List;
import java.util.Map;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * Tools of the MCP server (endpoint /mcp): the same data as the page, for AI assistants.
 * All tools only read. The results are kept small: a lineage lists the nodes without their
 * description (get_nodes gives it) and stops at maxNodes.
 */
@Component
public class LineageMcpTools {

	static final int DEFAULT_SEARCH_LIMIT = 50;
	static final int DEFAULT_LINEAGE_NODES = 200;

	private final LineageService service;

	public LineageMcpTools(LineageService service) {
		this.service = service;
	}

	/** node of a lineage without description, to save space */
	public record NodeSummary(String id, String name, String type, String location, String responsible) {

		static NodeSummary of(LineageNode node) {
			return new NodeSummary(node.id(), node.name(), node.type(), node.location(), node.responsible());
		}

	}

	/** edge as from (input) and to (output), data flows from -> to */
	public record Flow(String from, String to, String type, String name) {

		static Flow of(LineageEdge edge) {
			return new Flow(edge.inputNode(), edge.outputNode(), edge.type(), edge.name());
		}

	}

	public record SearchResult(List<LineageNode> nodes, boolean more) {
	}

	public record LineageResult(String root, String direction, List<NodeSummary> nodes, List<Flow> edges,
			boolean truncated, String hint) {
	}

	public record PathResult(String from, String to, boolean found, List<Flow> path, boolean truncated, String hint) {
	}

	@McpTool(name = "search_nodes", title = "Search lineage nodes",
			description = "Finds nodes (tables, views, Talend jobs, scripts, reports ...) of the data lineage. "
					+ "The text is searched in id, name and description, case ignored. Start here: the other tools "
					+ "need the node id, which is composed of location and name; the same name can exist in "
					+ "several locations.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
	public SearchResult searchNodes(
			@McpToolParam(required = false, description = "text contained in id, name or description; empty lists all nodes") String text,
			@McpToolParam(required = false, description = "only nodes of this type (exact, case ignored), see list_node_types") String type,
			@McpToolParam(required = false, description = "only nodes of this location (exact, case ignored), e.g. a database or project") String location,
			@McpToolParam(required = false, description = "maximum number of nodes, default 50") Integer limit) {
		int max = limit == null || limit < 1 ? DEFAULT_SEARCH_LIMIT : limit;
		// one more than asked for tells whether there are more
		List<LineageNode> nodes = service.searchNodes(text, type, location, max + 1);
		boolean more = nodes.size() > max;
		return new SearchResult(more ? nodes.subList(0, max) : nodes, more);
	}

	@McpTool(name = "get_nodes", title = "Get node details",
			description = "Returns all fields of the nodes with these ids, including responsible and description. "
					+ "Ids that are not in the nodes table are left out.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
	public List<LineageNode> getNodes(
			@McpToolParam(description = "node ids, as returned by search_nodes or get_lineage") List<String> ids) {
		return service.findNodes(ids);
	}

	@McpTool(name = "get_lineage", title = "Get lineage of a node",
			description = "Returns the lineage around one node: UPSTREAM is everything its data comes from, "
					+ "DOWNSTREAM is everything its data flows into (impact of a change), BOTH is both. "
					+ "Edges point in the direction of the data flow (from -> to). Edge type is e.g. read, write "
					+ "or create, edge name the component that does it. Nodes of type 'unknown' are used by "
					+ "edges but missing in the nodes table.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
	public LineageResult getLineage(
			@McpToolParam(description = "id of the node, see search_nodes") String nodeId,
			@McpToolParam(required = false, description = "UPSTREAM, DOWNSTREAM or BOTH (default)") Direction direction,
			@McpToolParam(required = false, description = "number of edges to follow from the node, default 0 = unlimited") Integer depth,
			@McpToolParam(required = false, description = "stop at this number of nodes, default 200") Integer maxNodes) {
		checkExists(nodeId);
		Direction dir = direction == null ? Direction.BOTH : direction;
		int limit = maxNodes == null || maxNodes < 1 ? DEFAULT_LINEAGE_NODES : maxNodes;
		LineageGraph graph = service.lineage(nodeId, dir, depth == null ? 0 : depth, limit);
		String hint = graph.truncated()
				? "The lineage is incomplete (depth or node limit reached). Ask again with a greater depth or "
						+ "maxNodes, or ask for the lineage of one of the outer nodes."
				: null;
		return new LineageResult(graph.root(), dir.name(),
				graph.nodes().stream().map(NodeSummary::of).toList(),
				graph.edges().stream().map(Flow::of).toList(),
				graph.truncated(), hint);
	}

	@McpTool(name = "find_path", title = "Find data flow path",
			description = "Answers whether the data of one node flows (directly or indirectly) into another node "
					+ "and returns the shortest path as list of edges in the order of the data flow.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
	public PathResult findPath(
			@McpToolParam(description = "id of the node where the data comes from") String fromId,
			@McpToolParam(description = "id of the node where the data should arrive") String toId,
			@McpToolParam(required = false, description = "maximum number of edges, default 0 = unlimited") Integer maxDepth) {
		checkExists(fromId);
		checkExists(toId);
		LineagePath path = service.findPath(fromId, toId, maxDepth == null ? 0 : maxDepth);
		String hint = path.truncated()
				? "The search reached the node limit of the server before it found the target; a path may still exist."
				: null;
		return new PathResult(fromId, toId, path.found(), path.edges().stream().map(Flow::of).toList(),
				path.truncated(), hint);
	}

	@McpTool(name = "list_node_types", title = "List node types",
			description = "Returns the node types used in the lineage with the number of nodes of each type.",
			annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true, openWorldHint = false))
	public Map<String, Integer> listNodeTypes() {
		return service.countNodesByType();
	}

	private void checkExists(String id) {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("A node id is required, find it with search_nodes.");
		}
		if (service.exists(id) == false) {
			throw new IllegalArgumentException("There is no node with the id '" + id + "'. Find the id with search_nodes.");
		}
	}

}
