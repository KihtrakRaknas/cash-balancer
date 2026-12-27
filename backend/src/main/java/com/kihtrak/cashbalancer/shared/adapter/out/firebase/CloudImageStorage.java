package com.kihtrak.cashbalancer.shared.adapter.out.firebase;

import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Stores private JPEGs in the configured Firebase project’s Cloud Storage bucket. */
@Component
@Profile("!local")
final class CloudImageStorage implements ImageStorage {

	private static final int DOWNLOAD_LIFETIME_MINUTES = 15;
	private final Storage storage;
	private final String bucket;
	private final Clock clock;

	CloudImageStorage(Storage storage, @Value("${firebase.storage.bucket}") String bucket, Clock clock) {
		this.storage = storage;
		this.bucket = bucket;
		this.clock = clock;
	}

	@Override
	public String uploadJpegImage(ImageType imageType, byte[] jpeg) {
		String prefix = switch (imageType) {
			case PROFILE -> "profiles/";
			case GROUP -> "groups/";
			case TRANSACTION -> "transactions/";
		};
		String key = prefix + UUID.randomUUID() + ".jpg";
		try {
			BlobInfo blob = BlobInfo.newBuilder(bucket, key)
					.setContentType("image/jpeg")
					.setCacheControl("private, no-store")
					.build();
			storage.create(blob, jpeg, Storage.BlobTargetOption.doesNotExist());
			return key;
		} catch (RuntimeException failure) {
			throw new WriteFailureException("Image upload failed", failure);
		}
	}

	@Override
	public ImageDownload generateDownloadUrl(String key) {
		try {
			OffsetDateTime expiresAt = OffsetDateTime.now(clock).plusMinutes(DOWNLOAD_LIFETIME_MINUTES).withNano(0);
			BlobInfo blob = BlobInfo.newBuilder(bucket, key).build();
			URI url = URI.create(storage.signUrl(blob, DOWNLOAD_LIFETIME_MINUTES, TimeUnit.MINUTES,
					Storage.SignUrlOption.withV4Signature()).toString());
			return new ImageDownload(url, expiresAt);
		} catch (RuntimeException failure) {
			throw new ReadFailureException("Image signing failed", failure);
		}
	}

	@Override
	public void deleteImage(String key) {
		try {
			storage.delete(bucket, key);
		} catch (RuntimeException failure) {
			throw new WriteFailureException("Image deletion failed", failure);
		}
	}
}
