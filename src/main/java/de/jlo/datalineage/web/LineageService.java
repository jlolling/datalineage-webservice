package de.jlo.datalineage.web;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.stereotype.Service;

/**
 * Collects everything that flows into a node and everything that flows out of it.
 * Upstream and downstream are followed separately: the graph contains the sources
 * of the node and the targets of the node, not the other targets of its sources.
 */
@Service
public class LineageService {

	private static final Logger LOG = LogManager.getLogger(LineageService.class);

	/** type of nodes that are used in edges but missing in the nodes table */
	public static final String UNKNOWN_TYPE = "unknown";

	private final LineageRepository repository;
	private final int maxNodes;

	public LineageService(LineageRepository repository, LineageProperties properties) {
		this.repository = repository;
		this.maxNodes = properties.maxNodes();
	}

	public List<LineageNode> listNodes() {
		return repository.findAllNodes();
	}

	/**
	 * @param root      id of the selected node
	 * @param direction which side to follow
	 * @param maxDepth  number of edges to follow from the root, 0 or less means unlimited
	 */
	public LineageGraph lineage(String root, Direction direction, int maxDepth) {
		return lineage(root, direction, maxDepth, maxNodes);
	}

	/**
	 * @param limit stop at this number of nodes; it cannot exceed datalineage.max-nodes
	 */
	public LineageGraph lineage(String root, Direction direction, int maxDepth, int limit) {
		int maxNodes = Math.max(1, Math.min(limit, this.maxNodes));
		long start = System.currentTimeMillis();
		Set<String> nodeIds = new LinkedHashSet<>();
		nodeIds.add(root);
		Set<LineageEdge> edges = new LinkedHashSet<>();
		boolean truncated = false;
		if (direction != Direction.DOWNSTREAM) {
			truncated |= traverse(root, true, maxDepth, maxNodes, nodeIds, edges);
		}
		if (direction != Direction.UPSTREAM) {
			truncated |= traverse(root, false, maxDepth, maxNodes, nodeIds, edges);
		}
		Map<String, LineageNode> nodes = new LinkedHashMap<>();
		for (LineageNode node : repository.findNodes(nodeIds)) {
			nodes.putIfAbsent(node.id(), node);
		}
		List<LineageNode> result = new ArrayList<>();
		for (String id : nodeIds) {
			result.add(nodes.containsKey(id) ? nodes.get(id) : LineageNode.unknown(id));
		}
		long duration = System.currentTimeMillis() - start;
		if (truncated) {
			LOG.info("Lineage of {} ({}, depth {}) truncated at {} nodes, {} edges in {} ms",
					root, direction, maxDepth, result.size(), edges.size(), duration);
		} else {
			LOG.debug("Lineage of {} ({}, depth {}): {} nodes, {} edges in {} ms",
					root, direction, maxDepth, result.size(), edges.size(), duration);
		}
		return new LineageGraph(root, result, new ArrayList<>(edges), truncated);
	}

	/** the nodes with these ids, ids missing in the nodes table are left out */
	public List<LineageNode> findNodes(Collection<String> ids) {
		return repository.findNodes(ids);
	}

	/** true if the id is in the nodes table or used by an edge */
	public boolean exists(String id) {
		Set<String> ids = Set.of(id);
		return repository.findNodes(ids).isEmpty() == false
				|| repository.findEdgesOutOf(ids).isEmpty() == false
				|| repository.findEdgesInto(ids).isEmpty() == false;
	}

	public List<LineageNode> searchNodes(String text, String type, String location, int limit) {
		return repository.searchNodes(text, type, location, Math.max(1, Math.min(limit, maxNodes)));
	}

	public Map<String, Integer> countNodesByType() {
		return repository.countNodesByType();
	}

	/**
	 * Shortest way the data takes from one node to another (breadth first search downstream).
	 * @param maxDepth number of edges at most, 0 or less means unlimited
	 * @return the edges of the path in the order of the data flow, empty if there is none
	 *         (or if the search reached datalineage.max-nodes, then truncated is true)
	 */
	public LineagePath findPath(String from, String to, int maxDepth) {
		if (from.equals(to)) {
			return new LineagePath(from, to, List.of(), false);
		}
		Map<String, LineageEdge> reachedBy = new LinkedHashMap<>();
		reachedBy.put(from, null);
		Set<String> frontier = Set.of(from);
		int depth = 0;
		while (frontier.isEmpty() == false) {
			if (maxDepth > 0 && depth >= maxDepth) {
				return new LineagePath(from, to, List.of(), false);
			}
			Set<String> next = new LinkedHashSet<>();
			for (LineageEdge edge : repository.findEdgesOutOf(frontier)) {
				String target = edge.outputNode();
				if (reachedBy.containsKey(target)) {
					continue;
				}
				reachedBy.put(target, edge);
				if (target.equals(to)) {
					List<LineageEdge> path = new ArrayList<>();
					for (LineageEdge e = edge; e != null; e = reachedBy.get(e.inputNode())) {
						path.add(0, e);
					}
					return new LineagePath(from, to, path, false);
				}
				if (reachedBy.size() >= maxNodes) {
					return new LineagePath(from, to, List.of(), true);
				}
				next.add(target);
			}
			frontier = next;
			depth++;
		}
		return new LineagePath(from, to, List.of(), false);
	}

	/**
	 * Breadth first search in one direction.
	 * @return true if the search stopped before it reached the end
	 */
	private boolean traverse(String root, boolean upstream, int maxDepth, int maxNodes, Set<String> nodeIds, Set<LineageEdge> edges) {
		Set<String> visited = new LinkedHashSet<>();
		visited.add(root);
		Set<String> frontier = Set.of(root);
		int depth = 0;
		while (frontier.isEmpty() == false) {
			List<LineageEdge> found = upstream ? repository.findEdgesInto(frontier) : repository.findEdgesOutOf(frontier);
			if (maxDepth > 0 && depth >= maxDepth) {
				return found.isEmpty() == false;
			}
			Set<String> next = new LinkedHashSet<>();
			for (LineageEdge edge : found) {
				String neighbour = upstream ? edge.inputNode() : edge.outputNode();
				if (visited.contains(neighbour) == false && nodeIds.contains(neighbour) == false && nodeIds.size() >= maxNodes) {
					return true;
				}
				edges.add(edge);
				nodeIds.add(neighbour);
				if (visited.add(neighbour)) {
					next.add(neighbour);
				}
			}
			frontier = next;
			depth++;
		}
		return false;
	}

}
