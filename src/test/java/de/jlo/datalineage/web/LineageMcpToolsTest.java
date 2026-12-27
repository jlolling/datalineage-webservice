package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import de.jlo.datalineage.web.LineageMcpTools.Flow;
import de.jlo.datalineage.web.LineageMcpTools.LineageResult;
import de.jlo.datalineage.web.LineageMcpTools.PathResult;
import de.jlo.datalineage.web.LineageMcpTools.SearchResult;

@SpringBootTest
@ActiveProfiles("test")
class LineageMcpToolsTest {

	@Autowired
	private LineageMcpTools tools;

	@Test
	void searchFindsNameInAllLocations() {
		SearchResult result = tools.searchNodes("CUSTOMER", null, null, null);
		Set<String> ids = result.nodes().stream().map(LineageNode::id).collect(Collectors.toSet());
		assertTrue(ids.containsAll(Set.of("crm/customer", "stage/customer", "dwh/dim_customer")), ids.toString());
		assertFalse(result.more());
	}

	@Test
	void searchByTypeAndLocation() {
		SearchResult result = tools.searchNodes(null, "table", "stage", null);
		assertEquals(Set.of("stage/customer", "stage/orders"),
				result.nodes().stream().map(LineageNode::id).collect(Collectors.toSet()));
	}

	@Test
	void searchSearchesTheDescription() {
		SearchResult result = tools.searchNodes("scd type 2", null, null, null);
		assertEquals(List.of("dwh/dim_customer"), result.nodes().stream().map(LineageNode::id).toList());
	}

	@Test
	void searchTreatsWildcardsAsText() {
		// % and _ are wildcards of LIKE, here they must only match themselves
		assertEquals(0, tools.searchNodes("dim%customer", null, null, null).nodes().size());
		// as wildcard _ would also match stage/customer
		assertEquals(List.of("DWH_PROJECT/load_stage_customer"),
				tools.searchNodes("stage_c", null, null, null).nodes().stream().map(LineageNode::id).toList());
	}

	@Test
	void searchLimit() {
		SearchResult result = tools.searchNodes(null, null, null, 3);
		assertEquals(3, result.nodes().size());
		assertTrue(result.more());
	}

	@Test
	void getNodesLeavesOutUnknownIds() {
		List<LineageNode> nodes = tools.getNodes(List.of("dwh/fact_sales", "no/such/node"));
		assertEquals(1, nodes.size());
		assertEquals("Sales per order position and day.", nodes.get(0).description());
	}

	@Test
	void lineageDownstreamIsTheImpact() {
		LineageResult result = tools.getLineage("stage/orders", Direction.DOWNSTREAM, null, null);
		Set<String> ids = result.nodes().stream().map(LineageMcpTools.NodeSummary::id).collect(Collectors.toSet());
		assertTrue(ids.contains("tableau/Sales Dashboard"), ids.toString());
		assertFalse(ids.contains("erp/orders"));
		assertFalse(result.truncated());
		assertNull(result.hint());
		assertTrue(result.edges().contains(new Flow("stage/orders", "DWH_PROJECT/build_fact_sales", "read", "tDBInput_1")));
	}

	@Test
	void lineageWithNodeLimitIsTruncated() {
		LineageResult result = tools.getLineage("stage/orders", Direction.DOWNSTREAM, null, 3);
		assertEquals(3, result.nodes().size());
		assertTrue(result.truncated());
		assertNotNull(result.hint());
	}

	@Test
	void lineageOfMissingNodeIsAnError() {
		assertThrows(IllegalArgumentException.class, () -> tools.getLineage("no/such/node", null, null, null));
	}

	@Test
	void lineageOfIdOnlyUsedByEdges() {
		LineageResult result = tools.getLineage("cycle/table_b", Direction.BOTH, 1, null);
		assertEquals(LineageService.UNKNOWN_TYPE, result.nodes().get(0).type());
	}

	@Test
	void pathFromSourceToReport() {
		PathResult result = tools.findPath("erp/orders", "tableau/Sales Dashboard", null);
		assertTrue(result.found());
		List<Flow> path = result.path();
		assertEquals("erp/orders", path.get(0).from());
		assertEquals("tableau/Sales Dashboard", path.get(path.size() - 1).to());
		for (int i = 1; i < path.size(); i++) {
			assertEquals(path.get(i - 1).to(), path.get(i).from());
		}
		// erp/orders -> job -> stage/orders -> job -> fact_sales -> view -> script -> mart -> dashboard
		assertEquals(8, path.size());
	}

	@Test
	void noPathAgainstTheDataFlow() {
		PathResult result = tools.findPath("tableau/Sales Dashboard", "erp/orders", null);
		assertFalse(result.found());
		assertTrue(result.path().isEmpty());
		assertFalse(result.truncated());
	}

	@Test
	void pathLongerThanMaxDepthIsNotFound() {
		assertFalse(tools.findPath("erp/orders", "tableau/Sales Dashboard", 3).found());
	}

	@Test
	void pathInACycle() {
		assertTrue(tools.findPath("cycle/table_a", "cycle/job_b", null).found());
		assertTrue(tools.findPath("cycle/job_b", "cycle/job_a", null).found());
	}

	@Test
	void nodeTypes() {
		Map<String, Integer> types = tools.listNodeTypes();
		assertEquals(6, types.get("Talend Job")); // 4 sample jobs, 2 of the cycle
		assertEquals(1, types.get("View"));
	}

}
