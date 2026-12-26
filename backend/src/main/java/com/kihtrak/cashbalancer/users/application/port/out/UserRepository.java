package com.kihtrak.cashbalancer.users.application.port.out;

import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.StaleRevisionException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.domain.ExternalIdentity;
import com.kihtrak.cashbalancer.users.domain.UserProfile;

import java.util.Optional;
import java.util.UUID;

/** Stores profiles and enforces unique usernames and verified phone numbers. */
public interface UserRepository {

	/**
	 * A profile and its revision read together.
	 *
	 * @param profile stored account data
	 * @param revision version to supply when updating the profile
	 */
	record VersionedProfile(UserProfile profile, long revision) {}

	/**
	 * Looks up an account by its permanent ID.
	 *
	 * @param userId account identifier
	 * @return the profile and its revision, or empty if the account does not exist
	 * @throws ReadFailureException if the profile lookup fails
	 */
	Optional<VersionedProfile> findById(UUID userId) throws ReadFailureException;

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
	 * Atomically replaces the profile and advances its revision if the stored revision matches.
	 *
	 * @param profile updated account data
	 * @param expectedRevision revision read before preparing the update
	 * @throws StaleRevisionException if the revision differs or the profile was deleted
	 * @throws DuplicateRecordException if another account owns the username or verified phone
	 * @throws WriteFailureException if the repository cannot commit the update
	 */
	void updateUser(UserProfile profile, long expectedRevision)
			throws StaleRevisionException, DuplicateRecordException, WriteFailureException;

	/**
	 * Removes the identity link, personal data and devices while preserving obligations under Deleted User placeholders.
	 *
	 * @param userId account to delete
	 * @throws WriteFailureException if the repository cannot commit the deletion
	 */
	void deleteUser(UUID userId) throws WriteFailureException;
}
