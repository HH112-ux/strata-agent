package io.strata.app;

import static org.mockito.Mockito.mockStatic;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

class StrataApplicationTest {

  @Test
  void delegatesCommandLineArgumentsToSpringBoot() {
    String[] args = {"--spring.main.web-application-type=none"};

    try (var springApplication = mockStatic(SpringApplication.class)) {
      StrataApplication.main(args);

      springApplication.verify(() -> SpringApplication.run(StrataApplication.class, args));
    }
  }
}
