package com.matfollow.place.application;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 인허가 동기화를 매일 05:10(서울)에, 또는 운영자가 정기 작업 화면에서 다시 실행할 때 돌린다(FR-DATA-02, FR-ADMIN-28). */
@Component
public class LicenseJobs {

  private static final Logger log = LoggerFactory.getLogger(LicenseJobs.class);

  private final LicenseSyncService sync;
  private final LicenseProperties properties;
  private final AsyncTaskExecutor executor;

  public LicenseJobs(
      LicenseSyncService sync,
      LicenseProperties properties,
      @Qualifier(TaskExecutionAutoConfiguration.APPLICATION_TASK_EXECUTOR_BEAN_NAME)
          AsyncTaskExecutor executor) {
    this.sync = sync;
    this.properties = properties;
    this.executor = executor;
  }

  @Scheduled(cron = "${matfollow.license.cron:0 10 5 * * *}", zone = "Asia/Seoul")
  void daily() {
    if (!properties.enabled()) {
      log.info("공공데이터포털 인증키가 없어 인허가 동기화를 건너뜁니다(matfollow.license.service-key).");
      return;
    }
    Long runId = sync.start();
    if (runId == null) {
      log.warn("인허가 동기화가 이미 돌고 있어 이번 차례를 건너뜁니다.");
      return;
    }
    sync.run(runId);
  }

  /** 지금 다시 실행한다. 실행 기록 번호를 돌려주고 작업은 뒤에서 돈다. */
  public long runNow() {
    if (!properties.enabled()) {
      throw new ApiException(
          ProblemCode.BUSINESS_RULE_VIOLATION, "공공데이터포털 인증키가 설정되지 않아 인허가 동기화를 돌릴 수 없습니다.");
    }
    Long runId = sync.start();
    if (runId == null) {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "인허가 동기화가 이미 돌고 있습니다.");
    }
    executor.execute(() -> sync.run(runId));
    return runId;
  }
}
