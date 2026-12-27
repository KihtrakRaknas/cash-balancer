package com.kihtrak.cashbalancer.shared.application.port.out;

import com.kihtrak.cashbalancer.shared.application.ImageDownload;
import com.kihtrak.cashbalancer.shared.application.ImageType;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

/** Stores private JPEG images under unique, immutable object keys. */
public interface ImageStorage {

	/**
	 * Stores a sanitized JPEG.
	 *
	 * @param imageType type of resource that owns the image
	 * @param jpeg encoded image bytes
	 * @return the complete object key, including its prefix
	 * @throws WriteFailureException if the upload fails
	 */
	String uploadJpegImage(ImageType imageType, byte[] jpeg) throws WriteFailureException;

	/**
	 * Issues a temporary download URL.
	 *
	 * @param key stored object key
	 * @return download URL and expiry
	 * @throws ReadFailureException if the download URL cannot be generated
	 */
	ImageDownload generateDownloadUrl(String key) throws ReadFailureException;

	/**
	 * Removes the image if it exists.
	 *
	 * @param key stored object key
	 * @throws WriteFailureException if removal fails
	 */
	void deleteImage(String key) throws WriteFailureException;
}
