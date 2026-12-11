package com.matfollow.operation.command;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@code matfollow.command.name}이 있으면 그 명령을 한 번 실행한다. 실패하면 예외가 시작을 멈추고 프로세스가 0이 아닌 코드로 끝난다(Spring
 * Boot "Application Exit"). 웹 서버는 실행할 때 넣는 {@code SPRING_MAIN_WEBAPPLICATIONTYPE=none}으로 끈다.
 */
@Component
@ConditionalOnProperty(prefix = "matfollow.command", name = "name")
class OperatorCommandRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(OperatorCommandRunner.class);

  private final CommandProperties properties;
  private final OperatorCommands commands;

  OperatorCommandRunner(CommandProperties properties, OperatorCommands commands) {
    this.properties = properties;
    this.commands = commands;
  }

  @Override
  public void run(ApplicationArguments args) {
    switch (String.valueOf(properties.name())) {
      case CommandProperties.BOOTSTRAP_OWNER -> {
        String publicId =
            commands.bootstrapOwner(
                properties.provider(), properties.subject(), properties.nickname());
        // 공급자의 사용자 번호는 로그에 남기지 않는다.
        log.info("첫 소유자를 만들었습니다: publicId={}", publicId);
      }
      case CommandProperties.RESET_PASSKEYS -> {
        var result = commands.resetPasskeys(properties.publicId(), properties.reason());
        log.info(
            "패스키를 초기화했습니다: publicId={}, removed={}, notified={}",
            result.publicId(),
            result.removedPasskeys(),
            result.notified());
      }
      default -> throw new IllegalArgumentException("모르는 명령입니다: " + properties.name());
    }
  }
}
