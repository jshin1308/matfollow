package com.matfollow.content.persistence;

import org.jspecify.annotations.Nullable;

/** 채널(검색 결과·출연자 페이지). {@code programName}은 출연자가 고정 출연하는 프로그램일 때만. */
public record PublicChannelRow(
    long id,
    String name,
    @Nullable String handle,
    @Nullable String ownerPublicId,
    @Nullable String programName) {}
