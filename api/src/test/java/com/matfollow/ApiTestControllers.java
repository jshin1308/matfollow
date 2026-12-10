package com.matfollow;

import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API 공통 규약(경로 버전, 오류 형식, 검증)을 시험하려고 올리는 시험 전용 컨트롤러. */
@TestConfiguration(proxyBeanMethods = false)
public class ApiTestControllers {

  public record ProbeItem(@NotBlank String name) {}

  public record ProbeRequest(
      @NotBlank String name,
      @Email String replyEmail,
      @Size(max = 2) List<@Valid ProbeItem> items) {}

  /** 시험 설정 안의 클래스라 앱의 컴포넌트 검색에서는 빠지고, 이 설정을 가져오는 시험에만 올라간다. */
  @RestController
  static class ConventionProbeController {

    @PostMapping("/test/probes")
    ProbeRequest create(@Valid @RequestBody ProbeRequest request) {
      return request;
    }

    @GetMapping("/test/probes")
    List<Integer> list(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize) {
      return List.of(pageSize);
    }

    @GetMapping("/test/conflict")
    void conflict() {
      throw new ApiException(ProblemCode.STATE_CONFLICT, "이미 처리된 요청입니다.");
    }

    @GetMapping("/test/denied")
    void denied() {
      throw new org.springframework.security.access.AccessDeniedException("권한 없음");
    }

    @GetMapping("/test/failure")
    void failure() {
      throw new IllegalStateException("select * from app.users where password = 'secret'");
    }
  }
}
