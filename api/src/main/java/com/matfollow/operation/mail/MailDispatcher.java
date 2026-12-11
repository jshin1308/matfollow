package com.matfollow.operation.mail;

import com.matfollow.operation.persistence.MailOutboxMapper;
import com.matfollow.operation.persistence.MailOutboxRow;
import com.matfollow.operation.persistence.MessageTemplateRow;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 메일 발송 작업(설계 문서 F-13, 배포 가이드 {@code mail-dispatch}). 보낼 때가 된 행을 잠가 가져와(skip locked) 템플릿을 채워 보낸다.
 * 실패하면 {@code 2^시도}분 뒤(최대 6시간) 다시 하고, 10번 실패하면 {@code failed}로 둔다.
 */
@Component
public class MailDispatcher {

  private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);
  private static final int BATCH = 50;
  static final int MAX_ATTEMPTS = 10;
  private static final Duration MAX_BACKOFF = Duration.ofHours(6);
  private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([A-Za-z]+)}}");
  private static final String LANG = "ko";

  private final MailOutboxMapper outbox;
  private final MailSender sender;
  private final JsonMapper json;

  public MailDispatcher(MailOutboxMapper outbox, MailSender sender, JsonMapper json) {
    this.outbox = outbox;
    this.sender = sender;
    this.json = json;
  }

  /** 대기 메일을 보낸다. 보낸 수를 돌려준다. */
  @Scheduled(initialDelayString = "PT1M", fixedDelayString = "${matfollow.mail.interval:PT5M}")
  @Transactional
  public int dispatch() {
    int sent = 0;
    for (MailOutboxRow row : outbox.claimDue(BATCH)) {
      MessageTemplateRow template = outbox.findTemplate(row.template(), LANG);
      try {
        if (template == null) {
          throw new IllegalStateException("게시된 템플릿이 없습니다: " + row.template());
        }
        Map<String, String> values = json.readValue(row.payload(), new TypeReference<>() {});
        sender.send(row.toEmail(), fill(template.subject(), values), fill(template.body(), values));
        outbox.markSent(row.id(), template.id());
        sent++;
      } catch (RuntimeException ex) {
        int attempts = row.attempts() + 1;
        Duration wait = Duration.ofMinutes(1L << Math.min(attempts, 9));
        if (wait.compareTo(MAX_BACKOFF) > 0) {
          wait = MAX_BACKOFF;
        }
        // 오류 글에 받는 주소가 섞이지 않게 예외 종류와 메시지 앞부분만 남긴다.
        String error = ex.getClass().getSimpleName() + ": " + String.valueOf(ex.getMessage());
        outbox.markRetry(
            row.id(),
            attempts,
            Instant.now().plus(wait),
            attempts >= MAX_ATTEMPTS,
            error.replace(row.toEmail(), "***"));
        log.warn("메일 {}번({})을 보내지 못했습니다({}번째): {}", row.id(), row.template(), attempts, error);
      }
    }
    return sent;
  }

  /** 매일 정리: 보낸 지 5일이 지난(POL-PRIV-04) 발송 기록을 지운다. */
  @Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
  @Transactional
  public void purge() {
    int removed = outbox.purgeSent();
    if (removed > 0) {
      log.info("보낸 메일 기록 {}건을 지웠습니다.", removed);
    }
  }

  /** {@code {{이름}}}을 값으로 바꾼다. 일반 글자 메일이라 HTML로 해석되지 않는다. 없는 값은 비운다. */
  static String fill(String text, Map<String, String> values) {
    Matcher matcher = PLACEHOLDER.matcher(text);
    StringBuilder out = new StringBuilder();
    while (matcher.find()) {
      matcher.appendReplacement(
          out, Matcher.quoteReplacement(String.valueOf(values.getOrDefault(matcher.group(1), ""))));
    }
    matcher.appendTail(out);
    return out.toString();
  }
}
