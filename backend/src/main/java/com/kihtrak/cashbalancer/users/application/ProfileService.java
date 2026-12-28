package com.kihtrak.cashbalancer.users.application;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageService;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import com.kihtrak.cashbalancer.users.application.port.out.UserRepository;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;

@Service
public class ProfileService {

	private static final Logger LOGGER = LoggerFactory.getLogger(ProfileService.class);

	private final ImageService imageService;
	private final ImageStorage imageStorage;
	private final UserRepository userRepository;

	public ProfileService(UserRepository userRepository, ImageService imageService, ImageStorage imageStorage) {
		this.imageService = imageService;
		this.imageStorage = imageStorage;
		this.userRepository = userRepository;
	}

	/**
	 * Looks up the signed-in user's profile.
	 *
	 * @param accountPrincipal authenticated identity and its account mapping
	 * @return the authenticated user's profile, or empty before registration or after deletion
	 * @throws ReadFailureException if the profile lookup or image URL generation fails
	 */
	public Optional<ProfileDetails> findProfile(AccountPrincipal accountPrincipal) {
		return accountPrincipal.userId().flatMap(userRepository::findById).map(this::resolveProfileDetails);
	}

	private ProfileDetails resolveProfileDetails(UserProfile profile) {
		Optional<ImageDownload> imageDownload = profile.imageKey().map(imageStorage::generateDownloadUrl);
		return new ProfileDetails(profile, imageDownload);
	}

	/**
	 * Updates one editable field and retrieves the authenticated user's saved profile.
	 *
	 * @param accountPrincipal authenticated account
	 * @param name new display name when editing the name
	 * @param username new username when editing the username
	 * @return the profile after the update
	 * @throws IllegalArgumentException if both or neither field is supplied
	 * @throws RecordNotFoundException if the authenticated user has no registered account
	 * @throws DuplicateRecordException if the username is taken
	 * @throws WriteFailureException if the update cannot be confirmed
	 * @throws ReadFailureException if checking the username, reading the profile or generating its image URL fails
	 */
	public ProfileDetails updateProfile(AccountPrincipal accountPrincipal, Optional<String> name, Optional<String> username) {
		UUID userId = accountPrincipal.userId()
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		if (name.isPresent() == username.isPresent()) {
			throw new IllegalArgumentException("Provide exactly one of name or username");
		}
		if (name.isPresent()) {
			userRepository.updateDisplayName(userId, name.get());
		} else {
			userRepository.updateUsername(userId, username.orElseThrow());
		}
		return findProfile(accountPrincipal)
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
	}

	/**
	 * Replaces the profile image and removes the previous object after the write succeeds.
	 *
	 * @param accountPrincipal signed-in account
	 * @param input original JPEG stream owned by the caller
	 * @throws ReadFailureException if reading the current image reference fails
	 * @throws RecordNotFoundException if the account is missing
	 * @throws ImageService.InvalidImageException if the JPEG is invalid
	 * @throws ImageService.ImageTooLargeException if the upload exceeds the byte limit
	 * @throws IOException if the upload cannot be read
	 * @throws WriteFailureException if storage or the profile update cannot be confirmed
	 */
	public void updateProfileImage(AccountPrincipal accountPrincipal, InputStream input) throws IOException {
		UUID userId = accountPrincipal.userId()
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		byte[] jpeg = imageService.sanitizeJpeg(input);
		String key = imageStorage.uploadJpegImage(ImageType.PROFILE, jpeg);
		Optional<String> previous;
		try {
			previous = userRepository.updateProfileImage(userId, Optional.of(key));
		} catch (RecordNotFoundException | ReadFailureException failure) {
			// These failures precede the write. An uncertain commit could still reference the new key.
			deleteUnusedImage(key);
			throw failure;
		}
		previous.ifPresent(this::deleteUnusedImage);
	}

	/**
	 * Clears the profile image if present. Storage cleanup is best effort after the update succeeds.
	 *
	 * @param accountPrincipal signed-in account
	 * @throws ReadFailureException if reading the current image reference fails
	 * @throws RecordNotFoundException if the account is missing
	 * @throws WriteFailureException if the profile update cannot be confirmed
	 */
	public void deleteProfileImage(AccountPrincipal accountPrincipal) {
		UUID userId = accountPrincipal.userId()
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		Optional<String> previous = userRepository.updateProfileImage(userId, Optional.empty());
		previous.ifPresent(this::deleteUnusedImage);
	}

	private void deleteUnusedImage(String key) {
		try {
			imageStorage.deleteImage(key);
		} catch (WriteFailureException failure) {
			LOGGER.warn("Failed to delete unused profile image {}", key, failure);
		}
	}
}
