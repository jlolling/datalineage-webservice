package de.jlo.datalineage.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class LineageController {

	private final LineageService service;
	private final NodeTypeService nodeTypeService;

	public LineageController(LineageService service, NodeTypeService nodeTypeService) {
		this.service = service;
		this.nodeTypeService = nodeTypeService;
	}

	/** look (shape, color) of the node types, from node-types.json */
	@GetMapping("/node-types")
	public NodeTypeConfig nodeTypes() {
		return nodeTypeService.load();
	}

	/** all nodes for the selection list */
	@GetMapping("/nodes")
	public List<LineageNode> nodes() {
		return service.listNodes();
	}

	/** the graph around the node (its id): what flows into it and what flows out of it */
	@GetMapping("/lineage")
	public LineageGraph lineage(
			@RequestParam String node,
			@RequestParam(defaultValue = "BOTH") Direction direction,
			@RequestParam(defaultValue = "0") int depth) {
		return service.lineage(node, direction, depth);
	}

}
