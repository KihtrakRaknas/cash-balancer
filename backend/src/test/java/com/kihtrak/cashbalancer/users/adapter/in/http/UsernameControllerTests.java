package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.UsernameAvailability;
import com.kihtrak.cashbalancer.users.application.UsernameService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsernameControllerTests {

	private static final String USERNAME = "alice";

	@Mock
	private UsernameService service;

	@InjectMocks
	private UsernameController controller;

	@Nested
	class CheckUsernameAvailability {

		/**
		 * Verifies that the response reports the availability returned by the service.
		 *
		 * @param available whether the username is available
		 */
		@ParameterizedTest
		@ValueSource(booleans = {true, false})
		void returnsAvailability(boolean available) {
			when(service.isAvailable(USERNAME)).thenReturn(available);

			ResponseEntity<UsernameAvailability> response = controller.checkUsernameAvailability(USERNAME);

			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
			assertThat(response.getBody()).isEqualTo(new UsernameAvailability(available));
		}

		/** Verifies that the response instructs clients to avoid caching the result. */
		@Test
		void preventsCaching() {
			when(service.isAvailable(USERNAME)).thenReturn(true);

			ResponseEntity<UsernameAvailability> response = controller.checkUsernameAvailability(USERNAME);

			assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		}
	}
}
