package com.kihtrak.cashbalancer.users.adapter.in.http;

import com.kihtrak.cashbalancer.generated.api.ProfilesApi;
import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.generated.model.Profile;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.users.application.AccountPrincipal;
import com.kihtrak.cashbalancer.users.application.ProfileService;
import com.kihtrak.cashbalancer.users.domain.UserProfile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

@RestController
class ProfileController implements ProfilesApi {

	private final ProfileService service;
	private final Converter<UserProfile, Profile> profileConverter;

	ProfileController(ProfileService service, Converter<UserProfile, Profile> profileConverter) {
		this.service = service;
		this.profileConverter = profileConverter;
	}

	/** {@inheritDoc} */
	@Override
	public ResponseEntity<Profile> getProfile() {
		Authentication authentication = Objects.requireNonNull(
				SecurityContextHolder.getContext().getAuthentication(),
				"Profile endpoint requires authentication");
		AccountPrincipal caller = Objects.requireNonNull(
				(AccountPrincipal) authentication.getPrincipal(),
				"Profile endpoint requires an account principal");
		UserProfile user = service.findProfile(caller).orElseThrow(ProfileNotFoundException::new);
		return ResponseEntity.ok(profileConverter.convert(user));
	}

	private static class ProfileNotFoundException extends RuntimeException {}

	@ExceptionHandler(ProfileNotFoundException.class)
	ResponseEntity<Error> notFound() {
		return ResponseEntity.status(404).body(new Error("NOT_FOUND", "No profile for this identity"));
	}

	@ExceptionHandler(ReadFailureException.class)
	ResponseEntity<Error> lookupFailed() {
		return ResponseEntity.internalServerError().body(new Error("INTERNAL_ERROR", "Profile lookup failed"));
	}
}
