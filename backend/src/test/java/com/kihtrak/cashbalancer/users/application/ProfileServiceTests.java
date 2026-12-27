package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository.VersionedProfile;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServiceTests {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final ExternalIdentity IDENTITY = new ExternalIdentity("issuer", "subject");
	private static final UserProfile USER = new UserProfile(
			USER_ID, "Alice", "alice", Optional.empty(), Optional.empty());
	private static final VersionedProfile STORED_PROFILE = new VersionedProfile(USER, 1);
	private static final AccountPrincipal REGISTERED_CALLER =
			new AccountPrincipal(IDENTITY, Optional.of(USER_ID), Optional.empty());
	private static final AccountPrincipal UNREGISTERED_CALLER =
			new AccountPrincipal(IDENTITY, Optional.empty(), Optional.empty());

	@Mock
	private UserRepository users;

	@InjectMocks
	private ProfileService service;

	@Nested
	class FindProfile {

		@Test
		void unregisteredCallerNeedsNoProfileLookup() {
			assertThat(service.findProfile(UNREGISTERED_CALLER)).isEmpty();
			verifyNoInteractions(users);
		}

		@Test
		void returnsTheCallersProfile() {
			when(users.findById(USER_ID)).thenReturn(Optional.of(STORED_PROFILE));

			assertThat(service.findProfile(REGISTERED_CALLER)).contains(USER);
		}
	}
}
