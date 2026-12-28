package com.kihtrak.cashbalancer.infrastructure.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class InMemoryRepositoryTests {

	private static final class TestRepository extends InMemoryRepository {}

	@InjectMocks
	private TestRepository testRepository;

	/** A failure restores both a removed entry and a secondary index. */
	@Test
	void executeWithRollbackRestoresEveryMap() {
		Map<Integer, String> names = testRepository.createMap();
		Map<String, Integer> identifiers = testRepository.createMap();
		names.put(1, "Alice");
		identifiers.put("Alice", 1);

		assertThatThrownBy(() -> testRepository.executeWithRollback(() -> {
			names.clear();
			identifiers.clear();
			throw new IllegalStateException("Cancelled");
		})).isInstanceOf(IllegalStateException.class);

		assertThat(names).containsEntry(1, "Alice");
		assertThat(identifiers).containsEntry("Alice", 1);
	}
}
