package com.kihtrak.cashbalancer;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.Response;
import com.atlassian.oai.validator.model.SimpleResponse;
import com.atlassian.oai.validator.report.LevelResolverFactory;
import com.atlassian.oai.validator.report.JsonValidationReportFormat;
import org.springframework.test.web.servlet.client.ExchangeResult;

import java.nio.file.Path;

public final class OpenApiResponses {

	private static final OpenApiInteractionValidator VALIDATOR = OpenApiInteractionValidator
			.createForSpecificationUrl(Path.of("../api-spec/openapi.yaml").toUri().toString())
			// Avoid injecting additionalProperties: false into composed activity schemas.
			.withLevelResolver(LevelResolverFactory.withAdditionalPropertiesIgnored())
			.build();

	private OpenApiResponses() {}

	/**
	 * Checks an HTTP response against the OpenAPI contract.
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
			throw new AssertionError(JsonValidationReportFormat.getInstance().apply(report));
		}
	}
}
