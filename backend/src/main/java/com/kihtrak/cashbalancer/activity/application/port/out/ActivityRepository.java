package com.kihtrak.cashbalancer.activity.application.port.out;

import com.kihtrak.cashbalancer.activity.domain.Activity;
import com.kihtrak.cashbalancer.activity.domain.ActivityMetadata;
import com.kihtrak.cashbalancer.shared.application.exception.DuplicateRecordException;
import com.kihtrak.cashbalancer.shared.application.exception.ReadFailureException;
import com.kihtrak.cashbalancer.shared.application.exception.WriteFailureException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores a group's append-only activity history. The application service coordinates
 * each entry with the change it describes through the shared atomic executor.
 */
public interface ActivityRepository {

	/**
	 * Identifies the last entry returned on the previous page.
	 *
	 * @param createdAt creation time of that entry
	 * @param activityId unique tie-breaker for entries created at the same instant
	 */
	record Position(Instant createdAt, UUID activityId) {}

	/**
	 * One page of group activity.
	 *
	 * @param entries activities in descending order by creation time, then by activity ID
	 * @param next position of the last returned entry if more entries exist, otherwise empty
	 */
	record Page(List<Activity> entries, Optional<Position> next) {

		/**
		 * Uses one extra entry to determine whether the caller can request another page.
		 *
		 * @param ordered entries in descending order, including the next entry when available
		 * @param limit maximum number of entries to return
		 * @return a page whose cursor points to the last returned entry only when more exist
		 */
		public static Page fromOrderedEntries(List<Activity> ordered, int limit) {
			if (ordered.size() <= limit) {
				return new Page(List.copyOf(ordered), Optional.empty());
			}
			ActivityMetadata last = ordered.get(limit - 1).metadata();
			Position next = new Position(last.createdAt(), last.activityId());
			return new Page(List.copyOf(ordered.subList(0, limit)), Optional.of(next));
		}
	}

	/**
	 * Appends an entry without overwriting an existing activity.
	 *
	 * @param groupId group whose history receives the entry
	 * @param activity event with its ID, actor and recording time
	 * @throws DuplicateRecordException if this group already contains the activity ID
	 * @throws WriteFailureException if the activity cannot be saved
	 */
	void createActivity(UUID groupId, Activity activity) throws DuplicateRecordException, WriteFailureException;

	/**
	 * Lists activity from all actors in a group, newest first.
	 * The application service must verify active membership before requesting each page.
	 *
	 * <p>The starting position is exclusive. For entries with the same creation time
	 * as the cursor, return only those with a lower activity ID.
	 *
	 * @param groupId group whose history to read
	 * @param limit maximum number of entries to return, from 1 to 100
	 * @param after position from the previous page for this group, or empty for the first page
	 * @return a page with at most {@code limit} entries and a position for continuing, if any
	 * @throws ReadFailureException if the repository cannot load the activity history
	 */
	Page listGroupActivity(UUID groupId, int limit, Optional<Position> after) throws ReadFailureException;
}
