package de.jlo.datalineage.web;

import java.sql.Connection;
import java.sql.DatabaseMetaData;

import javax.sql.DataSource;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Logs at startup which database is used and whether the lineage tables can be read.
 * A failure is logged, the application keeps running (the database may come up later).
 */
@Component
public class DatabaseCheck implements ApplicationRunner {

	private static final Logger LOG = LogManager.getLogger(DatabaseCheck.class);

	private final DataSource dataSource;
	private final LineageRepository repository;
	private final LineageProperties properties;

	public DatabaseCheck(DataSource dataSource, LineageRepository repository, LineageProperties properties) {
		this.dataSource = dataSource;
		this.repository = repository;
		this.properties = properties;
	}

	@Override
	public void run(ApplicationArguments args) {
		try (Connection connection = dataSource.getConnection()) {
			DatabaseMetaData meta = connection.getMetaData();
			LOG.info("Database: {} {} at {} as user {}", meta.getDatabaseProductName(), meta.getDatabaseProductVersion(),
					meta.getURL(), meta.getUserName());
		} catch (Exception e) {
			LOG.error("Cannot connect to the database: {}", e.getMessage(), e);
			return;
		}
		try {
			LOG.info("Lineage tables {} and {}: {} nodes", properties.qualifiedNodesTable(), properties.qualifiedEdgesTable(),
					repository.countNodes());
		} catch (Exception e) {
			LOG.error("Cannot read the lineage tables {} and {}: {}", properties.qualifiedNodesTable(), properties.qualifiedEdgesTable(),
					e.getMessage(), e);
		}
	}

}
