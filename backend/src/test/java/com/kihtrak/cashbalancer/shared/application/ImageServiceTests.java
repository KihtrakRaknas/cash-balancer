package com.kihtrak.cashbalancer.shared.application;

import com.kihtrak.cashbalancer.shared.application.ImageService.ImageTooLargeException;
import com.kihtrak.cashbalancer.shared.application.ImageService.InvalidImageException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class ImageServiceTests {

	private static final int MAX_BYTES = 500_000;
	private static final HexFormat HEX = HexFormat.of();

	@InjectMocks
	private ImageService imageService;

	@Nested
	class SanitizeJpeg {

		/**
		 * Verifies metadata is removed even when it contains marker-like bytes.
		 *
		 * @param marker application or comment marker
		 * @throws IOException if the fixture cannot be processed
		 */
		@ParameterizedTest
		@ValueSource(ints = {0xe0, 0xe1, 0xe2, 0xed, 0xfe})
		void removesMetadata(int marker) throws IOException {
			byte[] original = jpeg(8, 8, false);
			byte[] metadata = HEX.parseHex("457869660000475053ffd9ffda");
			byte[] upload = insertSegment(original, 2, marker, metadata);

			byte[] sanitized = imageService.sanitizeJpeg(new ByteArrayInputStream(upload));
			byte[] expected = imageService.sanitizeJpeg(new ByteArrayInputStream(original));

			assertThat(sanitized).isEqualTo(expected);
		}

		/**
		 * Verifies header metadata removal preserves the progressive scans.
		 *
		 * @throws IOException if the fixture cannot be processed
		 */
		@Test
		void preservesProgressiveScans() throws IOException {
			byte[] original = jpeg(16, 16, true);
			byte[] upload = insertSegment(original, 2, 0xfe, new byte[]{1, 2, 3});

			byte[] sanitized = imageService.sanitizeJpeg(new ByteArrayInputStream(upload));
			byte[] expected = imageService.sanitizeJpeg(new ByteArrayInputStream(original));

			assertThat(sanitized).isEqualTo(expected);
			assertThat(ImageIO.read(new ByteArrayInputStream(sanitized)).getWidth()).isEqualTo(16);
		}

		/**
		 * Verifies the compressed data stays byte-for-byte identical after the JFIF header.
		 *
		 * @throws IOException if the fixture cannot be processed
		 */
		@Test
		void preservesCompressedBytes() throws IOException {
			byte[] original = jpeg(16, 16, false);
			int firstTable = findMarker(original, 0xdb, 2);

			byte[] sanitized = imageService.sanitizeJpeg(new ByteArrayInputStream(original));

			assertThat(Arrays.copyOfRange(sanitized, 2, sanitized.length))
					.isEqualTo(Arrays.copyOfRange(original, firstTable, original.length));
			assertThat(imageService.sanitizeJpeg(new ByteArrayInputStream(sanitized))).isEqualTo(sanitized);
		}

		/**
		 * Verifies the limit includes metadata and permits exactly 500,000 bytes.
		 *
		 * @throws IOException if the fixture cannot be processed
		 */
		@Test
		void acceptsExactByteLimit() throws IOException {
			byte[] original = jpeg(8, 8, false);
			byte[] upload = original;
			while (upload.length < MAX_BYTES) {
				int size = Math.min(60_000, MAX_BYTES - upload.length - 4);
				upload = insertSegment(upload, 2, 0xfe, new byte[size]);
			}
			byte[] sanitized = imageService.sanitizeJpeg(new ByteArrayInputStream(upload));
			byte[] expected = imageService.sanitizeJpeg(new ByteArrayInputStream(original));

			assertThat(sanitized).isEqualTo(expected);
		}

		/** Verifies that oversized inputs are rejected after reading just one extra byte. */
		@Test
		void boundsInputReads() {
			ByteArrayInputStream input = new ByteArrayInputStream(new byte[MAX_BYTES + 2]);

			assertThatThrownBy(() -> imageService.sanitizeJpeg(input)).isInstanceOf(ImageTooLargeException.class);
			assertThat(input.available()).isOne();
		}

		/**
		 * Verifies that a compact JPEG above the previous 12 MP limit is accepted.
		 *
		 * @throws IOException if the fixture cannot be processed
		 */
		@Test
		void allowsLargeDimensionsWithinByteLimit() throws IOException {
			byte[] original = jpeg(4001, 3000, false);
			assertThat(imageService.sanitizeJpeg(new ByteArrayInputStream(original))).isNotEmpty();
		}

		/**
		 * Verifies rejection of non-JPEG data, malformed lengths, empty frames and missing scans.
		 *
		 * @param hex malformed input bytes
		 */
		@ParameterizedTest
		@ValueSource(strings = {"", "89504e470d0a1a0a", "ffd8ffd9", "ffd8ffe10001ffd9",
				"ffd8ffe1ffff", "ffd8ffc00002ffd9", "ffd8ffda0002ffd9", "ffd8ff"})
		void rejectsInvalidStructure(String hex) {
			ByteArrayInputStream input = new ByteArrayInputStream(HEX.parseHex(hex));
			assertThatThrownBy(() -> imageService.sanitizeJpeg(input)).isInstanceOf(InvalidImageException.class);
		}

		/**
		 * Verifies that a complete set of segment boundaries cannot hide an invalid frame.
		 *
		 * @throws IOException if the fixture cannot be created
		 */
		@Test
		void rejectsUnreadableHeader() throws IOException {
			byte[] original = jpeg(8, 8, false);
			int frame = findMarker(original, 0xc0, 2);
			// The two bytes after the frame's precision are its height.
			original[frame + 5] = 0;
			original[frame + 6] = 0;

			assertThatThrownBy(() -> imageService.sanitizeJpeg(new ByteArrayInputStream(original)))
					.isInstanceOf(InvalidImageException.class);
		}

		/**
		 * Verifies a missing end marker cannot be mistaken for a complete image.
		 *
		 * @throws IOException if the fixture cannot be created
		 */
		@Test
		void rejectsTruncatedScan() throws IOException {
			byte[] jpeg = jpeg(8, 8, false);
			ByteArrayInputStream input = new ByteArrayInputStream(Arrays.copyOf(jpeg, jpeg.length - 2));
			assertThatThrownBy(() -> imageService.sanitizeJpeg(input))
					.isInstanceOf(InvalidImageException.class);
		}

		/**
		 * Verifies trailing content cannot be smuggled past the end marker.
		 *
		 * @throws IOException if the fixture cannot be created
		 */
		@Test
		void rejectsTrailingBytes() throws IOException {
			byte[] jpeg = jpeg(8, 8, false);
			ByteArrayInputStream input = new ByteArrayInputStream(Arrays.copyOf(jpeg, jpeg.length + 1));
			assertThatThrownBy(() -> imageService.sanitizeJpeg(input))
					.isInstanceOf(InvalidImageException.class);
		}
	}

	/**
	 * Generates a grayscale JPEG for tests that need a valid image.
	 *
	 * @param width image width in pixels
	 * @param height image height in pixels
	 * @param progressive whether to encode the image in multiple scans
	 * @return the encoded JPEG
	 * @throws IOException if encoding fails
	 */
	private byte[] jpeg(int width, int height, boolean progressive) throws IOException {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
		ImageWriter writer = ImageIO.getImageWritersByFormatName("JPEG").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
			writer.setOutput(output);
			ImageWriteParam settings = writer.getDefaultWriteParam();
			if (progressive) {
				settings.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
			}
			writer.write(null, new IIOImage(image, null, null), settings);
		} finally {
			writer.dispose();
		}
		return bytes.toByteArray();
	}

	/**
	 * Locates a segment in a known fixture so a test can edit it.
	 *
	 * @param jpeg fixture bytes
	 * @param marker code following the FF prefix
	 * @param from first byte to search
	 * @return the offset of the marker prefix
	 */
	private int findMarker(byte[] jpeg, int marker, int from) {
		for (int i = from; i < jpeg.length - 1; i++) {
			if (jpeg[i] == (byte) 0xff && jpeg[i + 1] == (byte) marker) {
				return i;
			}
		}
		throw new AssertionError("Missing marker in JPEG fixture");
	}

	/**
	 * Inserts a length-prefixed metadata segment without modifying the original fixture.
	 *
	 * @param jpeg original JPEG
	 * @param index byte offset at which to insert the segment
	 * @param marker metadata segment code
	 * @param payload metadata bytes
	 * @return a copy containing the additional segment
	 */
	private byte[] insertSegment(byte[] jpeg, int index, int marker, byte[] payload) {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		output.write(jpeg, 0, index);
		output.write(0xff);
		output.write(marker);
		output.write((payload.length + 2) >> 8);
		output.write(payload.length + 2);
		output.writeBytes(payload);
		output.write(jpeg, index, jpeg.length - index);
		return output.toByteArray();
	}
}
