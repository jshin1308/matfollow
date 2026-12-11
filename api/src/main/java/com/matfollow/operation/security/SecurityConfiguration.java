package com.matfollow.operation.security;

import com.matfollow.operation.application.InvitationService;
import com.matfollow.operation.application.OperatorAccountService;
import com.matfollow.shared.config.MatfollowProperties;
import com.matfollow.shared.web.ClientIpResolver;
import com.matfollow.shared.web.FixedWindowRateLimiter;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientProperties;
import org.springframework.boot.security.oauth2.client.autoconfigure.OAuth2ClientPropertiesMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.security.authorization.AuthorizationManagerFactories;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistration.ClientSettings;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.webauthn.management.WebAuthnRelyingPartyOperations;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * 운영자 로그인과 API 접근 규칙(API 명세서 7장, F-14, 결정 기록 0004·0019).
 *
 * <ul>
 *   <li>로그인 필요: {@code /api/v1/admin/**}, {@code /api/v1/csrf}. 나머지 {@code /api/v1/**}는 공개
 *       API(8장)이고, 공개 목록은 시험({@code PublicEndpointInventoryTests})이 지킨다. 그 밖의 경로는 거부한다.
 *   <li>로그인: 카카오·Google OIDC, scope는 openid뿐, PKCE(RFC 7636)와 nonce. 등록된 운영자만 통과한다.
 *   <li>세션: Spring Session JDBC({@code auth.spring_session}), 쿠키 {@code __session}. 로그인 때 세션 번호를
 *       바꾸고(세션 고정 방지, Spring Security 기본값), 30분 유휴·12시간 절대 만료.
 *   <li>CSRF: 토큰은 서버 세션에 두고({@code HttpSessionCsrfTokenRepository}) 화면은 {@code GET /api/v1/csrf}로
 *       받아 {@code X-XSRF-TOKEN} 헤더로 보낸다. 로그인 없는 공개 쓰기는 세션이 없으므로 출처 확인(7장)으로 막는다.
 *   <li>2단계: 패스키(WebAuthn). 운영 API는 두 요소를 거친 세션만 받는다(FR-AUTH-02, 결정 기록 0020).
 *   <li>로그인하지 않은 요청에는 세션을 만들지 않는다(요청 저장 끔).
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OAuth2ClientProperties.class)
@EnableMethodSecurity
public class SecurityConfiguration {

  /** 세션 쿠키 이름(결정 기록 0004). */
  static final String SESSION_COOKIE = "__session";

  /** 화면이 CSRF 토큰을 보내는 헤더(API 명세서 7장). */
  static final String CSRF_HEADER = "X-XSRF-TOKEN";

  /** 로그인이 있어야 하는 경로. */
  static final List<String> LOGIN_REQUIRED = List.of("/api/v*/admin/**", "/api/v*/csrf");

  private static final List<PathPattern> LOGIN_REQUIRED_PATTERNS =
      LOGIN_REQUIRED.stream().map(PathPatternParser.defaultInstance::parse).toList();

  /**
   * 컨트롤러 경로 패턴({@code /api/{version}/admin/me})이 로그인 필요 경로인지. 공개 API 목록 시험이 보안 규칙과 같은 기준을 쓰게 한다.
   */
  public static boolean requiresLogin(String handlerPattern) {
    PathContainer path = PathContainer.parsePath(handlerPattern.replace("{version}", "v1"));
    return LOGIN_REQUIRED_PATTERNS.stream().anyMatch(pattern -> pattern.matches(path));
  }

  /**
   * 메서드 보안 주석의 {@code {value}} 자리 채우기(Spring Security "Templating Meta-Annotation Expressions").
   * {@code @RequiresPermission(Permission.PLACE_EDIT)}가 {@code @PreAuthorize}로 펼쳐진다.
   */
  @Bean
  static AnnotationTemplateExpressionDefaults annotationTemplateExpressionDefaults() {
    return new AnnotationTemplateExpressionDefaults();
  }

  @Bean
  SecurityFilterChain apiSecurityFilterChain(
      HttpSecurity http,
      OperatorAccountService accounts,
      ClientIpResolver clientIps,
      LoginProperties login,
      WebAuthnRelyingPartyOperations passkeys,
      InvitationService invitations,
      MatfollowProperties properties,
      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
    var problems = new ProblemResponses(exceptionResolver);
    var loginHandlers = new OperatorLoginHandlers(accounts, clientIps, Clock.systemUTC());
    var csrfTokens = new HttpSessionCsrfTokenRepository();
    csrfTokens.setHeaderName(CSRF_HEADER);
    var passkeyLoginSession =
        new CompositeSessionAuthenticationStrategy(
            List.of(
                new ChangeSessionIdAuthenticationStrategy(),
                new CsrfAuthenticationStrategy(csrfTokens)));
    // 운영 API는 소셜 로그인과 패스키 두 요소를 거친 세션만 받는다(FR-AUTH-02). 모자라면 403 MFA_REQUIRED.
    var bothFactors =
        AuthorizationManagerFactories.<RequestAuthorizationContext>multiFactor()
            .requireFactors(
                FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY,
                FactorGrantedAuthority.WEBAUTHN_AUTHORITY)
            .build();

    RequestMatcher loginRequired = anyOf(LOGIN_REQUIRED);
    // 로그인 요청의 IP별 제한(TC-AUTH-012): 소셜 로그인 시작·콜백, 패스키 옵션·인증, 초대 확인.
    RequestMatcher loginAttempts =
        new OrRequestMatcher(
            match(HttpMethod.GET, "/api/oauth2/authorization/*"),
            match(HttpMethod.GET, "/api/login/oauth2/code/*"),
            match(HttpMethod.POST, PasskeyLoginFilters.OPTIONS_PATH),
            match(HttpMethod.POST, PasskeyLoginFilters.LOGIN_PATH),
            match(HttpMethod.POST, "/api/v*/admin-invitations:claim"));
    var rateLimit = login.rateLimit();
    var loginLimiter =
        new FixedWindowRateLimiter(
            rateLimit.maxRequests(), rateLimit.window(), rateLimit.maxKeys(), Clock.systemUTC());
    RequestMatcher publicApi =
        new AndRequestMatcher(match("/api/v*/**"), new NegatedRequestMatcher(loginRequired));
    RequestMatcher publicWrites =
        new OrRequestMatcher(
            match(HttpMethod.POST, "/api/v*/inquiries"),
            match(HttpMethod.POST, "/api/v*/privacy-verifications"),
            match(HttpMethod.POST, "/api/v*/events"),
            match(HttpMethod.POST, "/api/v*/client-errors"));
    var publicLimiter =
        new FixedWindowRateLimiter(
            properties.web().publicWritesPerMinute(),
            Duration.ofMinutes(1),
            rateLimit.maxKeys(),
            Clock.systemUTC());

    http.authorizeHttpRequests(requests ->
            requests
                .requestMatchers("/actuator/health", "/actuator/health/**")
                .permitAll()
                // API 문서는 로컬·CI에서만 켠다(배포 프로필은 springdoc.api-docs.enabled=false).
                .requestMatchers("/v3/api-docs", "/v3/api-docs/**")
                .permitAll()
                // 패스키 인증(2단계)은 소셜 로그인(1단계)을 마친 세션에서만 시작한다.
                .requestMatchers(
                    match(HttpMethod.POST, PasskeyLoginFilters.OPTIONS_PATH),
                    match(HttpMethod.POST, PasskeyLoginFilters.LOGIN_PATH))
                .hasAuthority(FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY)
                // 1단계만 거친 세션도 부를 수 있는 운영 API: 내 정보(화면이 다음 단계를 고른다)와 패스키 등록.
                // 등록은 패스키가 하나도 없을 때만 1단계로 되고, 그 밖에는 PasskeyService가 2단계를 요구한다(결정 기록 0020).
                .requestMatchers(
                    match(HttpMethod.GET, "/api/v*/admin/me"),
                    match(HttpMethod.POST, "/api/v*/admin/me/passkeys:createOptions"),
                    match(HttpMethod.POST, "/api/v*/admin/me/passkeys"))
                .authenticated()
                .requestMatchers(match("/api/v*/admin/**"))
                .access(bothFactors.authenticated())
                .requestMatchers(loginRequired)
                .authenticated()
                .requestMatchers(publicApi)
                .permitAll()
                .requestMatchers("/error")
                .permitAll()
                .anyRequest()
                .denyAll())
        .oauth2Login(oauth2 ->
            oauth2
                .loginPage(OperatorLoginHandlers.LOGIN_PAGE)
                .authorizationEndpoint(endpoint -> endpoint.baseUri("/api/oauth2/authorization"))
                .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/login/oauth2/code/*"))
                .userInfoEndpoint(userInfo ->
                    userInfo.oidcUserService(
                        new OperatorOidcUserService(accounts, invitations, clientIps)))
                .authorizedClientRepository(new DiscardingAuthorizedClientRepository())
                .successHandler(loginHandlers)
                .failureHandler(loginHandlers))
        .logout(logout ->
            logout
                .logoutUrl("/api/logout")
                .logoutSuccessHandler(
                    new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
        .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens).ignoringRequestMatchers(publicApi))
        .requestCache(cache -> cache.requestCache(new NullRequestCache()))
        .exceptionHandling(exceptions ->
            exceptions.authenticationEntryPoint(problems).accessDeniedHandler(problems))
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        // 로그인 요청 제한은 세션·인증·CSRF보다 먼저 센다(막힌 요청이 세션을 만들지 않게).
        .addFilterBefore(
            new IpRateLimitFilter("로그인", loginAttempts, loginLimiter, clientIps, problems),
            SecurityContextHolderFilter.class)
        // 로그인 없는 쓰기(제보·문의, 본인 확인, 행동 로그)의 IP별 1분 제한(F-11 2단계).
        .addFilterBefore(
            new IpRateLimitFilter("공개 쓰기", publicWrites, publicLimiter, clientIps, problems),
            SecurityContextHolderFilter.class)
        .addFilterBefore(
            new AbsoluteSessionTimeoutFilter(login.absoluteTimeout(), Clock.systemUTC()),
            SecurityContextHolderFilter.class)
        .addFilterBefore(new ActiveOperatorFilter(accounts, clientIps), AuthorizationFilter.class)
        // 로그인 없는 쓰기는 CSRF 토큰 대신 화면 출처를 확인한다(API 명세서 7장).
        .addFilterBefore(
            new PublicWriteOriginFilter(publicApi, properties.web().origins(), problems),
            CsrfFilter.class)
        // 접근 규칙(위)을 먼저 통과해야 하므로 AuthorizationFilter 뒤에 둔다.
        .addFilterAfter(PasskeyLoginFilters.options(passkeys), AuthorizationFilter.class)
        .addFilterAfter(
            PasskeyLoginFilters.login(passkeys, accounts, passkeyLoginSession, problems),
            AuthorizationFilter.class);
    return http.build();
  }

  /**
   * OpenAPI 문서에 인증 방식을 적는다(API 명세서 12.2): 세션 쿠키 {@code session}, CSRF 헤더 {@code csrf}. 로그인이 필요한 동작은
   * 읽기면 {@code session}, 쓰기면 {@code session}+{@code csrf}, 공개 API는 빈 목록이다.
   */
  @Bean
  OpenApiCustomizer securitySchemes() {
    return openApi -> {
      openApi
          .getComponents()
          .addSecuritySchemes(
              "session",
              new SecurityScheme()
                  .type(SecurityScheme.Type.APIKEY)
                  .in(SecurityScheme.In.COOKIE)
                  .name(SESSION_COOKIE)
                  .description("서버 세션(Spring Session JDBC). 운영 API는 소셜 로그인 + 패스키 두 요소가 필요하다"))
          .addSecuritySchemes(
              "csrf",
              new SecurityScheme()
                  .type(SecurityScheme.Type.APIKEY)
                  .in(SecurityScheme.In.HEADER)
                  .name(CSRF_HEADER)
                  .description("GET /api/v1/csrf로 받은 토큰. 로그인한 쓰기 요청에 붙인다"));
      openApi
          .getPaths()
          .forEach((path, item) ->
              item.readOperationsMap()
                  .forEach((method, operation) -> {
                    if (!requiresLogin(path)) {
                      operation.setSecurity(List.of());
                    } else if (method == PathItem.HttpMethod.GET) {
                      operation.setSecurity(List.of(new SecurityRequirement().addList("session")));
                    } else {
                      operation.setSecurity(
                          List.of(new SecurityRequirement().addList("session").addList("csrf")));
                    }
                  }));
    };
  }

  /**
   * 세션 쿠키 {@code __session}: HttpOnly·Secure·SameSite=Lax(FR-AUTH-03). CloudFront 원본 요청 정책은 이 쿠키만
   * 원본에 넘긴다(결정 기록 0004·0005). Boot의 {@code server.servlet.session.cookie.*}는 내장 서버에서만 쓰이고 MockMvc
   * 시험에는 적용되지 않아, 시험과 운영이 같은 값을 쓰도록 여기서 정한다.
   */
  @Bean
  DefaultCookieSerializer sessionCookieSerializer() {
    var serializer = new DefaultCookieSerializer();
    serializer.setCookieName(SESSION_COOKIE);
    serializer.setCookiePath("/");
    serializer.setUseHttpOnlyCookie(true);
    serializer.setUseSecureCookie(true);
    serializer.setSameSite("Lax");
    return serializer;
  }

  /**
   * Spring Boot 설정({@code spring.security.oauth2.client.*})의 등록에 두 가지를 더한다: PKCE를 늘 쓰고(OAuth 2.0
   * Security BCP, RFC 9700 2.1.1), 발급자({@code iss})를 확인한다. 발급자를 모르는 등록이 있으면 시작하지 않는다.
   */
  @Bean
  InMemoryClientRegistrationRepository clientRegistrationRepository(
      OAuth2ClientProperties properties, LoginProperties login) {
    List<ClientRegistration> registrations =
        new OAuth2ClientPropertiesMapper(properties)
            .asClientRegistrations().values().stream()
                .map(registration -> withIssuerAndPkce(registration, login))
                .toList();
    return new InMemoryClientRegistrationRepository(registrations);
  }

  private static ClientRegistration withIssuerAndPkce(
      ClientRegistration registration, LoginProperties login) {
    String id = registration.getRegistrationId();
    if (!OperatorOidcUserService.PROVIDERS.contains(id)) {
      throw new IllegalStateException("운영자 로그인에 쓰지 않는 등록입니다: " + id);
    }
    var builder =
        ClientRegistration.withClientRegistration(registration)
            .clientSettings(ClientSettings.builder().requireProofKey(true).build());
    URI issuer = login.issuerUris().get(id);
    if (issuer != null) {
      builder.issuerUri(issuer.toString());
    }
    ClientRegistration result = builder.build();
    if (result.getProviderDetails().getIssuerUri() == null) {
      throw new IllegalStateException(
          "OIDC 발급자가 없습니다. matfollow.login.issuer-uris." + id + "를 설정하세요");
    }
    return result;
  }

  private static RequestMatcher anyOf(List<String> patterns) {
    return new OrRequestMatcher(patterns.stream().map(SecurityConfiguration::match).toList());
  }

  private static RequestMatcher match(String pattern) {
    return PathPatternRequestMatcher.withDefaults().matcher(pattern);
  }

  private static RequestMatcher match(HttpMethod method, String pattern) {
    return PathPatternRequestMatcher.withDefaults().matcher(method, pattern);
  }
}
