package com.kihtrak.cashbalancer.shared.application;

import java.net.URI;
import java.time.OffsetDateTime;

/**
 * Temporary access to a single image.
 *
 * @param url HTTPS download URL
 * @param expiresAt time at which the URL expires
 */
public record ImageDownload(URI url, OffsetDateTime expiresAt) {}
