package de.jlo.datalineage.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MessagesTest {

	private static final String[] LANGUAGE_FILES = { "messages_de.properties" };
	private static final Path STATIC = Path.of("src/main/resources/static");

	@Autowired
	private MockMvc mvc;

	private static Set<String> keys(String file) throws Exception {
		Properties p = PropertiesLoaderUtils.loadProperties(new ClassPathResource(file));
		return new TreeSet<>(p.stringPropertyNames());
	}

	@Test
	void germanBrowser() throws Exception {
		mvc.perform(get("/api/messages").header("Accept-Language", "de-DE,de;q=0.9,en;q=0.8"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Language", "de"))
				.andExpect(header().string("Vary", "Accept-Language"))
				.andExpect(jsonPath("$['search.label']").value("Knoten suchen"))
				.andExpect(jsonPath("$['details.close']").value("Schließen"))
				.andExpect(jsonPath("$['app.language']").value("de"));
	}

	@Test
	void englishBrowser() throws Exception {
		mvc.perform(get("/api/messages").header("Accept-Language", "en-US"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Language", "en"))
				.andExpect(jsonPath("$['search.label']").value("Search nodes"));
	}

	@Test
	void otherLanguageGetsEnglishNotTheServerLanguage() throws Exception {
		mvc.perform(get("/api/messages").header("Accept-Language", "fr-FR"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$['search.label']").value("Search nodes"));
	}

	@Test
	void languageFilesHaveTheSameKeys() throws Exception {
		Set<String> defaults = keys(MessagesController.DEFAULT_MESSAGES);
		for (String file : LANGUAGE_FILES) {
			assertEquals(defaults, keys(file), file);
		}
	}

	@Test
	void everyKeyUsedInThePageExists() throws Exception {
		Set<String> defaults = keys(MessagesController.DEFAULT_MESSAGES);
		Set<String> used = new TreeSet<>();
		Matcher html = Pattern.compile("data-i18n(?:-placeholder|-title)?=\"([^\"]+)\"")
				.matcher(Files.readString(STATIC.resolve("index.html")));
		while (html.find()) {
			used.add(html.group(1));
		}
		Matcher js = Pattern.compile("\\bt(?:Count)?\\(\"([^\"]+)\"").matcher(Files.readString(STATIC.resolve("app.js")).replaceAll("(?m)^\\s*//.*$", ""));
		while (js.find()) {
			used.add(js.group(1));
		}
		assertTrue(used.size() > 30, "found only " + used);
		used.removeAll(defaults);
		assertTrue(used.isEmpty(), "keys missing in messages.properties: " + used);
	}

}
