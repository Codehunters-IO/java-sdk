package io.codehunters.pii.log;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Replaces every match of its rules with {@value #MASK}. Framework-free, immutable and thread-safe.
 *
 * <p>This is defence in depth: a pattern cannot recognise every document value. The binding
 * controls stay value types whose {@code toString()} masks their content, proven by the {@code
 * sdk-pii-test} scans.
 */
public final class Redactor {

  /** The text that replaces a match. */
  public static final String MASK = "[REDACTED]";

  /** Machine-readable zone lines of passports and ID cards. */
  private static final Pattern MRZ_LINE = Pattern.compile("[A-Z0-9<]{30,}");

  /** IBAN-like account numbers: country code, check digits, 10 to 30 alphanumerics. */
  private static final Pattern IBAN_LIKE = Pattern.compile("\\b[A-Z]{2}\\d{2}[A-Z0-9]{10,30}\\b");

  /** Email addresses; possessive quantifiers keep matching linear. */
  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]++@(?:[A-Za-z0-9-]++\\.)++[A-Za-z]{2,}");

  /** Runs of 8 or more digits, optionally split by single spaces or dashes (cards, accounts). */
  private static final Pattern DIGIT_RUN = Pattern.compile("\\d(?:[ -]?\\d){7,}");

  private static final List<Pattern> DEFAULT_RULES = List.of(MRZ_LINE, IBAN_LIKE, EMAIL, DIGIT_RUN);

  private final List<Pattern> rules;

  /**
   * Creates a redactor that applies exactly the given rules, in order.
   *
   * @param rules the patterns to mask
   */
  public Redactor(List<Pattern> rules) {
    this.rules = List.copyOf(rules);
  }

  /**
   * Returns the default rules: MRZ lines, IBAN-like numbers, email addresses and digit runs of 8 or
   * more.
   *
   * @return a redactor with the default rules
   */
  public static Redactor defaults() {
    return new Redactor(DEFAULT_RULES);
  }

  /**
   * Returns a redactor that also applies the given patterns after the current rules.
   *
   * @param patterns regular expressions to add
   * @return a new redactor; this one is unchanged
   * @throws java.util.regex.PatternSyntaxException when a pattern is invalid
   */
  public Redactor withExtra(List<String> patterns) {
    List<Pattern> combined = new ArrayList<>(rules);
    patterns.stream().map(Pattern::compile).forEach(combined::add);
    return new Redactor(combined);
  }

  /**
   * Masks every match of every rule.
   *
   * @param text the text to redact
   * @return the text with each match replaced by {@value #MASK}
   */
  public String redact(String text) {
    String result = text;
    for (Pattern rule : rules) {
      result = rule.matcher(result).replaceAll(MASK);
    }
    return result;
  }
}
