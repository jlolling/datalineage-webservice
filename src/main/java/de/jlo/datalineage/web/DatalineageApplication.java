package de.jlo.datalineage.web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class DatalineageApplication {

	public static void main(String[] args) {
		SpringApplication.run(DatalineageApplication.class, args);
	}

}
