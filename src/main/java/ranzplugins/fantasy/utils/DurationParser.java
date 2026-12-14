package ranzplugins.fantasy.utils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Flexible time duration parser supporting suffixes {@code s, m, h, d}
 * (seconds, minutes, hours, days).
 *
 * <p>Supported formats:
 * <ul>
 *   <li>Single unit: {@code 10s}, {@code 5m}, {@code 1h}, {@code 1d}</li>
 *   <li>Plain number (defaults to seconds): {@code 30} -> 30 seconds</li>
 *   <li>Combined: {@code 1m30s} -> 90 seconds, {@code 2h15m} -> 8100 seconds,
 *       {@code 1d2h30m} -> 95400 seconds</li>
 * </ul>
 *
 * <p>This class is entirely crash-free: every public method catches malformed
 * input and either returns a sentinel ({@code -1}) or throws a checked
 * {@link DurationParseException} that callers may handle gracefully.
 */
public final class DurationParser {

  private DurationParser() {}

  /** Thrown when input cannot be parsed as a valid duration. */
  public static final class DurationParseException extends Exception {
    public DurationParseException(String message) { super(message); }
  }

  /** Pattern matches runs of {@code <number><optional unit>} where unit is one of s/m/h/d. */
  private static final Pattern SEGMENT = Pattern.compile("(?i)(\\d+)\\s*([smhd]?)");

  /** Maximum accepted duration in seconds (1 year) — prevents overflow abuse. */
  private static final long MAX_SECONDS = 365L * 24 * 60 * 60;

  /**
   * Parses a duration string into total seconds.
   *
   * @param input the duration text (e.g. {@code "1m30s"}, {@code "5m"}, {@code "30"})
   * @return total seconds; never negative
   * @throws DurationParseException if input is null, blank, has no valid segments,
   *         is zero, or exceeds the maximum allowed duration
   */
  public static long parseSeconds(String input) throws DurationParseException {
    if (input == null) throw new DurationParseException("Duration cannot be null.");
    String trimmed = input.trim();
    if (trimmed.isEmpty()) throw new DurationParseException("Duration cannot be empty.");

    Map<Character, Long> parts = new LinkedHashMap<>();
    Matcher matcher = SEGMENT.matcher(trimmed);
    int lastEnd = 0;
    boolean foundAny = false;
    while (matcher.find()) {
      if (matcher.start() != lastEnd) {
        // There was an unmatched character between this match and the previous one
        throw new DurationParseException("Invalid character in duration near position " + lastEnd
            + ": '" + trimmed.substring(lastEnd, matcher.start()) + "'");
      }
      lastEnd = matcher.end();
      long val;
      try {
        val = Long.parseLong(matcher.group(1));
      } catch (NumberFormatException e) {
        throw new DurationParseException("Number too large in duration: " + matcher.group(1));
      }
      // Bounding each segment also rules out overflow in the unit multiplication below.
      if (val > MAX_SECONDS) throw new DurationParseException("Duration too large (max 1 year): '" + input + "'.");
      String unitStr = matcher.group(2);
      char unit = (unitStr == null || unitStr.isEmpty()) ? 's' : Character.toLowerCase(unitStr.charAt(0));
      Long prev = parts.get(unit);
      if (prev != null) {
        // Duplicate unit — accumulate (so "1m 30s" + another "10s" is fine) but warn via sum.
        parts.put(unit, prev + val);
      } else {
        parts.put(unit, val);
      }
      foundAny = true;
    }
    if (!foundAny || lastEnd != trimmed.length()) {
      throw new DurationParseException("Could not parse duration: '" + input + "'."
          + " Use formats like 30, 10s, 5m, 1h, 1d, or 1m30s.");
    }

    long total = 0;
    for (Map.Entry<Character, Long> e : parts.entrySet()) {
      long v = e.getValue();
      switch (e.getKey()) {
        case 's' -> total += v;
        case 'm' -> total += v * 60L;
        case 'h' -> total += v * 3600L;
        case 'd' -> total += v * 86400L;
        default -> throw new DurationParseException("Unknown unit '" + e.getKey() + "' in duration.");
      }
    }
    if (total <= 0) throw new DurationParseException("Duration must be greater than zero: '" + input + "'.");
    if (total > MAX_SECONDS) {
      throw new DurationParseException("Duration too large (max 1 year): '" + input + "'.");
    }
    return total;
  }

