package com.kihtrak.cashbalancer.shared.adapter.out.firebase;

import com.google.cloud.NoCredentials;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Optional;

import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/** Detects the Firebase Storage emulator without loading Google credentials. */
final class StorageEmulator {

	private StorageEmulator() {}

	/**
	 * Routes byte-array uploads through the SDK's resumable API because the Firebase
	 * emulator rejects the multipart headers sent by the Java SDK. All other calls
	 * go directly to the emulator client.
	 *
	 * @param client credential-free emulator client
	 * @return a client that preserves the create-only upload precondition
	 */
	static Storage adaptUploads(Storage client) {
		Storage adapter = mock(Storage.class, delegatesTo(client));
		doAnswer(call -> {
			BlobInfo metadata = call.getArgument(0);
			byte[] bytes = call.getArgument(1);
			return client.createFrom(metadata, new ByteArrayInputStream(bytes), Storage.BlobWriteOption.doesNotExist());
		}).when(adapter).create(any(BlobInfo.class), any(byte[].class), eq(Storage.BlobTargetOption.doesNotExist()));
		return adapter;
	}

	/**
	 * Checks the emulator's object listing endpoint before running storage tests.
	 *
	 * @param bucket test bucket to probe
	 * @return a credential-free client, or empty if the emulator is unset or unreachable
	 */
	static Optional<Storage> connect(String bucket) {
		String host = System.getenv("FIREBASE_STORAGE_EMULATOR_HOST");
		if (host == null || host.isBlank()) {
			System.out.println("Storage tests use Mockito");
			return Optional.empty();
		}

		URI endpoint = URI.create("http://" + host);
		if (endpoint.getHost() == null || endpoint.getPort() < 1 || !host.equals(endpoint.getRawAuthority())) {
			throw new IllegalArgumentException("FIREBASE_STORAGE_EMULATOR_HOST must be host:port");
		}
		HttpRequest probe = HttpRequest.newBuilder(endpoint.resolve("/storage/v1/b/" + bucket + "/o?maxResults=1"))
				.timeout(Duration.ofSeconds(2)).build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			HttpResponse<Void> response = client.send(probe, HttpResponse.BodyHandlers.discarding());
			if (response.statusCode() != 200) {
				throw new IllegalStateException("Storage emulator probe returned HTTP " + response.statusCode());
			}
		} catch (ConnectException | HttpTimeoutException unavailable) {
			System.err.println("Storage emulator unavailable at " + host + ", using Mockito");
			return Optional.empty();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Storage emulator probe interrupted", interrupted);
		} catch (IOException failure) {
			throw new IllegalStateException("Storage emulator probe failed", failure);
		}

		System.out.println("Storage tests use emulator at " + host);
		return Optional.of(StorageOptions.newBuilder()
				.setProjectId("demo-cash-balancer")
				.setHost(endpoint.toString())
				.setCredentials(NoCredentials.getInstance())
				.build().getService());
	}
}
