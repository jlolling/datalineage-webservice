package de.jlo.datalineage.web;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LineageControllerTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void nodes() throws Exception {
		mvc.perform(get("/api/nodes"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].id", hasItem("dwh/fact_sales")))
				.andExpect(jsonPath("$[0].name").exists())
				.andExpect(jsonPath("$[0].location").exists())
				.andExpect(jsonPath("$[0].type").exists());
	}

	@Test
	void lineage() throws Exception {
		mvc.perform(get("/api/lineage").param("node", "stage/orders").param("direction", "UPSTREAM"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.root").value("stage/orders"))
				.andExpect(jsonPath("$.nodes.length()").value(4))
				.andExpect(jsonPath("$.edges[*].inputNode", hasItem("erp/orders")))
				.andExpect(jsonPath("$.truncated").value(false));
	}

	@Test
	void nodeTypes() throws Exception {
		mvc.perform(get("/api/node-types"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.types[0].match[0]").value("job"))
				.andExpect(jsonPath("$.types[0].shape").value("process"))
				.andExpect(jsonPath("$.default.shape").value("ellipse"));
	}

	@Test
	void favicons() throws Exception {
		mvc.perform(get("/favicon.ico"))
				.andExpect(status().isOk())
				.andExpect(header().exists("ETag"));
		mvc.perform(get("/favicon.svg"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("image/svg+xml")));
	}

	@Test
	void indexPage() throws Exception {
		mvc.perform(get("/index.html")).andExpect(status().isOk());
	}

	@Test
	void staticFilesAreRevalidatedByEtag() throws Exception {
		String etag = mvc.perform(get("/app.js"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-cache"))
				.andExpect(header().doesNotExist("Last-Modified"))
				.andReturn().getResponse().getHeader("ETag");
		mvc.perform(get("/app.js").header("If-None-Match", etag)).andExpect(status().isNotModified());
	}

}
