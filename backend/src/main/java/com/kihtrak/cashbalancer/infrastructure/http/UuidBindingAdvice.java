package com.kihtrak.cashbalancer.infrastructure.http;

import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

import java.beans.PropertyEditorSupport;
import java.util.UUID;

/**
 * Applies strict UUID conversion across MVC controllers. Spring can retry a failed
 * conversion with its lenient UUID editor, so the binder must replace that editor too.
 */
@ControllerAdvice
final class UuidBindingAdvice {

	private final StringToUUIDConverter stringToUUIDConverter;

	UuidBindingAdvice(StringToUUIDConverter stringToUUIDConverter) {
		this.stringToUUIDConverter = stringToUUIDConverter;
	}

	@InitBinder
	private void bindUuids(WebDataBinder binder) {
		binder.registerCustomEditor(UUID.class, new PropertyEditorSupport() {
			@Override
			public void setAsText(String text) {
				setValue(stringToUUIDConverter.convert(text));
			}
		});
	}
}
