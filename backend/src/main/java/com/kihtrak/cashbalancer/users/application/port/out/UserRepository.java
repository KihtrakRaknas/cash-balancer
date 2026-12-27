package com.kihtrak.cashbalancer.users.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

import java.util.Optional;
import java.util.UUID;

/** Stores profiles and enforces unique usernames and verified phone numbers. */
public interface UserRepository {

	/**
	 * Looks up an account by its permanent ID.
	 *
	 * @param userId account identifier
	 * @return the profile, or empty if the account does not exist
	 * @throws ReadFailureException if the profile lookup fails
	 */
	Optional<UserProfile> findById(UUID userId) throws ReadFailureException;

	/**
	 * Resolves a username without regard to case.
	 *
	 * @param username username to resolve
	 * @return the account ID, or empty if the username is available
	 * @throws ReadFailureException if the username lookup fails
	 */
	Optional<UUID> findByUsername(String username) throws ReadFailureException;

	/**
	 * Looks up the verified owner of a phone number.
	 *
	 * @param phoneNumber phone number in E.164 format
	 * @return the account ID, or empty if no account owns the number
	 * @throws ReadFailureException if the phone lookup fails
	 */
	Optional<UUID> findByVerifiedPhone(String phoneNumber) throws ReadFailureException;

	/**
	 * Resolves the account linked to a provider identity.
	 *
	 * @param identity issuer and subject from a verified credential
	 * @return the linked account ID, or empty before registration
	 * @throws ReadFailureException if the lookup fails
	 */
	Optional<UUID> findByIdentity(ExternalIdentity identity) throws ReadFailureException;

	/**
	 * Creates a profile and reserves its identifiers and identity link atomically.
	 *
	 * @param identity external identity to link to this account
	 * @param profile initial account data
	 * @throws DuplicateRecordException if the identity, ID, username or verified phone is taken
	 * @throws WriteFailureException if the repository cannot commit the profile
	 */
	void createUser(ExternalIdentity identity, UserProfile profile) throws DuplicateRecordException, WriteFailureException;

	/**
	 * Atomically updates only the fields whose {@code Optional} contains a value.
	 * An empty {@code Optional} leaves the corresponding field unchanged.
	 *
	 * @param userId account to update
	 * @param name new display name, or empty to keep the current name
	 * @param username new username, or empty to keep the current username
	 * @return the saved profile with its lowercase username
	 * @throws MissingAccountException if the account no longer exists
	 * @throws DuplicateRecordException if another account owns the username
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	UserProfile updateProfileText(UUID userId, Optional<String> name, Optional<String> username)
			throws MissingAccountException, DuplicateRecordException, WriteFailureException;

	/**
	 * Atomically replaces or clears the profile image reference.
	 *
	 * @param userId account to update
	 * @param imageKey new storage key, or empty to remove the image
	 * @return the previous storage key, or empty if the account had no image
	 * @throws MissingAccountException if the account no longer exists
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	Optional<String> updateProfileImage(UUID userId, Optional<String> imageKey)
			throws MissingAccountException, WriteFailureException;

	/**
	 * Removes the identity link, personal data and devices while preserving obligations under Deleted User placeholders.
	 *
	 * @param userId account to delete
	 * @throws WriteFailureException if the repository cannot commit the deletion
	 */
	void deleteUser(UUID userId) throws WriteFailureException;
}
