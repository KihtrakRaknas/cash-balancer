package com.kihtrak.cashbalancer.shared.application;

import org.apache.commons.imaging.bytesource.ByteSource;
import org.apache.commons.imaging.formats.jpeg.JpegConstants;
import org.apache.commons.imaging.formats.jpeg.xmp.JpegRewriter;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

@Service
public class ImageService {

	private static final int MAX_BYTES = 500_000;

	/** The original upload exceeds the byte limit. */
	public static final class ImageTooLargeException extends RuntimeException {}

	/** The upload is incomplete or cannot be read as a JPEG. */
	public static final class InvalidImageException extends RuntimeException {}

	/**
	 * Limits the original upload and removes header metadata without decoding pixels.
	 * Cleanup is best effort because Commons Imaging preserves everything from the first
	 * scan onward, including any metadata between progressive scans.
	 *
	 * @param input upload stream, closed by the caller
	 * @return JPEG bytes with header comments and application metadata removed
	 * @throws ImageTooLargeException if the upload exceeds 500,000 bytes
	 * @throws InvalidImageException if the JPEG header is unreadable or the end marker is missing
	 * @throws IOException if the upload stream cannot be read
	 */
	public byte[] sanitizeJpeg(InputStream input) throws IOException {
		byte[] bytes = input.readNBytes(MAX_BYTES + 1);
		if (bytes.length > MAX_BYTES) {
			throw new ImageTooLargeException();
		}
		try {
			byte[] sanitized = new MetadataRemover().removeHeaderMetadata(bytes);
			validateJpeg(sanitized);
			return sanitized;
		} catch (IOException invalidJpeg) {
			throw new InvalidImageException();
		}
	}

	/**
	 * Checks for a complete file ending and asks ImageIO to read the JPEG header.
	 * Reading the width does not allocate a pixel buffer or verify compressed pixels.
	 *
	 * @param jpeg sanitized bytes that a client would receive
	 * @throws InvalidImageException if the file lacks the JPEG end marker
	 * @throws IOException if ImageIO cannot read the header
	 */
	private void validateJpeg(byte[] jpeg) throws IOException {
		int end = jpeg.length - JpegConstants.EOI.size();
		if (end < 0 || !JpegConstants.EOI.equals(Arrays.copyOfRange(jpeg, end, jpeg.length))) {
			throw new InvalidImageException();
		}
		ImageReader reader = ImageIO.getImageReadersByFormatName("JPEG").next();
		try (MemoryCacheImageInputStream stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg))) {
			reader.setInput(stream, true, true);
			reader.getWidth(0);
		} finally {
			reader.dispose();
		}
	}

	/** Exposes the protected Commons Imaging rewrite API for our metadata policy. */
	private static final class MetadataRemover extends JpegRewriter {

		/**
		 * Drops header comments and application data such as EXIF, GPS and thumbnails.
		 *
		 * @param jpeg original upload
		 * @return the remaining pieces serialized by Commons Imaging
		 * @throws IOException if the library cannot parse or rewrite the JPEG
		 */
		private byte[] removeHeaderMetadata(byte[] jpeg) throws IOException {
			JFIFPieces image = analyzeJfif(ByteSource.array(jpeg));
			image.pieces.removeIf(piece -> piece instanceof JFIFPieceSegment segment
					&& (segment.isAppSegment() || segment.marker == JpegConstants.COM_MARKER));
			ByteArrayOutputStream output = new ByteArrayOutputStream(jpeg.length);
			writeSegments(output, image.pieces);
			return output.toByteArray();
		}
	}
}
