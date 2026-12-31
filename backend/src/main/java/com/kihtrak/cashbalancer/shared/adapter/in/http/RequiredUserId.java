package com.kihtrak.cashbalancer.shared.adapter.in.http;

import org.springframework.security.core.annotation.AuthenticationPrincipal;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Injects the registered account UUID or rejects the request with 403 REGISTRATION_REQUIRED before invoking the controller. */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@AuthenticationPrincipal(expression = "requireUserId()", errorOnInvalidType = true)
public @interface RequiredUserId {}
