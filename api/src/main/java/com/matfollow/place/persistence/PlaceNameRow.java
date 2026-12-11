package com.matfollow.place.persistence;

import org.jspecify.annotations.Nullable;

/** 별칭·번역 이름 한 행({@code app.place_names}). */
public record PlaceNameRow(String name, String kind, @Nullable String lang) {}
