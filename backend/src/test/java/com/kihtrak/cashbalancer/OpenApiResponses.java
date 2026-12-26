package com.kihtrak.cashbalancer;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.mockmvc.MockMvcResponse;
import com.atlassian.oai.validator.mockmvc.OpenApiMatchers.OpenApiValidationException;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.Response;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.LevelResolverFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.client.ExchangeResult;

import java.nio.file.Path;

@TestConfiguration(proxyBeanMethods = false)
public class OpenApiResponses {

	private static final OpenApiInteractionValidator VALIDATOR = OpenApiInteractionValidator
			.createForSpecificationUrl(Path.of("../api-spec/openapi.yaml").toUri().toString())
			// Avoid injecting additionalProperties: false into composed activity schemas.
			.withLevelResolver(LevelResolverFactory.withAdditionalPropertiesIgnored())
			.build();

	@Bean
	MockMvcBuilderCustomizer validateResponses() {
		// Invalid requests are intentional in tests of error responses.
		return builder -> builder.alwaysExpect(result -> {
			var request = result.getRequest();
			validate(request.getMethod(), request.getRequestURI(), MockMvcResponse.of(result.getResponse()));
		});
	}

	/**
	 * Checks a real HTTP response against the same contract used by MockMvc.
	 *
	 * @param result completed exchange including the response body
	 */
	public static void validate(ExchangeResult result) {
		var response = SimpleResponse.Builder.status(result.getStatus().value())
				.withBody(result.getResponseBodyContent());
		result.getResponseHeaders().forEach(response::withHeader);
		validate(result.getMethod().name(), result.getUrl().getPath(), response.build());
	}

	/**
	 * Checks a response against the documented operation and status code.
	 *
	 * @param method HTTP method
	 * @param path request path including the API prefix
	 * @param response HTTP response to validate
	 */
	public static void validate(String method, String path, Response response) {
		var report = VALIDATOR.validateResponse(path, Request.Method.valueOf(method), response);
		if (report.hasErrors()) {
			throw new OpenApiValidationException(report);
		}
	}
}
