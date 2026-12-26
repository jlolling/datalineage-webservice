package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class LineagePropertiesTest {

	private static LineageProperties props(String schema) {
		return new LineageProperties(schema, "nodes", "edges", 2000, "none");
	}

	@Test
	void withoutSchemaTheTablesAreUnqualified() {
		assertEquals("nodes", props("").qualifiedNodesTable());
		assertEquals("edges", props(null).qualifiedEdgesTable());
		assertEquals("nodes", props("  ").qualifiedNodesTable());
	}

	@Test
	void schemaIsPutInFrontOfTheTables() {
		assertEquals("lineage_prod.nodes", props("lineage_prod").qualifiedNodesTable());
		assertEquals("lineage_prod.edges", props(" lineage_prod ").qualifiedEdgesTable());
	}

	@Test
	void onlyPlainNamesAreAllowed() {
		assertThrows(IllegalArgumentException.class, () -> props("a.b"));
		assertThrows(IllegalArgumentException.class, () -> props("x; drop table nodes"));
		assertThrows(IllegalArgumentException.class, () -> props("`lineage`"));
		assertThrows(IllegalArgumentException.class,
				() -> new LineageProperties("", "lineage.nodes", "edges", 2000, "none"));
	}

}
