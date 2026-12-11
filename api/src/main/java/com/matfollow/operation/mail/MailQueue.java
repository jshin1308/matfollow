package com.matfollow.operation.mail;

import com.matfollow.operation.persistence.MailOutboxMapper;
import com.matfollow.operation.persistence.SiteSettingMapper;
import com.matfollow.operation.persistence.SiteSettingRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 메일 요청을 발송함에 넣는다(설계 문서 F-13). 부른 쪽의 트랜잭션 안에서 쓰므로 업무 변경과 메일 요청이 함께 남거나 함께 사라진다. 보내기는 {@link
 * MailDispatcher}가 한다.
 */
@Component
public class MailQueue {

  static final String ALERT_EMAILS = "operator_alert_emails";

  private final MailOutboxMapper outbox;
  private final SiteSettingMapper settings;
  private final JsonMapper json;

  public MailQueue(MailOutboxMapper outbox, SiteSettingMapper settings, JsonMapper json) {
    this.outbox = outbox;
    this.settings = settings;
    this.json = json;
  }

  /** 템플릿 {@code template}을 {@code to}에게 보낼 요청을 넣는다. {@code payload}는 템플릿 자리표시자 값만 담는다. */
  public void enqueue(String template, String to, Map<String, ?> payload) {
    outbox.enqueue(template, to, json.writeValueAsString(payload));
  }

  /** 운영 알림 받는 주소({@code operator_alert_emails}) 모두에 넣는다. 넣은 수를 돌려준다. */
  public int alertOperators(String template, Map<String, ?> payload) {
    List<String> recipients = operatorRecipients();
    recipients.forEach(to -> enqueue(template, to, payload));
    return recipients.size();
  }

  /** 운영 알림 받는 주소. 형식은 DB CHECK(site_setting_value_is_valid)가 보장한다. */
  public List<String> operatorRecipients() {
    List<String> result = new ArrayList<>();
    for (SiteSettingRow row : settings.findByKeys(List.of(ALERT_EMAILS))) {
      JsonNode list = json.readTree(row.value()).path("recipients");
      list.forEach(email -> {
        if (email.isString() && !email.asString().isBlank()) {
          result.add(email.asString());
        }
      });
    }
    return List.copyOf(result);
  }
}
