package com.matfollow.place.application;

import com.matfollow.place.persistence.LicenseSyncMapper;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

/** 인허가 동기화 부품. 원본은 공공데이터포털이고, 시험은 {@link LicenseSource} 빈을 가짜로 바꾼다. */
@Configuration(proxyBeanMethods = false)
class LicenseConfiguration {

  @Bean
  @ConditionalOnMissingBean
  LicenseSource licenseSource(RestClient.Builder builder, LicenseProperties properties) {
    return new DataGoKrLicenseSource(builder, properties);
  }

  @Bean
  LicenseSyncService licenseSyncService(
      LicenseSource source,
      LicenseSyncMapper mapper,
      LicenseProperties properties,
      TransactionTemplate transactions,
      ApplicationEventPublisher events) {
    return new LicenseSyncService(
        source, mapper, properties, transactions, events, Clock.systemUTC());
  }
}
