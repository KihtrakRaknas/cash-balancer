package com.kihtrak.cashbalancer.infrastructure.firebase;

import com.google.api.gax.rpc.DeadlineExceededException;
import com.google.api.gax.rpc.UnavailableException;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Provides an isolated emulator project or a fresh Mockito fixture for each repository test. */
@ExtendWith(MockitoExtension.class)
public abstract class FirestoreTestSupport {

	private static final Optional<String> EMULATOR_HOST = findEmulator();

	/** Firestore mock available in both modes so tests can simulate provider failures. */
	@Mock
	protected Firestore mockDatabase;

	/** Executor for tests that simulate provider failures even when the emulator is running. */
	@InjectMocks
	protected FirestoreAtomicExecutor mockBackedExecutor;

	/** Shared executor for all repositories in the current test. */
	protected FirestoreAtomicExecutor firestoreAtomicExecutor;

	/** Client for direct fixture setup and inspection of the selected database. */
	protected Firestore firestoreForInjection;

	/** Fixture that supplies document and transaction behavior for {@link #mockDatabase}. Empty in emulator mode. */
	protected Optional<MockFirestore> mockStore = Optional.empty();

	private static Optional<String> findEmulator() {
		String host = System.getenv("FIRESTORE_EMULATOR_HOST");
		if (host == null || host.isBlank()) {
			System.out.println("Firestore tests use Mockito");
			return Optional.empty();
		}

		try (Firestore probe = connect(host, "demo-cash-balancer")) {
			probe.document("testSupport/probe").get().get(2, TimeUnit.SECONDS);
			System.out.println("Firestore tests use emulator at " + host);
			return Optional.of(host);
		} catch (TimeoutException | ExecutionException failure) {
			if (failure instanceof ExecutionException
					&& !(failure.getCause() instanceof UnavailableException)
					&& !(failure.getCause() instanceof DeadlineExceededException)) {
				throw new IllegalStateException("Firestore emulator probe failed", failure);
			}
			System.err.println("Firestore emulator unavailable at " + host + ", using Mockito");
			return Optional.empty();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Firestore emulator probe interrupted", interrupted);
		} catch (Exception failure) {
			throw new IllegalStateException("Firestore emulator setup failed", failure);
		}
	}

	private static Firestore connect(String host, String project) {
		return FirestoreOptions.newBuilder().setProjectId(project).setEmulatorHost(host).build().getService();
	}

	/** Selects an empty database before the subclass constructs its repository. */
	@BeforeEach
	protected final void setUpFirestore() {
		if (EMULATOR_HOST.isPresent()) {
			String project = "demo-cb-" + UUID.randomUUID().toString().substring(0, 21);
			firestoreForInjection = connect(EMULATOR_HOST.orElseThrow(), project);
			firestoreAtomicExecutor = new FirestoreAtomicExecutor(firestoreForInjection);
		} else {
			mockStore = Optional.of(new MockFirestore(mockDatabase));
			firestoreForInjection = mockDatabase;
			firestoreAtomicExecutor = mockBackedExecutor;
		}
	}

	/**
	 * Releases the emulator client after each test.
	 *
	 * @throws Exception if closing the client fails
	 */
	@AfterEach
	protected final void closeFirestore() throws Exception {
		if (EMULATOR_HOST.isPresent() && firestoreForInjection != null) {
			firestoreForInjection.close();
		}
	}
}
