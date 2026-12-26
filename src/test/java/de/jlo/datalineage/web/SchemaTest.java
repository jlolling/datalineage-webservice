package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * The tables are in another schema than the default of the connection (MySQL: another database).
 */
@SpringBootTest(properties = {
		"datalineage.schema=lineage_prod",
		"spring.sql.init.schema-locations=classpath:schema-test/create.sql",
		"spring.sql.init.data-locations=classpath:schema-test/data.sql" })
@ActiveProfiles("test")
class SchemaTest {

	@Autowired
	private LineageService service;

	@Autowired
	private LineageRepository repository;

	@Test
	void readsTheTablesFromTheConfiguredSchema() {
		assertEquals(3, repository.countNodes());
		assertEquals(3, service.listNodes().size());
		LineageGraph graph = service.lineage("dwh/orders", Direction.UPSTREAM, 0);
		Set<String> ids = graph.nodes().stream().map(LineageNode::id).collect(Collectors.toSet());
		assertEquals(Set.of("dwh/orders", "etl/load_orders", "src/orders"), ids);
		assertEquals("Talend Job", graph.nodes().stream()
				.filter(n -> n.id().equals("etl/load_orders")).findFirst().orElseThrow().type());
	}

}
