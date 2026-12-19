package io.codehunters.pii.testing;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.opentest4j.AssertionFailedError;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Searches every text, varchar, char, json, jsonb and bytea column of an outbox table (default
 * {@code outbox_message}, current schema) for planted markers, on PostgreSQL. Identifiers are
 * checked against {@code [a-z_][a-z0-9_]*} and quoted; markers are always bound as parameters.
 * Findings read {@code <table>.<column>:#<markerIndex>}, never a stored value.
 */
public final class OutboxLeakScan {

  private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");
  private static final String DEFAULT_TABLE = "outbox_message";
  private static final String BYTEA = "bytea";
  private static final List<String> SCANNED_TYPES =
      List.of("text", "character varying", "character", "json", "jsonb", BYTEA);
  private static final String COLUMNS_SQL =
      "SELECT column_name, data_type FROM information_schema.columns "
          + "WHERE table_schema = current_schema() AND table_name = :table "
          + "AND data_type IN (:types) ORDER BY ordinal_position";

  private final JdbcClient jdbc;
  private final String table;

  /**
   * Scans {@code outbox_message}.
   *
   * @param jdbc client on the service's database
   */
  public OutboxLeakScan(JdbcClient jdbc) {
    this(jdbc, DEFAULT_TABLE);
  }

  /**
   * Scans {@code table}.
   *
   * @param jdbc client on the service's database
   * @param table a plain lower-case table name
   */
  public OutboxLeakScan(JdbcClient jdbc, String table) {
    this.jdbc = jdbc;
    this.table = requireIdentifier(table);
  }

  /**
   * Returns one {@code <table>.<column>:#<i>} entry per column holding marker {@code i}.
   *
   * @param markers planted values; none may be empty
   * @return the findings, empty when clean
   */
  public List<String> findings(List<String> markers) {
    Leaks.requireMarkers(markers);
    return columns().stream().flatMap(column -> findings(column, markers)).toList();
  }

  /**
   * Fails with {@code outbox channel leaks: [<findings>]} when any column holds a marker, and with
   * {@code outbox channel has no row} when the table is empty: a scan over no row proves nothing.
   *
   * @param markers planted values; none may be empty
   */
  public void assertClean(List<String> markers) {
    var findings = findings(markers);
    if (!findings.isEmpty()) {
      throw new AssertionFailedError("outbox channel leaks: " + findings);
    }
    if (rowCount() == 0) {
      throw new AssertionFailedError("outbox channel has no row");
    }
  }

  private long rowCount() {
    return jdbc.sql("SELECT count(*) FROM " + quoted(table)).query(Long.class).single();
  }

  private Stream<String> findings(Column column, List<String> markers) {
    return IntStream.range(0, markers.size())
        .filter(index -> hits(column, markers.get(index)))
        .mapToObj(index -> table + "." + column.name() + ":#" + index);
  }

  private List<Column> columns() {
    var columns =
        jdbc.sql(COLUMNS_SQL)
            .param("table", table)
            .param("types", SCANNED_TYPES)
            .query((rs, row) -> new Column(rs.getString("column_name"), rs.getString("data_type")))
            .list();
    if (columns.isEmpty()) {
      throw new IllegalStateException(
          table + " has no text, jsonb or bytea column in the current schema");
    }
    return columns;
  }

  private boolean hits(Column column, String value) {
    String sql = "SELECT count(*) FROM " + quoted(table) + " WHERE " + predicate(column);
    return jdbc.sql(sql).param("s", value).query(Long.class).single() > 0;
  }

  private static String predicate(Column column) {
    String name = quoted(column.name());
    return BYTEA.equals(column.dataType())
        ? "position(convert_to(:s, 'UTF8') in " + name + ") > 0"
        : name + "::text LIKE '%' || :s || '%'";
  }

  private static String quoted(String identifier) {
    return "\"" + requireIdentifier(identifier) + "\"";
  }

  private static String requireIdentifier(String identifier) {
    if (!IDENTIFIER.matcher(identifier).matches()) {
      throw new IllegalArgumentException("identifier must match " + IDENTIFIER.pattern());
    }
    return identifier;
  }

  private record Column(String name, String dataType) {}
}
