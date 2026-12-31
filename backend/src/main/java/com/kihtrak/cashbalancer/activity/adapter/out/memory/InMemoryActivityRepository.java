package com.kihtrak.cashbalancer.activity.adapter.out.memory;

import com.kihtrak.cashbalancer.activity.application.port.out.ActivityRepository;
import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.infrastructure.memory.InMemoryRepository;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("local")
class InMemoryActivityRepository extends InMemoryRepository implements ActivityRepository {

	private record ActivityKey(UUID groupId, UUID activityId) {}

	// Firestore orders document IDs lexicographically. UUID.compareTo uses signed longs.
	private static final Comparator<Position> NEWEST_FIRST = Comparator.comparing(Position::createdAt)
			.thenComparing(position -> position.activityId().toString()).reversed();

	private final Map<ActivityKey, Activity> entries = createMap();

	@Override
	public synchronized void createActivity(UUID groupId, Activity activity) {
		ActivityKey key = new ActivityKey(groupId, activity.metadata().activityId());
		if (entries.putIfAbsent(key, activity) != null) {
			throw new DuplicateRecordException("Activity already exists in this group");
		}
	}

	@Override
	public synchronized Page listGroupActivity(UUID groupId, int limit, Optional<Position> after) {
		List<Activity> ordered = entries.entrySet().stream()
				.filter(entry -> entry.getKey().groupId().equals(groupId))
				.map(Map.Entry::getValue)
				.filter(activity -> after.isEmpty() || NEWEST_FIRST.compare(positionOf(activity), after.get()) > 0)
				.sorted(Comparator.comparing(this::positionOf, NEWEST_FIRST))
				.limit(limit + 1L)
				.toList();
		return Page.fromOrderedEntries(ordered, limit);
	}

	/** Identifies the same boundary for sorting and exclusive cursor comparisons. */
	private Position positionOf(Activity activity) {
		ActivityMetadata metadata = activity.metadata();
		return new Position(metadata.createdAt(), metadata.activityId());
	}
}
