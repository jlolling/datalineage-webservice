package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.json.JsonMapper;

class NodeTypeServiceTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@TempDir
	Path dir;

	private NodeTypeService service(Path file) {
		return new NodeTypeService(JSON, new LineageProperties("", "nodes", "edges", 2000, file.toString()));
	}

	private static NodeTypeConfig parse(String json) {
		return new NodeTypeService(JSON, new LineageProperties("", "nodes", "edges", 2000, "none"))
				.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
	}

	private static NodeType typeFor(NodeTypeConfig config, String keyword) {
		return config.types().stream().filter(t -> t.match().contains(keyword)).findFirst().orElseThrow();
	}

	@Test
	void builtInConfiguration() {
		NodeTypeConfig config = service(dir.resolve("missing.json")).load();
		assertEquals("process", typeFor(config, "job").shape());
		assertEquals("cylinder", typeFor(config, "table").shape());
		assertEquals("cylinder", typeFor(config, "view").shape());
		assertEquals("document", typeFor(config, "script").shape());
		assertEquals("document", typeFor(config, "sql").shape());
		// "SQL Script" contains "script" too: the sql entry has to come first
		assertTrue(config.types().indexOf(typeFor(config, "sql")) < config.types().indexOf(typeFor(config, "script")));
		assertEquals("report", typeFor(config, "report").shape());
		assertEquals("ellipse", config.defaultType().shape());
	}

	@Test
	void externalFileOverridesAndIsReadAgain() throws Exception {
		Path file = dir.resolve("node-types.json");
		Files.writeString(file, """
				{ "types": [ { "match": ["job"], "shape": "star", "color": "#112233" } ],
				  "default": { "shape": "diamond", "color": "#445566" } }""");
		NodeTypeService service = service(file);
		assertEquals("star", service.load().types().get(0).shape());
		Files.writeString(file, """
				{ "types": [], "default": { "shape": "octagon", "color": "#445566" } }""");
		assertEquals("octagon", service.load().defaultType().shape());
	}

	@Test
	void invalidExternalFileFallsBackToBuiltIn() throws Exception {
		Path file = dir.resolve("node-types.json");
		Files.writeString(file, "{ \"types\": [ { \"match\": [], \"shape\": \"star\", \"color\": \"red\" } ] ");
		assertEquals("ellipse", service(file).load().defaultType().shape());
	}

	@Test
	void validationNamesTheWrongEntry() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> parse("""
				{ "types": [ { "match": ["job"], "shape": "process", "color": "#112233" },
				             { "match": ["table"], "shape": "rectangle", "color": "green" } ],
				  "default": { "shape": "ellipse", "color": "#445566" } }"""));
		assertTrue(e.getMessage().startsWith("types[1]: \"color\""), e.getMessage());
		e = assertThrows(IllegalArgumentException.class, () -> parse("""
				{ "types": [ { "match": [], "shape": "process", "color": "#112233" } ],
				  "default": { "shape": "ellipse", "color": "#445566" } }"""));
		assertTrue(e.getMessage().startsWith("types[0]: \"match\""), e.getMessage());
		e = assertThrows(IllegalArgumentException.class, () -> parse("{ \"types\": [] }"));
		assertEquals("\"default\" is missing", e.getMessage());
	}

	@Test
	void parsesDefaultKey() {
		NodeTypeConfig config = parse("""
				{ "types": [ { "match": ["a", "b"], "shape": "process", "color": "#112233" } ],
				  "default": { "shape": "ellipse", "color": "#445566" } }""");
		assertEquals(List.of("a", "b"), config.types().get(0).match());
		assertEquals("#445566", config.defaultType().color());
	}

}
