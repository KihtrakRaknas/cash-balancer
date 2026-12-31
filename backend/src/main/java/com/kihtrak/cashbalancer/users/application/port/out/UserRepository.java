package com.kihtrak.cashbalancer.users.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.domain.ExternalIdentity;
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
	 * @throws ReadFailureException if checking account identifiers fails
	 * @throws WriteFailureException if the repository cannot commit the profile
	 */
	void createUser(ExternalIdentity identity, UserProfile profile)
			throws DuplicateRecordException, ReadFailureException, WriteFailureException;

	/**
	 * Updates only the account's display name.
	 *
	 * @param userId account to update
	 * @param name new display name
	 * @throws RecordNotFoundException if the account no longer exists
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	void updateDisplayName(UUID userId, String name)
			throws RecordNotFoundException, WriteFailureException;

	/**
	 * Stores the username in lowercase and enforces uniqueness atomically.
	 *
	 * @param userId account to update
	 * @param username new username
	 * @throws RecordNotFoundException if the account no longer exists
	 * @throws DuplicateRecordException if another account owns the username
	 * @throws ReadFailureException if the profile or username lookup fails
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	void updateUsername(UUID userId, String username)
			throws RecordNotFoundException, DuplicateRecordException, ReadFailureException, WriteFailureException;

	/**
	 * Atomically replaces or clears the profile image reference.
	 *
	 * @param userId account to update
	 * @param imageKey new storage key, or empty to remove the image
	 * @return the previous storage key, or empty if the account had no image
	 * @throws RecordNotFoundException if the account no longer exists
	 * @throws ReadFailureException if reading the current image reference fails
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	Optional<String> updateProfileImage(UUID userId, Optional<String> imageKey)
			throws RecordNotFoundException, ReadFailureException, WriteFailureException;

	/**
	 * Removes the identity link, personal data and devices while preserving obligations under Deleted User placeholders.
	 *
	 * @param userId account to delete
	 * @throws ReadFailureException if reading the account, devices or memberships fails
	 * @throws WriteFailureException if the repository cannot commit the deletion
	 */
	void deleteUser(UUID userId) throws ReadFailureException, WriteFailureException;
}
