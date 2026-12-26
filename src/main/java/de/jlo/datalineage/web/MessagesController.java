package de.jlo.datalineage.web;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

import org.springframework.context.MessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Texts of the page in the language of the browser (Accept-Language), from messages_<lang>.properties.
 * The keys come from messages.properties; a key missing in a language file falls back to it.
 */
@RestController
@RequestMapping("/api")
public class MessagesController {

	static final String DEFAULT_MESSAGES = "messages.properties";

	private final MessageSource messageSource;
	private final Properties defaults;

	public MessagesController(MessageSource messageSource) throws IOException {
		this.messageSource = messageSource;
		this.defaults = PropertiesLoaderUtils.loadProperties(new ClassPathResource(DEFAULT_MESSAGES));
	}

	/**
	 * @param locale from Accept-Language (resolved by Spring)
	 * @return the texts as stored, placeholders {0} are replaced in the browser
	 */
	@GetMapping("/messages")
	public ResponseEntity<Map<String, String>> messages(Locale locale) {
		Map<String, String> messages = new TreeMap<>();
		for (String key : defaults.stringPropertyNames()) {
			messages.put(key, messageSource.getMessage(key, null, defaults.getProperty(key), locale));
		}
		String language = messages.get("app.language"); // language of the file that was used
		return ResponseEntity.ok()
				.header(HttpHeaders.VARY, HttpHeaders.ACCEPT_LANGUAGE)
				.header(HttpHeaders.CONTENT_LANGUAGE, language)
				.body(messages);
	}

}
