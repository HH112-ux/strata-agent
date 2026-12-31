package io.strata.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Strata platform bootstrap application.
 *
 * @author Caspian
 */
@SpringBootApplication(scanBasePackages = "io.strata")
public class StrataApplication {

  /**
   * Starts the platform application.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    SpringApplication.run(StrataApplication.class, args);
  }
}
