package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs against the real server: MockMvc does not execute the forward from "/" to index.html.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class StartPageTest {

	@LocalServerPort
	private int port;

	@Test
	void rootDeliversThePage() throws Exception {
		HttpResponse<String> response = HttpClient.newHttpClient().send(
				HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/")).build(),
				HttpResponse.BodyHandlers.ofString());
		assertEquals(200, response.statusCode());
		// scripts and styles carry the build version, so browsers never use an old cached copy
		assertTrue(response.body().matches("(?s).*<script src=\"app\\.js\\?v=\\d{14}\"></script>.*"), response.body());
		assertTrue(response.body().matches("(?s).*href=\"app\\.css\\?v=\\d{14}\".*"), response.body());
		assertTrue(response.body().matches("(?s).*<link rel=\"icon\" href=\"favicon\\.ico\\?v=\\d{14}\".*"), response.body());
	}

}
