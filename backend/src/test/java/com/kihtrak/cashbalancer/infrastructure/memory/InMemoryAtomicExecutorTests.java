package com.kihtrak.cashbalancer.infrastructure.memory;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class InMemoryAtomicExecutorTests {

	private static final String GROUP_ID = "group";
	private static final String ACTIVITY_ID = "activity";

	private static final class TestRepository extends InMemoryRepository {
		private final Map<String, String> entries = createMap();
	}

	private final TestRepository groups = new TestRepository();
	private final TestRepository activities = new TestRepository();

	@Spy
	private List<InMemoryRepository> repositories = new ArrayList<>(List.of(groups, activities));

	@InjectMocks
	private InMemoryAtomicExecutor inMemoryAtomicExecutor;

	@Nested
	class ExecuteAtomically {

		/** Both repositories retain their writes after the callback succeeds. */
		@Test
		void commitsBothWrites() {
			inMemoryAtomicExecutor.executeAtomically(() -> {
				groups.entries.put(GROUP_ID, "Trip");
				activities.entries.put(ACTIVITY_ID, "created");
			});

			assertThat(groups.entries).containsEntry(GROUP_ID, "Trip");
			assertThat(activities.entries).containsEntry(ACTIVITY_ID, "created");
		}

		/** Restores updates and removes inserts when the callback fails. */
		@Test
		void rollsBackBothWrites() {
			groups.entries.put(GROUP_ID, "Trip");
			IllegalArgumentException failure = new IllegalArgumentException("Invalid edit");

			assertThatThrownBy(() -> inMemoryAtomicExecutor.executeAtomically(() -> {
				groups.entries.put(GROUP_ID, "Weekend");
				activities.entries.put(ACTIVITY_ID, "renamed");
				throw failure;
			})).isSameAs(failure);

			assertThat(groups.entries).containsEntry(GROUP_ID, "Trip");
			assertThat(activities.entries).isEmpty();
		}

		/** A nested result is available to the outer callback. */
		@Test
		void returnsNestedResult() {
			String result = inMemoryAtomicExecutor.executeAtomically(() ->
					inMemoryAtomicExecutor.executeAtomically(() -> GROUP_ID));

			assertThat(result).isEqualTo(GROUP_ID);
		}

		/** A nested write cannot commit independently of its caller. */
		@Test
		void rollsBackNestedWrite() throws Exception {
			IllegalArgumentException failure = new IllegalArgumentException("Cancelled");
			assertThatThrownBy(() -> inMemoryAtomicExecutor.executeAtomically(() -> {
				inMemoryAtomicExecutor.executeAtomically(() -> groups.entries.put(GROUP_ID, "Trip"));
				throw failure;
			})).isSameAs(failure);

			assertThat(groups.entries).isEmpty();
		}
	}
}
