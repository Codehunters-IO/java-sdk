package io.codehunters.pii.testing;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class OutboxLeakScanTest {

  private final JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource());

  @ParameterizedTest
  @ValueSource(strings = {"Outbox", "outbox; drop table x", "\"outbox\"", "1outbox", ""})
  void should_reject_identifier_when_table_or_column_name_is_not_a_plain_identifier(String table) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new OutboxLeakScan(jdbc, table))
        .withMessage("identifier must match [a-z_][a-z0-9_]*");
  }
}
