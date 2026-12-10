package com.matfollow.operation.web;

import com.matfollow.operation.application.PublicSiteSettings;
import com.matfollow.operation.application.PublicSiteSettingsService;
import com.matfollow.shared.web.ApiVersions;
import com.matfollow.shared.web.PublicCache;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

/** 공개 운영 설정 API(API 명세서 8.1). 로그인 없이 부르고 CDN이 캐시한다. */
@RestController
class SiteSettingsController {

  private final PublicSiteSettingsService service;
  private final PublicCache publicCache;

  SiteSettingsController(PublicSiteSettingsService service, PublicCache publicCache) {
    this.service = service;
    this.publicCache = publicCache;
  }

  @GetMapping(path = "/site-settings", version = ApiVersions.V1)
  ResponseEntity<PublicSiteSettings> siteSettings(WebRequest request) {
    return publicCache.respond(service.read(), request);
  }
}
