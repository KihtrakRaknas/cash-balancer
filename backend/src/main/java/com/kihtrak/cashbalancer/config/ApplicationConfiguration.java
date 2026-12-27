package com.kihtrak.cashbalancer.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class ApplicationConfiguration {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	/**
	 * Keeps JSON numbers and booleans from being silently converted to strings.
	 *
	 * @return the shared Jackson configuration for string properties
	 */
	@Bean
	JsonMapperBuilderCustomizer rejectImplicitStringConversions() {
		return builder -> builder.withCoercionConfig(String.class, config -> {
			config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail);
			config.setCoercion(CoercionInputShape.Float, CoercionAction.Fail);
			config.setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
		});
	}
}
