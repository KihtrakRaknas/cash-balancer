package com.kihtrak.cashbalancer.auth.application.port.out;

import java.util.Optional;
import java.util.UUID;

/**
 * Sends SMS challenges and verifies them for sign-in, registration or account linking.
 * The adapter maps public verification IDs to short-lived provider sessions. Never
 * persist or log SMS codes, or expose provider session credentials to the caller.
 *
 * <p>The application supplies the authenticated account ID. An empty ID means
 * the request carried no credentials. Reject invalid credentials before calling
 * this port. Apply device and IP rate limits where that context is available.
 */
public interface PhoneAuthenticationProvider {

	/**
	 * Receipt for a verification request. It reveals nothing about account existence.
	 *
	 * @param verificationId opaque identifier for this attempt, valid for 300 seconds
	 */
	record VerificationChallenge(UUID verificationId) {}

	/** Outcome of a successful verification. */
	enum AuthenticationResult {
		/** The caller signed in to the existing account that owns the number. */
		SIGNED_IN,
		/** The number is unclaimed and the caller can continue registration. */
		REGISTRATION_REQUIRED,
		/** The signed-in account now owns the number, including if it already did. */
		LINKED
	}

	/**
	 * Sends a six-digit code and binds the challenge to the number and initiating
	 * account context. Enforce phone rate limits and wait at least 60 seconds
	 * between sends. A successful resend invalidates the previous challenge.
	 *
	 * @param phoneNumber destination in E.164 format
	 * @param currentAccountId account linking a number, or empty for sign-in or registration
	 * @return the challenge identifier to pass to {@link #verifyCode}
	 */
	VerificationChallenge requestVerification(String phoneNumber, Optional<UUID> currentAccountId);

	/**
	 * Verifies the code in the same account context as the original request.
	 * Rate-limit attempts and require a new challenge after five incorrect codes,
	 * expiry, supersession or successful consumption.
	 *
	 * <p>Consume the challenge once. For a signed-in caller, check ownership and
	 * link or replace the number atomically, preserving the account ID. A number
	 * owned by another account is a conflict and must never trigger a merge.
	 *
	 * @param verificationId identifier returned by {@link #requestVerification}
	 * @param code six decimal digits, including any leading zeros
	 * @param currentAccountId same account ID or empty context used to request the code
	 * @return the sign-in, registration or linking outcome
	 */
	AuthenticationResult verifyCode(UUID verificationId, String code, Optional<UUID> currentAccountId);
}
