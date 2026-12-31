package com.kihtrak.cashbalancer.users.adapter.out.memory;

import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Process-local profiles for development and tests. All identifiers are checked under the same lock. */
@Repository
@Profile("local")
public class InMemoryUserRepository extends InMemoryRepository implements UserRepository {

	private final Map<ExternalIdentity, UUID> accounts = createMap();
	private final Map<UUID, UserProfile> profiles = createMap();

	@Override
	public synchronized Optional<UUID> findByIdentity(ExternalIdentity identity) {
		return Optional.ofNullable(accounts.get(identity));
	}

	@Override
	public synchronized Optional<UserProfile> findById(UUID userId) {
		return Optional.ofNullable(profiles.get(userId));
	}

	@Override
	public synchronized Optional<UUID> findByUsername(String username) {
		return profiles.values().stream()
				.filter(profile -> profile.username().equalsIgnoreCase(username))
				.map(UserProfile::userId).findFirst();
	}

	@Override
	public synchronized Optional<UUID> findByVerifiedPhone(String phoneNumber) {
		return profiles.values().stream()
				.filter(profile -> profile.verifiedPhone().filter(phoneNumber::equals).isPresent())
				.map(UserProfile::userId).findFirst();
	}

	@Override
	public synchronized void createUser(ExternalIdentity identity, UserProfile profile) throws DuplicateRecordException {
		if (accounts.containsKey(identity) || profiles.containsKey(profile.userId())) {
			throw new DuplicateRecordException("Account ID already exists");
		}
		save(profile);
		accounts.put(identity, profile.userId());
	}

	@Override
	public synchronized void updateDisplayName(UUID userId, String name) {
		UserProfile current = getUserProfileOrThrow(userId);
		profiles.put(userId, new UserProfile(userId, name, current.username(), current.verifiedPhone(), current.imageKey()));
	}

	@Override
	public synchronized void updateUsername(UUID userId, String username) {
		UserProfile current = getUserProfileOrThrow(userId);
		save(new UserProfile(userId, current.name(), username, current.verifiedPhone(), current.imageKey()));
	}

	@Override
	public synchronized Optional<String> updateProfileImage(UUID userId, Optional<String> imageKey) {
		UserProfile current = getUserProfileOrThrow(userId);
		profiles.put(userId, new UserProfile(userId, current.name(), current.username(), current.verifiedPhone(), imageKey));
		return current.imageKey();
	}

	private UserProfile getUserProfileOrThrow(UUID userId) {
		return findById(userId).orElseThrow(() -> new RecordNotFoundException("User not found"));
	}

	private void save(UserProfile profile) {
		if (findByUsername(profile.username()).filter(id -> !id.equals(profile.userId())).isPresent()) {
			throw new DuplicateRecordException("Username already taken");
		}
		if (profile.verifiedPhone().flatMap(this::findByVerifiedPhone)
				.filter(id -> !id.equals(profile.userId())).isPresent()) {
			throw new DuplicateRecordException("Phone number already registered");
		}
		profiles.put(profile.userId(), profile);
	}

	/** Removes the local profile and releases its identifiers. */
	@Override
	public synchronized void deleteUser(UUID userId) {
		profiles.remove(userId);
		accounts.values().remove(userId);
	}
}
