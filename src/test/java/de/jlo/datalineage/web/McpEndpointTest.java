package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;

/**
 * Talks to /mcp with the client of the MCP Java SDK, as an AI assistant would.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class McpEndpointTest {

	@LocalServerPort
	private int port;

	private McpSyncClient client() {
		McpSyncClient client = McpClient.sync(
				HttpClientStreamableHttpTransport.builder("http://localhost:" + port).endpoint("/mcp").build()).build();
		client.initialize();
		return client;
	}

	@Test
	void listsTheTools() {
		try (McpSyncClient client = client()) {
			Set<String> names = client.listTools().tools().stream().map(McpSchema.Tool::name).collect(Collectors.toSet());
			assertEquals(Set.of("search_nodes", "get_nodes", "get_lineage", "find_path", "list_node_types"), names);
			McpSchema.Tool lineage = client.listTools().tools().stream()
					.filter(t -> t.name().equals("get_lineage")).findFirst().orElseThrow();
			assertTrue(lineage.annotations().readOnlyHint());
			assertTrue(((Map<?, ?>) lineage.inputSchema().get("properties")).containsKey("nodeId"), lineage.inputSchema().toString());
			assertEquals("datalineage", client.getServerInfo().name());
		}
	}

	@Test
	void callsGetLineage() {
		try (McpSyncClient client = client()) {
			McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("get_lineage",
					Map.of("nodeId", "dwh/fact_sales", "direction", "UPSTREAM", "depth", 1)));
			assertFalse(Boolean.TRUE.equals(result.isError()));
			String text = ((McpSchema.TextContent) result.content().get(0)).text();
			assertTrue(text.contains("DWH_PROJECT/build_fact_sales"), text);
			assertFalse(text.contains("erp/orders"), text);
		}
	}

	@Test
	void unknownNodeGivesAnErrorResult() {
		try (McpSyncClient client = client()) {
			McpSchema.CallToolResult result = client.callTool(new McpSchema.CallToolRequest("get_lineage",
					Map.of("nodeId", "no/such/node")));
			assertTrue(result.isError());
			String text = ((McpSchema.TextContent) result.content().get(0)).text();
			assertTrue(text.contains("search_nodes"), text);
		}
	}

}
