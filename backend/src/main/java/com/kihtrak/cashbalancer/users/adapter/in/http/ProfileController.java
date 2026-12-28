package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.ProfilesApi;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.generated.model.ProfileUpdate;
import com.kihtrak.cashbalancer.shared.application.ImageService;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.PersistenceException;
import com.kihtrak.cashbalancer.shared.application.exception.RecordNotFoundException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.ProfileDetails;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Optional;

@RestController
class ProfileController implements ProfilesApi {

	private final HttpServletRequest httpServletRequest;
	private final ProfileService profileService;
	private final Converter<ProfileDetails, Profile> profileDetailsToProfileConverter;

	ProfileController(ProfileService profileService, Converter<ProfileDetails, Profile> profileDetailsToProfileConverter,
			HttpServletRequest httpServletRequest) {
		this.httpServletRequest = httpServletRequest;
		this.profileService = profileService;
		this.profileDetailsToProfileConverter = profileDetailsToProfileConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> getProfile() {
		ProfileDetails details = profileService.findProfile(getAuthenticatedAccountPrincipal())
				.orElseThrow(() -> new RecordNotFoundException("Account not found"));
		return ResponseEntity.ok(profileDetailsToProfileConverter.convert(details));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> updateProfile(ProfileUpdate patch) {
		ProfileDetails details = profileService.updateProfile(getAuthenticatedAccountPrincipal(),
				Optional.ofNullable(patch.getName()), Optional.ofNullable(patch.getUsername()));
		return ResponseEntity.ok(profileDetailsToProfileConverter.convert(details));
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> putProfileImage(MultipartFile image) {
		try {
			if (httpServletRequest.getParts().size() != 1) {
				throw new IllegalArgumentException("Expected one image");
			}
			try (InputStream input = image.getInputStream()) {
				profileService.updateProfileImage(getAuthenticatedAccountPrincipal(), input);
			}
			return ResponseEntity.noContent().build();
		} catch (IOException | ServletException failure) {
			throw new IllegalArgumentException("Cannot read upload", failure);
		}
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Void> deleteProfileImage() {
		profileService.deleteProfileImage(getAuthenticatedAccountPrincipal());
		return ResponseEntity.noContent().build();
	}

	private AccountPrincipal getAuthenticatedAccountPrincipal() {
		Authentication authentication = Objects.requireNonNull(
				SecurityContextHolder.getContext().getAuthentication(),
				"Profile endpoint requires authentication");
		return Objects.requireNonNull(
				(AccountPrincipal) authentication.getPrincipal(),
				"Profile endpoint requires an account principal");
	}

	@ExceptionHandler(ImageService.InvalidImageException.class)
	private ResponseEntity<Error> invalidImage() {
		return ResponseEntity.status(422).body(new Error("VALIDATION_ERROR", "Invalid JPEG image"));
	}

	@ExceptionHandler({MissingServletRequestPartException.class, MethodArgumentNotValidException.class,
			HttpMessageNotReadableException.class, IllegalArgumentException.class})
	private ResponseEntity<Error> invalidRequest() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid profile update"));
	}

	@ExceptionHandler(RecordNotFoundException.class)
	private ResponseEntity<Error> missingAccount(HttpServletRequest request) {
		if ("PUT".equals(request.getMethod())) {
			return ResponseEntity.status(401).header("WWW-Authenticate", "Bearer")
					.body(new Error("UNAUTHENTICATED", "A registered account is required"));
		}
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
