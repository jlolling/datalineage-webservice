package de.jlo.datalineage.web;

import java.util.ArrayList;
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
		long start = System.currentTimeMillis();
		Set<String> nodeIds = new LinkedHashSet<>();
		nodeIds.add(root);
		Set<LineageEdge> edges = new LinkedHashSet<>();
		boolean truncated = false;
		if (direction != Direction.DOWNSTREAM) {
			truncated |= traverse(root, true, maxDepth, nodeIds, edges);
		}
		if (direction != Direction.UPSTREAM) {
			truncated |= traverse(root, false, maxDepth, nodeIds, edges);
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

	/**
	 * Breadth first search in one direction.
	 * @return true if the search stopped before it reached the end
	 */
	private boolean traverse(String root, boolean upstream, int maxDepth, Set<String> nodeIds, Set<LineageEdge> edges) {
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
