package com.kihtrak.cashbalancer.users.adapter.out.firebase;

import com.google.api.core.ApiFutures;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.WriteBatch;
import com.kihtrak.cashbalancer.infrastructure.firebase.FirestoreTestSupport;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.users.application.port.out.DeviceRepository.Registration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

class FirestoreDeviceRepositoryTests extends FirestoreTestSupport {

	private static final UUID USER_ID = UUID.fromString("60ca118b-552b-478c-8102-ccf643e6c84e");
	private static final UUID NEW_OWNER_ID = UUID.fromString("be4094b8-1a49-44cf-9441-df0370d7344c");
	private static final UUID DEVICE_ID = UUID.fromString("2be8a631-fdae-4afd-ae38-e40b890c1f81");
	private static final Registration ORIGINAL = new Registration(DEVICE_ID, "ios", "original-token");
	private static final Registration REPLACEMENT = new Registration(DEVICE_ID, "ios", "replacement-token");

	@Mock
	private CollectionReference devices;

	@Mock
	private DocumentReference device;

	@Mock
	private WriteBatch batch;

	private FirestoreDeviceRepository mockBackedRepository;

	private FirestoreDeviceRepository firestoreDeviceRepository;

	/** Uses the isolated emulator project when available. */
	@BeforeEach
	void selectDatabase() {
		mockBackedRepository = new FirestoreDeviceRepository(mockBackedExecutor);
		firestoreDeviceRepository = new FirestoreDeviceRepository(firestoreAtomicExecutor);
	}

	private DocumentSnapshot readDevice() throws InterruptedException, ExecutionException {
		return firestoreForInjection.collection("devices").document(DEVICE_ID.toString()).get().get();
	}

	@Nested
	class Register {

		/** A failed asynchronous write is surfaced with its underlying cause. */
		@Test
		void reportsFailedWrite() {
			IOException failure = new IOException("Registration failed");
			doReturn(devices).when(mockDatabase).collection("devices");
			doReturn(device).when(devices).document(DEVICE_ID.toString());
			doReturn(batch).when(mockDatabase).batch();
			doReturn(ApiFutures.immediateFailedFuture(failure)).when(batch).commit();

			assertThatThrownBy(() -> mockBackedRepository.register(USER_ID, ORIGINAL))
					.isInstanceOf(WriteFailureException.class).hasRootCause(failure);
		}

		/** Stores the installation under its UUID with the documented fields. */
		@Test
		void storesRegistration() throws Exception {
			firestoreDeviceRepository.register(USER_ID, ORIGINAL);

			DocumentSnapshot device = readDevice();
			assertThat(device.getString("userId")).isEqualTo(USER_ID.toString());
			assertThat(device.getString("platform")).isEqualTo(ORIGINAL.platform());
			assertThat(device.getString("token")).isEqualTo(ORIGINAL.token());
		}

		/** A new registration replaces the owner and token together. */
		@Test
		void replacesOwnerAndToken() throws Exception {
			firestoreDeviceRepository.register(USER_ID, ORIGINAL);
			firestoreDeviceRepository.register(NEW_OWNER_ID, REPLACEMENT);

			DocumentSnapshot device = readDevice();
			assertThat(device.getString("userId")).isEqualTo(NEW_OWNER_ID.toString());
			assertThat(device.getString("token")).isEqualTo(REPLACEMENT.token());
		}
	}

	@Nested
	class Unregister {

		/** A failed ownership check cannot be mistaken for a successful removal. */
		@Test
		void reportsFailedTransaction() {
			IllegalStateException failure = new IllegalStateException("Transaction failed");
			doThrow(failure).when(mockDatabase).runTransaction(any());

			assertThatThrownBy(() -> mockBackedRepository.unregister(USER_ID, DEVICE_ID))
					.isInstanceOf(WriteFailureException.class).hasCause(failure);
		}

		/** The current owner can remove the registration. */
		@Test
		void removesOwnedRegistration() throws Exception {
			firestoreDeviceRepository.register(USER_ID, ORIGINAL);

			firestoreDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(readDevice().exists()).isFalse();
		}

		/** A delayed sign-out cannot remove the new owner's token. */
		@Test
		void preservesNewOwnersRegistration() throws Exception {
			firestoreDeviceRepository.register(USER_ID, ORIGINAL);
			firestoreDeviceRepository.register(NEW_OWNER_ID, REPLACEMENT);

			firestoreDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(readDevice().getString("token")).isEqualTo(REPLACEMENT.token());
		}

		/** Removing an absent registration is a no-op. */
		@Test
		void ignoresMissingRegistration() throws Exception {
			firestoreDeviceRepository.unregister(USER_ID, DEVICE_ID);

			assertThat(readDevice().exists()).isFalse();
		}
	}
}
