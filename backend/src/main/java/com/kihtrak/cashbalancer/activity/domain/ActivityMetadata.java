package com.kihtrak.cashbalancer.activity.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Fields shared by all group activity entries.
 *
 * @param activityId unique ID used to break ties between equal timestamps
 * @param actorId user who performed the action
 * @param createdAt time the action was recorded, independent of when the expense occurred
 */
public record ActivityMetadata(UUID activityId, UUID actorId, Instant createdAt) {}
