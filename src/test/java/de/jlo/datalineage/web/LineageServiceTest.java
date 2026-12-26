package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class LineageServiceTest {

	private static final String JOB = "DWH_PROJECT/";

	@Autowired
	private LineageService service;

	private static Set<String> ids(LineageGraph graph) {
		return graph.nodes().stream().map(LineageNode::id).collect(Collectors.toSet());
	}

	private static LineageNode node(LineageGraph graph, String id) {
		return graph.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();
	}

	@Test
	void listNodes() {
		assertEquals(20, service.listNodes().size());
	}

	@Test
	void sameNameInDifferentLocationsAreDifferentNodes() {
		long customers = service.listNodes().stream().filter(n -> n.name().equals("customer")).count();
		assertEquals(2, customers);
		LineageGraph graph = service.lineage("crm/customer", Direction.DOWNSTREAM, 2);
		assertEquals(Set.of("crm/customer", JOB + "load_stage_customer", "stage/customer"), ids(graph));
	}

	@Test
	void nodePropertiesAreRead() {
		LineageGraph graph = service.lineage("dwh/dim_customer", Direction.BOTH, 1);
		LineageNode node = node(graph, "dwh/dim_customer");
		assertEquals("dim_customer", node.name());
		assertEquals("dwh", node.location());
		assertEquals("Table", node.type());
		assertEquals("DWH Team", node.responsible());
		assertEquals("Customer dimension, SCD type 2.", node.description());
	}

	@Test
	void upstreamContainsAllSourcesButNoTargets() {
		LineageGraph graph = service.lineage("dwh/fact_sales", Direction.UPSTREAM, 0);
		Set<String> ids = ids(graph);
		assertTrue(ids.containsAll(Set.of("dwh/fact_sales", JOB + "build_fact_sales", "stage/orders", JOB + "load_stage_orders",
				"erp/orders", "erp/order_items", "dwh/dim_customer", JOB + "build_dim_customer", "stage/customer",
				JOB + "load_stage_customer", "crm/customer", "crm/address")), ids.toString());
		assertFalse(ids.contains("dwh/v_sales_by_region"));
		assertEquals(12, ids.size());
		assertEquals(12, graph.edges().size()); // create and write of load_stage_orders are both kept
		assertFalse(graph.truncated());
	}

	@Test
	void downstreamContainsAllTargetsButNoSources() {
		LineageGraph graph = service.lineage("dwh/dim_customer", Direction.DOWNSTREAM, 0);
		assertEquals(Set.of("dwh/dim_customer", JOB + "build_fact_sales", "dwh/fact_sales", "dwh/v_sales_by_region",
				"reporting/export_sales_report.py", "mart/sales_report", "tableau/Sales Dashboard"), ids(graph));
	}

	@Test
	void bothDoesNotFollowSiblings() {
		LineageGraph graph = service.lineage("stage/customer", Direction.BOTH, 0);
		Set<String> ids = ids(graph);
		assertTrue(ids.contains("crm/customer"));
		assertTrue(ids.contains("mart/sales_report"));
		// stage/orders is another source of build_fact_sales, not a source of stage/customer
		assertFalse(ids.contains("stage/orders"));
	}

	@Test
	void depthLimitsAndMarksTruncated() {
		LineageGraph graph = service.lineage(JOB + "build_fact_sales", Direction.BOTH, 1);
		assertEquals(Set.of(JOB + "build_fact_sales", "stage/orders", "dwh/dim_customer", "dwh/fact_sales"), ids(graph));
		assertTrue(graph.truncated());
	}

	@Test
	void depthEqualToLongestPathIsNotTruncated() {
		LineageGraph graph = service.lineage("reporting/export_sales_report.py", Direction.DOWNSTREAM, 2);
		assertFalse(graph.truncated());
	}

	@Test
	void cycleTerminatesAndUnknownNodesGetUnknownType() {
		LineageGraph graph = service.lineage("cycle/table_a", Direction.BOTH, 0);
		assertEquals(Set.of("cycle/table_a", "cycle/job_a", "cycle/table_b", "cycle/job_b"), ids(graph));
		assertEquals(4, graph.edges().size());
		LineageNode tableB = node(graph, "cycle/table_b");
		assertEquals(LineageService.UNKNOWN_TYPE, tableB.type());
		assertEquals("cycle/table_b", tableB.name());
		assertNull(tableB.location());
	}

	@Test
	void nodeWithoutEdges() {
		LineageGraph graph = service.lineage("does/not/exist", Direction.BOTH, 0);
		assertEquals(1, graph.nodes().size());
		assertTrue(graph.edges().isEmpty());
	}

}
