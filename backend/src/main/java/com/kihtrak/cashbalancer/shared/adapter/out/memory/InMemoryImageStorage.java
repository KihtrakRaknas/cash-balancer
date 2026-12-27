package com.kihtrak.cashbalancer.shared.adapter.out.memory;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.port.out.ImageStorage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.FileNotFoundException;
import java.net.URI;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Process-local JPEG storage. Download links resolve only inside this adapter. */
@Component
@Profile("local")
final class InMemoryImageStorage implements ImageStorage {

	private static final int DOWNLOAD_LIFETIME_MINUTES = 15;
	private final Map<String, byte[]> images = new HashMap<>();
	private final Map<URI, DownloadLink> links = new HashMap<>();
	private final Clock clock;

	private record DownloadLink(String key, OffsetDateTime expiresAt) {}

	InMemoryImageStorage(Clock clock) {
		this.clock = clock;
	}

	@Override
	public synchronized String uploadJpegImage(ImageType imageType, byte[] jpeg) {
		String prefix = switch (imageType) {
			case PROFILE -> "profiles/";
			case GROUP -> "groups/";
			case TRANSACTION -> "transactions/";
		};
		String key = prefix + UUID.randomUUID() + ".jpg";
		images.put(key, jpeg.clone());
		return key;
	}

	@Override
	public synchronized ImageDownload generateDownloadUrl(String key) {
		if (!images.containsKey(key)) {
			throw new ReadFailureException("Image not found", new FileNotFoundException(key));
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		links.values().removeIf(link -> !link.expiresAt().isAfter(now));
		OffsetDateTime expiresAt = now.plusMinutes(DOWNLOAD_LIFETIME_MINUTES).withNano(0);
		URI url = URI.create("https://images.invalid/" + UUID.randomUUID());
		links.put(url, new DownloadLink(key, expiresAt));
		return new ImageDownload(url, expiresAt);
	}

	/**
	 * Resolves a simulated download without making a network request.
	 *
	 * @param url temporary link issued by this instance
	 * @return a copy of the JPEG, or empty for unknown, revoked or expired links
	 */
	synchronized Optional<byte[]> downloadImage(URI url) {
		return Optional.ofNullable(links.get(url))
				.filter(link -> link.expiresAt().isAfter(OffsetDateTime.now(clock)))
				.map(link -> images.get(link.key()).clone());
	}

	@Override
	public synchronized void deleteImage(String key) {
		images.remove(key);
		links.values().removeIf(link -> link.key().equals(key));
	}
}
