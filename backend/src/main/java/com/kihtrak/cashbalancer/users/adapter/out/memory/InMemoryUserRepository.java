package com.kihtrak.cashbalancer.users.adapter.out.memory;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Process-local profiles for development and tests. All identifiers are checked under the same lock. */
@Repository
@Profile("local")
public class InMemoryUserRepository implements UserRepository {

	private final Map<ExternalIdentity, UUID> accounts = new HashMap<>();
	private final Map<UUID, VersionedProfile> profiles = new HashMap<>();

	@Override
	public synchronized Optional<UUID> findByIdentity(ExternalIdentity identity) {
		return Optional.ofNullable(accounts.get(identity));
	}

	@Override
	public synchronized Optional<VersionedProfile> findById(UUID userId) {
		return Optional.ofNullable(profiles.get(userId));
	}

	@Override
	public synchronized Optional<UUID> findByUsername(String username) {
		return profiles.values().stream()
				.map(VersionedProfile::profile)
				.filter(profile -> profile.username().equalsIgnoreCase(username))
				.map(UserProfile::userId).findFirst();
	}

	@Override
	public synchronized Optional<UUID> findByVerifiedPhone(String phoneNumber) {
		return profiles.values().stream()
				.map(VersionedProfile::profile)
				.filter(profile -> profile.verifiedPhone().filter(phoneNumber::equals).isPresent())
				.map(UserProfile::userId).findFirst();
	}

	@Override
	public synchronized void createUser(ExternalIdentity identity, UserProfile profile) throws DuplicateRecordException {
		if (accounts.containsKey(identity) || profiles.containsKey(profile.userId())) {
			throw new DuplicateRecordException("Account ID already exists");
		}
		save(profile, 1);
		accounts.put(identity, profile.userId());
	}

	@Override
	public synchronized void updateUser(UserProfile profile, long expectedRevision)
			throws StaleRevisionException, DuplicateRecordException {
		var current = findById(profile.userId())
				.filter(stored -> stored.revision() == expectedRevision)
				.orElseThrow(() -> new StaleRevisionException("User", profile.userId(), expectedRevision));
		save(profile, current.revision() + 1);
	}

	private void save(UserProfile profile, long revision) {
		if (findByUsername(profile.username()).filter(id -> !id.equals(profile.userId())).isPresent()) {
			throw new DuplicateRecordException("Username already taken");
		}
		if (profile.verifiedPhone().flatMap(this::findByVerifiedPhone)
				.filter(id -> !id.equals(profile.userId())).isPresent()) {
			throw new DuplicateRecordException("Phone number already registered");
		}
		profiles.put(profile.userId(), new VersionedProfile(profile, revision));
	}

	/** Removes the local profile and releases its identifiers. */
	@Override
	public synchronized void deleteUser(UUID userId) {
		profiles.remove(userId);
		accounts.values().remove(userId);
	}
}
