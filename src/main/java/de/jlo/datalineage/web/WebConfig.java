package de.jlo.datalineage.web;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

@Configuration
public class WebConfig {

	/**
	 * ETag from the content hash, so a browser notices a new version of the page and its scripts
	 * (Last-Modified of files in the jar is a fixed date and does not help).
	 * Not for "/": it is forwarded to index.html and the filter would send an empty body.
	 */
	@Bean
	public FilterRegistrationBean<ShallowEtagHeaderFilter> etagFilter() {
		FilterRegistrationBean<ShallowEtagHeaderFilter> registration = new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
		registration.addUrlPatterns("/index.html", "/app.js", "/app.css", "/favicon.ico", "/favicon.svg", "/lib/*");
		return registration;
	}

}
