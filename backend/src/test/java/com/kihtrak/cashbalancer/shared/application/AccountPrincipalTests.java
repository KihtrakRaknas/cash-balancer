package com.kihtrak.cashbalancer.shared.application;

import com.kihtrak.cashbalancer.shared.application.exception.RegistrationRequiredException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountPrincipalTests {

	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UUID USER_ID = UUID.randomUUID();
	private static final AccountPrincipal REGISTERED =
			new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());
	private static final AccountPrincipal UNREGISTERED =
			new AccountPrincipal(IDENTITY, Optional.empty(), Optional.empty());

	@Nested
	class RequireUserId {

		/** Returns the account linked to the authenticated identity. */
		@Test
		void returnsRegisteredUserId() {
			assertThat(REGISTERED.requireUserId()).isEqualTo(USER_ID);
		}

		/** An authenticated identity without an account still requires registration. */
		@Test
		void rejectsUnregisteredIdentity() {
			assertThatThrownBy(UNREGISTERED::requireUserId).isInstanceOf(RegistrationRequiredException.class);
		}
	}
}
