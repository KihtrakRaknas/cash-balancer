package com.kihtrak.cashbalancer.infrastructure.memory;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryUserRepositoryTests {

	private final InMemoryUserRepository users = new InMemoryUserRepository();
	private final UUID userId = UUID.randomUUID();

	@Test
	void usernameUniquenessIgnoresCase() {
		users.createUser(profile("Alex"));
		var duplicate = new UserProfile(UUID.randomUUID(), "Bob", "alex", true, Optional.empty(), Optional.empty());

		assertThatThrownBy(() -> users.createUser(duplicate)).isInstanceOf(DuplicateRecordException.class);
	}

	@Test
	void updateAdvancesTheProfileRevision() {
		users.createUser(profile("alice"));
		var original = users.findById(userId).orElseThrow();

		users.updateUser(profile("alex"), original.revision());

		var updated = users.findById(userId).orElseThrow();
		assertThat(updated.profile()).isEqualTo(profile("alex"));
		assertThat(updated.revision()).isEqualTo(original.revision() + 1);
	}

	@Test
	void staleUpdateCannotOverwriteANewerProfile() {
		users.createUser(profile("alice"));
		long revision = users.findById(userId).orElseThrow().revision();
		users.updateUser(profile("alex"), revision);

		assertThatThrownBy(() -> users.updateUser(profile("bob"), revision))
				.isInstanceOf(StaleRevisionException.class);
		assertThat(users.findById(userId).orElseThrow().profile()).isEqualTo(profile("alex"));
	}

	@Test
	void updateCannotRecreateADeletedUser() {
		users.createUser(profile("alice"));
		long revision = users.findById(userId).orElseThrow().revision();
		users.deleteUser(userId);

		assertThatThrownBy(() -> users.updateUser(profile("alex"), revision))
				.isInstanceOf(StaleRevisionException.class);
	}

	private UserProfile profile(String username) {
		return new UserProfile(userId, "Alice", username, true, Optional.empty(), Optional.empty());
	}
}
