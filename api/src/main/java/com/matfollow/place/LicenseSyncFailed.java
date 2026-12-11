package com.matfollow.place;

import java.time.Instant;

/**
 * 인허가 동기화가 실패했다는 알림(설계 문서 F-05 7단계). 운영 모듈이 받아 운영자에게 메일을 보낸다. 트랜잭션이 끝난 뒤 받으므로 발행한 작업의 실패 기록은 이미 남아
 * 있다.
 *
 * @param runId 정기 작업 기록 번호({@code sync_runs.id})
 * @param job 작업 이름(예: {@code license})
 * @param error 개인정보가 없는 오류 요약(1,000자 이하)
 */
public record LicenseSyncFailed(long runId, String job, Instant startedAt, String error) {}
