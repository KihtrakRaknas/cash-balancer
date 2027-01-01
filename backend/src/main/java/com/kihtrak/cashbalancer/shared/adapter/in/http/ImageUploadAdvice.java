package com.kihtrak.cashbalancer.shared.adapter.in.http;

import com.kihtrak.cashbalancer.generated.model.Error;
import com.kihtrak.cashbalancer.shared.application.ImageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/** Multipart parsing can fail before Spring selects a controller. */
@RestControllerAdvice
class ImageUploadAdvice {

	@ExceptionHandler(ImageService.InvalidImageException.class)
	private ResponseEntity<Error> invalidImage() {
		return ResponseEntity.status(422).body(new Error("VALIDATION_ERROR", "Invalid JPEG image"));
	}

	@ExceptionHandler({MaxUploadSizeExceededException.class, ImageService.ImageTooLargeException.class})
	private ResponseEntity<Error> imageTooLarge() {
		return ResponseEntity.status(413).body(new Error("IMAGE_TOO_LARGE", "Image exceeds 500000 bytes"));
	}

	@ExceptionHandler({MultipartException.class, MissingServletRequestPartException.class})
	private ResponseEntity<Error> invalidMultipart() {
		return ResponseEntity.badRequest().body(new Error("INVALID_REQUEST", "Invalid multipart upload"));
	}
}
