package com.matfollow.content.persistence;

/** 출연자 참조(고정 출연자·콘텐츠 출연자). {@code role}은 콘텐츠 출연자일 때 host·guest, 고정 출연자면 host. */
public record PersonRefRow(
    long ownerId, long personId, String publicId, String name, String role) {}
