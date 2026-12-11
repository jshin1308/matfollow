package com.matfollow.place.persistence;

import org.jspecify.annotations.Nullable;

/** 외부 링크 한 행({@code app.place_links}). */
public record PlaceLinkRow(String kind, String service, @Nullable String externalId, String url) {}
