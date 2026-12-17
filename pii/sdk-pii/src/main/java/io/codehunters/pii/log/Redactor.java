package io.codehunters.pii.log;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces every match of its rules with {@value #MASK}. Framework-free, immutable and thread-safe.
 *
 * <p>This is defence in depth: a pattern cannot recognise every document value. The binding
 * controls stay value types whose {@code toString()} masks their content, proven by the {@code
 * sdk-pii-test} scans.
 *
 * <p>A rule may declare a named group {@code keep}. When a match comes from that group, the matched
 * text is left as it is instead of being masked. The digit-run rule uses it to leave UUIDs and ISO
 * dates readable while still masking card and account numbers. Rules without a {@code keep} group
 * mask every match.
 */
public final class Redactor {

  /** The text that replaces a match. */
  public static final String MASK = "[REDACTED]";

  /** Machine-readable zone lines of passports and ID cards. */
  private static final Pattern MRZ_LINE = Pattern.compile("[A-Z0-9<]{30,}");

  /** IBAN-like account numbers: country code, check digits, 10 to 30 alphanumerics. */
  private static final Pattern IBAN_LIKE = Pattern.compile("\\b[A-Z]{2}\\d{2}[A-Z0-9]{10,30}\\b");

  /**
   * Email addresses. Every quantifier is bounded: local part up to 256 characters, domain labels up
   * to 63, at most 9 labels and a top-level domain of 2 to 24 letters. Each match attempt therefore
   * reads at most a few hundred characters, so scanning a text is linear in its length; an
   * unbounded local part made each attempt read to the end of the run, which is quadratic. The
   * label group stays backtrackable so a sentence-ending period is given back, and the lookahead
   * stops a match from ending inside a longer label. A longer local part is masked from its
   * 256th-last character onward.
   */
  private static final Pattern EMAIL =
      Pattern.compile(
          "[A-Za-z0-9._%+-]{1,256}+@[A-Za-z0-9-]{1,63}+(?:\\.[A-Za-z0-9-]{1,63}+){0,8}"
              + "\\.[A-Za-z]{2,24}+(?![A-Za-z0-9-])");

  /** Canonical UUIDs (8-4-4-4-12 hex, either case), kept as they are. */
  private static final String UUID =
      "\\b[0-9A-Fa-f]{8}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}-[0-9A-Fa-f]{12}\\b";

  /** ISO-8601 dates not followed by more digits, kept as they are. */
  private static final String ISO_DATE = "\\d{4}-\\d{2}-\\d{2}(?![ -]?\\d)";

  /**
   * Runs of 8 or more digits, optionally split by single spaces or dashes (cards, accounts). UUIDs
   * and ISO dates match the {@code keep} group first and stay readable. The run is possessive so a
   * very long run is matched iteratively instead of overflowing the stack.
   */
  private static final Pattern DIGIT_RUN =
      Pattern.compile("(?<keep>" + UUID + "|" + ISO_DATE + ")|\\d(?:[ -]?\\d){7,}+");

  private static final String KEEP_GROUP = "keep";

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
   * Masks every match of every rule, except matches of a rule's {@code keep} group.
   *
   * @param text the text to redact
   * @return the text with each match replaced by {@value #MASK}
   */
  public String redact(String text) {
    String result = text;
    for (Pattern rule : rules) {
      if (applies(rule, result)) {
        result = rule.matcher(result).replaceAll(match -> replacement(rule, match));
      }
    }
    return result;
  }

  /** Skips the email rule on text without an {@code @}, which it cannot match. */
  private static boolean applies(Pattern rule, String text) {
    return rule != EMAIL || text.indexOf('@') >= 0;
  }

  private static String replacement(Pattern rule, MatchResult match) {
    return keeps(rule, match) ? Matcher.quoteReplacement(match.group()) : MASK;
  }

  private static boolean keeps(Pattern rule, MatchResult match) {
    return rule.namedGroups().containsKey(KEEP_GROUP) && match.group(KEEP_GROUP) != null;
  }
}
