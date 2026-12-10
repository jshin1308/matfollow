package com.matfollow.operation.persistence;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** 역할 한 행({@code app.roles}). */
public record RoleRow(
    String code, String name, @Nullable String description, boolean system, Instant updatedAt) {}