  /**
   * Safe parse: returns {@code -1} if input is invalid (no exception thrown).
   * Useful when the caller already plans to print a friendly message.
   */
  public static long parseSecondsSafe(String input) {
    try {
      return parseSeconds(input);
    } catch (DurationParseException e) {
      return -1L;
    }
  }

  /**
   * Formats a remaining-seconds value for the live scoreboard.
   * <ul>
   *   <li>{@code < 1 hour} -> {@code MM:SS} (e.g. {@code 05:30})</li>
   *   <li>{@code < 1 day}  -> {@code HH:MM:SS} (e.g. {@code 02:05:30})</li>
   *   <li>{@code >= 1 day} -> compact {@code d/h/m/s} (e.g. {@code 1d 3h 12m 5s})</li>
   * </ul>
   */
  public static String formatRemaining(long totalSeconds) {
    if (totalSeconds < 0) totalSeconds = 0;
    long days = totalSeconds / 86400L;
    long remAfterDays = totalSeconds - days * 86400L;
    long hours = remAfterDays / 3600L;
    long remAfterHours = remAfterDays - hours * 3600L;
    long minutes = remAfterHours / 60L;
    long seconds = remAfterHours - minutes * 60L;

    if (days > 0) {
      // Compact d/h/m/s form when days are present.
      StringBuilder sb = new StringBuilder();
      sb.append(days).append('d');
      if (hours > 0) sb.append(' ').append(hours).append('h');
      if (minutes > 0) sb.append(' ').append(minutes).append('m');
      if (seconds > 0) sb.append(' ').append(seconds).append('s');
      return sb.toString();
    }
    if (hours > 0) {
      return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds);
    }
    return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds);
  }

  /** Friendly error helper: returns a human-readable description of supported formats. */
  public static String usageHelp() {
    return "Duration format: combine s (seconds), m (minutes), h (hours), d (days). "
        + "Examples: 30 (= 30s), 10s, 5m, 1m30s (= 90s), 2h15m, 1d.";
  }

  /**
   * Formats a remaining-millis value for the Action Bar cooldown display.
   * <ul>
   *   <li>{@code < 1 minute}  -> {@code SS.Ds}     (e.g. {@code 3.2s})</li>
   *   <li>{@code < 1 hour}    -> {@code MM:SS}     (e.g. {@code 02:15})</li>
   *   <li>{@code < 1 day}     -> {@code HH:MM:SS}  (e.g. {@code 01:02:15})</li>
   *   <li>{@code >= 1 day}    -> compact {@code d/h/m/s} (e.g. {@code 1d 2h 3m 4s})</li>
   * </ul>
   */
  public static String formatCooldown(long millis) {
    if (millis < 0) millis = 0;
    long totalSeconds = (millis + 500) / 1000L; // round to nearest second for big formats
    long days = totalSeconds / 86400L;
    long remAfterDays = totalSeconds - days * 86400L;
    long hours = remAfterDays / 3600L;
    long remAfterHours = remAfterDays - hours * 3600L;
    long minutes = remAfterHours / 60L;
    long seconds = remAfterHours - minutes * 60L;

    if (days > 0) {
      StringBuilder sb = new StringBuilder();
      sb.append(days).append('d');
      if (hours > 0) sb.append(' ').append(hours).append('h');
      if (minutes > 0) sb.append(' ').append(minutes).append('m');
      if (seconds > 0) sb.append(' ').append(seconds).append('s');
      return sb.toString();
    }
    if (hours > 0) {
      return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds);
    }
    if (minutes > 0) {
      return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds);
    }
    // Under a minute: show one decimal second.
    double secsDecimal = millis / 1000.0;
    return String.format(java.util.Locale.ROOT, "%.1fs", secsDecimal);
  }
}
