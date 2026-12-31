package com.kihtrak.cashbalancer.activity.adapter.out.memory;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository.Page;
import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository.Position;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class InMemoryActivityRepositoryTests {

	private static final UUID GROUP_ID = UUID.randomUUID();
	private static final UUID OTHER_GROUP_ID = UUID.randomUUID();
	private static final UUID ACTOR_ID = UUID.randomUUID();
	private static final Instant TIME = Instant.parse("2026-01-01T00:00:00.123456Z");
	private static final UUID HIGH_ID = new UUID(-1, 0);
	private static final UUID LOW_ID = new UUID(0, 1);
	private static final Activity FIRST = new Activity.ParticipantLeft(new ActivityMetadata(HIGH_ID, ACTOR_ID, TIME), ACTOR_ID, "Alice");
	private static final Activity SECOND = new Activity.ParticipantLeft(new ActivityMetadata(LOW_ID, ACTOR_ID, TIME), ACTOR_ID, "Bob");
	private static final Position CURSOR = new Position(TIME, HIGH_ID);

	@InjectMocks
	private InMemoryActivityRepository inMemoryActivityRepository;

	@Nested
	class CreateActivity {

		/** A duplicate ID cannot replace the original activity. */
		@Test
		void rejectsDuplicate() {
			inMemoryActivityRepository.createActivity(GROUP_ID, FIRST);
			Activity replacement = new Activity.ParticipantLeft(FIRST.metadata(), ACTOR_ID, "Replacement");

			assertThatThrownBy(() -> inMemoryActivityRepository.createActivity(GROUP_ID, replacement))
					.isInstanceOf(DuplicateRecordException.class);
			assertThat(inMemoryActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.empty()).entries()).containsExactly(FIRST);
		}

		/** An aborted atomic operation leaves no activity behind. */
		@Test
		void rollsBackAppend() {
			assertThatThrownBy(() -> inMemoryActivityRepository.executeWithRollback(() -> {
				inMemoryActivityRepository.createActivity(GROUP_ID, FIRST);
				throw new IllegalStateException("Abort");
			})).isInstanceOf(IllegalStateException.class);

			assertThat(inMemoryActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.empty()).entries()).isEmpty();
		}
	}

	@Nested
	class ListGroupActivity {

		/** Equal timestamps use descending document IDs and the last returned ID becomes the cursor. */
		@Test
		void ordersTiedEntries() {
			inMemoryActivityRepository.createActivity(GROUP_ID, SECOND);
			inMemoryActivityRepository.createActivity(GROUP_ID, FIRST);

			Page page = inMemoryActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.empty());

			assertThat(page).isEqualTo(new Page(List.of(FIRST), Optional.of(CURSOR)));
		}

		/** The last full page excludes the cursor and activities in other groups. */
		@Test
		void continuesAfterCursor() {
			inMemoryActivityRepository.createActivity(GROUP_ID, SECOND);
			inMemoryActivityRepository.createActivity(GROUP_ID, FIRST);
			inMemoryActivityRepository.createActivity(OTHER_GROUP_ID, SECOND);

			Page page = inMemoryActivityRepository.listGroupActivity(GROUP_ID, 1, Optional.of(CURSOR));

			assertThat(page).isEqualTo(new Page(List.of(SECOND), Optional.empty()));
		}
	}
}
