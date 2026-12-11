package com.matfollow.content.persistence;

import org.jspecify.annotations.Nullable;

/** 근거의 메뉴 한 행({@code app.visit_menus}). */
public record VisitMenuRow(long visitId, String name, @Nullable String sizeCode) {}
