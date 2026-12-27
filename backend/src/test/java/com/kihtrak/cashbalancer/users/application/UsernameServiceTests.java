package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsernameServiceTests {

	private static final String USERNAME = "alex";
	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");

	@Mock
	private UserRepository users;

	@InjectMocks
	private UsernameService service;

	@Nested
	class IsAvailable {

		/** Verifies availability when the repository finds no owner. */
		@Test
		void unusedUsernameIsAvailable() {
			when(users.findByUsername(USERNAME)).thenReturn(Optional.empty());

			assertThat(service.isAvailable(USERNAME)).isTrue();
		}

		/** Verifies that an existing owner makes the username unavailable. */
		@Test
		void registeredUsernameIsTaken() {
			when(users.findByUsername(USERNAME)).thenReturn(Optional.of(USER_ID));

			assertThat(service.isAvailable(USERNAME)).isFalse();
		}
	}
}
