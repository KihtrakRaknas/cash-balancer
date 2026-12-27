package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.ProfilesApi;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.ProfileUpdate;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.MissingAccountException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Objects;
import java.util.Optional;

@RestController
class ProfileController implements ProfilesApi {

	private final ProfileService profileService;
	private final Converter<UserProfile, Profile> userProfileToProfileConverter;

	ProfileController(ProfileService profileService, Converter<UserProfile, Profile> userProfileToProfileConverter) {
		this.profileService = profileService;
		this.userProfileToProfileConverter = userProfileToProfileConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> getProfile() {
		UserProfile user = profileService.findProfile(getAuthenticatedAccountPrincipal())
				.orElseThrow(MissingAccountException::new);
		return ResponseEntity.ok(userProfileToProfileConverter.convert(user));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> updateProfile(ProfileUpdate patch) {
		UserProfile user = profileService.updateProfile(getAuthenticatedAccountPrincipal(), Optional.ofNullable(patch.getName()),
				Optional.ofNullable(patch.getUsername()));
		return ResponseEntity.ok(userProfileToProfileConverter.convert(user));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> putProfileImage(MultipartFile image) {
		return ResponseEntity.status(501).build();
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteProfileImage() {
		return ResponseEntity.status(501).build();
	}

	private AccountPrincipal getAuthenticatedAccountPrincipal() {
		Authentication authentication = Objects.requireNonNull(
				SecurityContextHolder.getContext().getAuthentication(),
				"Profile endpoint requires authentication");
		return Objects.requireNonNull(
				(AccountPrincipal) authentication.getPrincipal(),
				"Profile endpoint requires an account principal");
	}

	@ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
			IllegalArgumentException.class})
	private ResponseEntity<Error> invalidRequest() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid profile update"));
	}

	@ExceptionHandler(MissingAccountException.class)
	private ResponseEntity<Error> missingAccount() {
		return ResponseEntity.status(404).body(new Error("NOT_FOUND", "No profile for this identity"));
	}

	@ExceptionHandler(DuplicateRecordException.class)
	private ResponseEntity<Error> conflict() {
		return ResponseEntity.status(409).body(new Error("CONFLICT", "Username already taken"));
	}

	@ExceptionHandler(PersistenceException.class)
	private ResponseEntity<Error> profileOperationFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Profile operation failed"));
	}
}
