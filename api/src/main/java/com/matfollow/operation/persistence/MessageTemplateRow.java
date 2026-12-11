package com.matfollow.operation.persistence;

/** 메일 템플릿 한 판({@code app.message_templates}). */
public record MessageTemplateRow(long id, int version, String subject, String body) {}
