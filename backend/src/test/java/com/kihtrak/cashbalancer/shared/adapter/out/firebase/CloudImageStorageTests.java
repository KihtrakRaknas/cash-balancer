package com.kihtrak.cashbalancer.shared.adapter.out.firebase;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudImageStorageTests {

	private static final String BUCKET = "demo-cb-images-" + UUID.randomUUID();
	private static final Optional<Storage> EMULATOR = StorageEmulator.connect(BUCKET).map(StorageEmulator::adaptUploads);
	private static final String KEY = "profiles/example.jpg";
	private static final Instant NOW = Instant.parse("2026-12-27T12:00:00Z");
	private static final URI EXPECTED_URL = URI.create("https://example.org/signed");
	private static final Instant EXPECTED_EXPIRY = NOW.plusSeconds(900);

	@Mock
	private Storage storage;

	@Mock
	private Clock clock;

	@InjectMocks
	private CloudImageStorage cloudImageStorage;

	// Signing and failure tests always use the mock-backed adapter.
	private CloudImageStorage objectStorage;

	/** Selects the emulator for object operations when available. */
	@BeforeEach
	void configureBucket() {
		ReflectionTestUtils.setField(cloudImageStorage, "bucket", BUCKET);
		objectStorage = EMULATOR.map(client -> new CloudImageStorage(client, BUCKET, clock))
				.orElse(cloudImageStorage);
	}

	/**
	 * Clears this suite's isolated bucket and releases the emulator client.
	 *
	 * @throws Exception if the client cannot close
	 */
	@AfterAll
	static void clearTestBucketAndCloseClient() throws Exception {
		if (EMULATOR.isEmpty()) {
			return;
		}
		try (Storage client = EMULATOR.get()) {
			for (Blob image : client.list(BUCKET).iterateAll()) {
				client.delete(image.getBlobId());
			}
			assertThat(client.list(BUCKET).iterateAll()).isEmpty();
		}
	}

	@Nested
	class UploadJpegImage {

		/**
		 * Verifies the returned key identifies the private JPEG under the correct prefix.
		 *
		 * @param imageType owner of the image
		 * @param expectedPrefix expected object key prefix
		 */
		@ParameterizedTest
		@CsvSource({"PROFILE, profiles/", "GROUP, groups/", "TRANSACTION, transactions/"})
		void uploadsPrivateJpeg(ImageType imageType, String expectedPrefix) {
			byte[] jpeg = {1, 2, 3};
			String key = objectStorage.uploadJpegImage(imageType, jpeg);
			assertThat(key).startsWith(expectedPrefix).endsWith(".jpg");

			BlobInfo metadata;
			if (EMULATOR.isPresent()) {
				Blob image = EMULATOR.get().get(BUCKET, key);
				assertThat(image).isNotNull();
				assertThat(image.getContent()).containsExactly(jpeg);
				metadata = image;
			} else {
				ArgumentCaptor<BlobInfo> blob = ArgumentCaptor.forClass(BlobInfo.class);
				verify(storage).create(blob.capture(), eq(jpeg), eq(Storage.BlobTargetOption.doesNotExist()));
				metadata = blob.getValue();
			}
			assertThat(metadata.getBucket()).isEqualTo(BUCKET);
			assertThat(metadata.getName()).isEqualTo(key);
			assertThat(metadata.getContentType()).isEqualTo("image/jpeg");
			assertThat(metadata.getCacheControl()).isEqualTo("private, no-store");
		}

		/** Verifies that identical uploads have independent object keys. */
		@Test
		void assignsDistinctKeys() {
			byte[] jpeg = {1};
			String firstKey = objectStorage.uploadJpegImage(ImageType.PROFILE, jpeg);
			String secondKey = objectStorage.uploadJpegImage(ImageType.PROFILE, jpeg);

			assertThat(firstKey).isNotEqualTo(secondKey);
		}

		/** Verifies that an upload failure retains its provider cause. */
		@Test
		void translatesUploadFailure() {
			StorageException failure = new StorageException(503, "Unavailable");
			when(storage.create(any(BlobInfo.class), any(byte[].class), any(Storage.BlobTargetOption.class)))
					.thenThrow(failure);

			assertThatThrownBy(() -> cloudImageStorage.uploadJpegImage(ImageType.PROFILE, new byte[]{1}))
					.isInstanceOf(WriteFailureException.class).hasCause(failure);
		}
	}

	@Nested
	class GenerateDownloadUrl {

		/** Fixes the time used to report the link expiry. */
		@BeforeEach
		void configureClock() {
			when(clock.instant()).thenReturn(NOW);
			when(clock.getZone()).thenReturn(ZoneOffset.UTC);
		}

		/**
		 * Verifies that the requested object receives a fifteen-minute signed URL.
		 *
		 * @throws Exception if the test URL is invalid
		 */
		@Test
		void signsRequestedImage() throws Exception {
			when(storage.signUrl(eq(BlobInfo.newBuilder(BUCKET, KEY).build()), eq(15L),
					eq(TimeUnit.MINUTES), any(Storage.SignUrlOption.class))).thenReturn(EXPECTED_URL.toURL());

			ImageDownload download = cloudImageStorage.generateDownloadUrl(KEY);

			assertThat(download.url()).isEqualTo(EXPECTED_URL);
			assertThat(download.expiresAt().toInstant()).isEqualTo(EXPECTED_EXPIRY);
		}

		/** Verifies that missing signing credentials surface as a read failure. */
		@Test
		void translatesSigningFailure() {
			IllegalStateException failure = new IllegalStateException("No signer");
			when(storage.signUrl(any(BlobInfo.class), eq(15L), eq(TimeUnit.MINUTES),
					any(Storage.SignUrlOption.class))).thenThrow(failure);

			assertThatThrownBy(() -> cloudImageStorage.generateDownloadUrl(KEY))
					.isInstanceOf(ReadFailureException.class).hasCause(failure);
		}
	}

	@Nested
	class DeleteImage {

		/** Verifies that deleting an uploaded image removes the stored object. */
		@Test
		void removesUploadedImage() {
			String key = objectStorage.uploadJpegImage(ImageType.GROUP, new byte[]{1, 2, 3});

			objectStorage.deleteImage(key);

			if (EMULATOR.isPresent()) {
				assertThat(EMULATOR.get().get(BUCKET, key)).isNull();
			} else {
				verify(storage).delete(BUCKET, key);
			}
		}

		/** Verifies deletion succeeds when the object is already absent. */
		@Test
		void acceptsMissingImage() {
			String missingKey = "profiles/" + UUID.randomUUID() + ".jpg";
			objectStorage.deleteImage(missingKey);
			if (EMULATOR.isEmpty()) {
				verify(storage).delete(BUCKET, missingKey);
			}
		}

		/** Verifies that a deletion failure retains its provider cause. */
		@Test
		void translatesDeletionFailure() {
			StorageException failure = new StorageException(503, "Unavailable");
			when(storage.delete(BUCKET, KEY)).thenThrow(failure);

			assertThatThrownBy(() -> cloudImageStorage.deleteImage(KEY))
					.isInstanceOf(WriteFailureException.class).hasCause(failure);
		}
	}
}
