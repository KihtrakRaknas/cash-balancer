package com.kihtrak.cashbalancer.shared.adapter.out.memory;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InMemoryImageStorageTests {

	private static final OffsetDateTime UPLOAD_TIME = OffsetDateTime.parse("2026-01-01T12:00:00Z");
	private static final OffsetDateTime EXPECTED_EXPIRY = UPLOAD_TIME.plusMinutes(15);

	@Mock
	private Clock clock;

	@InjectMocks
	private InMemoryImageStorage inMemoryImageStorage;

	private void setTime(OffsetDateTime time) {
		when(clock.instant()).thenReturn(time.toInstant());
		when(clock.getZone()).thenReturn(time.getOffset());
	}

	@Nested
	class UploadJpegImage {

		/** Identical uploads must have independent keys. */
		@Test
		void assignsUniqueKeys() {
			byte[] jpeg = {1, 2};
			String first = inMemoryImageStorage.uploadJpegImage(ImageType.PROFILE, jpeg);
			String second = inMemoryImageStorage.uploadJpegImage(ImageType.PROFILE, jpeg);

			assertThat(first).startsWith("profiles/").endsWith(".jpg").isNotEqualTo(second);
		}

		/** A caller cannot mutate an uploaded image through the original buffer. */
		@Test
		void copiesInputBytes() {
			setTime(UPLOAD_TIME);
			byte[] jpeg = {1, 2};
			String key = inMemoryImageStorage.uploadJpegImage(ImageType.GROUP, jpeg);
			jpeg[0] = 0;

			ImageDownload link = inMemoryImageStorage.generateDownloadUrl(key);
			assertThat(inMemoryImageStorage.downloadImage(link.url()).orElseThrow()).containsExactly(1, 2);
		}
	}

	@Nested
	class GenerateDownloadUrl {

		/** Links match the cloud adapter's protocol and lifetime. */
		@Test
		void returnsTemporaryHttpsLink() {
			setTime(UPLOAD_TIME);
			String key = inMemoryImageStorage.uploadJpegImage(ImageType.TRANSACTION, new byte[]{1});

			ImageDownload link = inMemoryImageStorage.generateDownloadUrl(key);

			assertThat(link.url().getScheme()).isEqualTo("https");
			assertThat(link.expiresAt()).isEqualTo(EXPECTED_EXPIRY);
		}

		/** A missing object cannot be downloaded. */
		@Test
		void rejectsUnknownKey() {
			assertThatThrownBy(() -> inMemoryImageStorage.generateDownloadUrl("missing"))
					.isInstanceOf(ReadFailureException.class);
		}
	}

	/** Access ends at the expiry instant. */
	@Test
	void downloadImageRejectsExpiredLink() {
		setTime(UPLOAD_TIME);
		String key = inMemoryImageStorage.uploadJpegImage(ImageType.PROFILE, new byte[]{1});
		ImageDownload link = inMemoryImageStorage.generateDownloadUrl(key);
		setTime(EXPECTED_EXPIRY);

		assertThat(inMemoryImageStorage.downloadImage(link.url())).isEmpty();
	}

	/** Repeated deletion is safe and revokes outstanding links. */
	@Test
	void deleteImageRevokesAccess() {
		setTime(UPLOAD_TIME);
		String key = inMemoryImageStorage.uploadJpegImage(ImageType.PROFILE, new byte[]{1});
		ImageDownload link = inMemoryImageStorage.generateDownloadUrl(key);

		inMemoryImageStorage.deleteImage(key);
		inMemoryImageStorage.deleteImage(key);

		assertThat(inMemoryImageStorage.downloadImage(link.url())).isEmpty();
		assertThatThrownBy(() -> inMemoryImageStorage.generateDownloadUrl(key))
				.isInstanceOf(ReadFailureException.class);
	}
}
