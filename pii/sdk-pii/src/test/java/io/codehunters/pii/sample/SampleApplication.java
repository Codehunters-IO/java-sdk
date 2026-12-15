package io.codehunters.pii.sample;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A minimal service wired by Spring Boot auto-configuration only: sdk-pii, the JDBC outbox and
 * OpenTelemetry tracing. Test scope; never published.
 */
@SpringBootApplication
public class SampleApplication {

  /** Created by Spring Boot. */
  public SampleApplication() {}

  /**
   * The transaction the outbox adapter runs the guard and the save in.
   *
   * @param transactionManager the data source's transaction manager
   * @return a transaction template
   */
  @Bean
  TransactionOperations sampleTransactions(PlatformTransactionManager transactionManager) {
    return new TransactionTemplate(transactionManager);
  }
}
