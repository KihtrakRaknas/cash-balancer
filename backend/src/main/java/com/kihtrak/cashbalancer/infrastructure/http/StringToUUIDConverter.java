package com.kihtrak.cashbalancer.infrastructure.http;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Enforces the OpenAPI UUID format for Spring MVC path and query parameters.
 * {@link UUID#fromString(String)} accepts abbreviated values such as {@code 1-2-3-4-5}
 * and pads the missing digits with zeros. Checking the original text before parsing
 * prevents those values from silently identifying a resource.
 */
@Component
final class StringToUUIDConverter implements Converter<String, UUID> {

	private static final Pattern UUID_FORMAT = Pattern.compile(
			"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);

	/**
	 * Parses a full UUID with uppercase or lowercase hexadecimal digits.
	 *
	 * @param source request parameter in 8-4-4-4-12 format
	 * @return the UUID represented by the parameter
	 * @throws IllegalArgumentException if the parameter does not match the required format
	 */
	@Override
	public UUID convert(String source) {
		if (!UUID_FORMAT.matcher(source).matches()) {
			throw new IllegalArgumentException("Expected a UUID in 8-4-4-4-12 format");
		}
		return UUID.fromString(source);
	}
}
