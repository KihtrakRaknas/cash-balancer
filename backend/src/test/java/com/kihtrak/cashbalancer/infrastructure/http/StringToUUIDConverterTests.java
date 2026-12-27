package com.kihtrak.cashbalancer.infrastructure.http;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@ExtendWith(MockitoExtension.class)
class StringToUUIDConverterTests {

	private static final String LOWERCASE_UUID = "2be8a631-fdae-4afd-ae38-e40b890c1f81";
	private static final String UPPERCASE_UUID = "2BE8A631-FDAE-4AFD-AE38-E40B890C1F81";
	private static final UUID EXPECTED_UUID = UUID.fromString(LOWERCASE_UUID);

	@InjectMocks
	private StringToUUIDConverter stringToUUIDConverter;

	@Nested
	class Convert {

		/**
		 * Accepts either case without changing the identifier.
		 *
		 * @param source full UUID text
		 */
		@ParameterizedTest
		@ValueSource(strings = {LOWERCASE_UUID, UPPERCASE_UUID})
		void acceptsFullUuid(String source) {
			assertThat(stringToUUIDConverter.convert(source)).isEqualTo(EXPECTED_UUID);
		}

		/**
		 * Rejects abbreviated or malformed request parameters.
		 *
		 * @param source invalid UUID text
		 */
		@ParameterizedTest
		@ValueSource(strings = {"1-2-3-4-5", "not-a-uuid", "", " " + LOWERCASE_UUID, LOWERCASE_UUID + " "})
		void rejectsInvalidUuid(String source) {
			assertThatIllegalArgumentException().isThrownBy(() -> stringToUUIDConverter.convert(source));
		}
	}
}
