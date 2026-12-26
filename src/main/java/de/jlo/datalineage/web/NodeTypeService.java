package de.jlo.datalineage.web;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the look of the node types: the external file (datalineage.node-types-file) if it exists,
 * otherwise node-types.json from the jar. The file is read on every call, so changes need no restart.
 * An external file with errors is logged and the built-in configuration is used instead.
 */
@Service
public class NodeTypeService {

	private static final Logger LOG = LogManager.getLogger(NodeTypeService.class);
	static final String BUILT_IN = "node-types.json";

	private final JsonMapper jsonMapper;
	private final Path externalFile;

	public NodeTypeService(JsonMapper jsonMapper, LineageProperties properties) {
		this.jsonMapper = jsonMapper;
		this.externalFile = Path.of(properties.nodeTypesFile());
	}

	public NodeTypeConfig load() {
		if (Files.isRegularFile(externalFile)) {
			try (InputStream in = Files.newInputStream(externalFile)) {
				return read(in);
			} catch (Exception e) {
				LOG.error("Node types file {} cannot be used, using the built-in configuration: {}",
						externalFile.toAbsolutePath(), e.getMessage());
			}
		}
		try (InputStream in = new ClassPathResource(BUILT_IN).getInputStream()) {
			return read(in);
		} catch (Exception e) {
			throw new IllegalStateException("Built-in " + BUILT_IN + " is invalid: " + e.getMessage(), e);
		}
	}

	NodeTypeConfig read(InputStream in) {
		NodeTypeConfig config = jsonMapper.readValue(in, NodeTypeConfig.class);
		config.validate();
		return config;
	}

}
