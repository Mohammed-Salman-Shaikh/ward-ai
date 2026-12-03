package dev.ward.analysis.domain.ir;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** The order of analysis findings in every report: file, line, column, rule, then message. */
public final class AnalysisFindingOrder {
  /** Sorts findings so that the same input always gives the same output. */
  public static final Comparator<AnalysisFinding> ORDER =
      Comparator.comparing(AnalysisFinding::file, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(AnalysisFinding::line, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(AnalysisFinding::column, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(AnalysisFinding::ruleId)
          .thenComparing(AnalysisFinding::message);

  private AnalysisFindingOrder() {}

  /**
   * Sorts findings in {@link #ORDER} and keeps one finding for each rule, file, line, column and
   * message, so that a pattern that matches nested nodes at one position reports once, while two
   * different problems at one position stay. Findings without a line or column are all kept.
   */
  public static List<AnalysisFinding> sortedDistinct(final Collection<AnalysisFinding> findings) {
    final List<AnalysisFinding> kept = new ArrayList<>();
    for (final AnalysisFinding finding : findings.stream().sorted(ORDER).toList()) {
      if (kept.isEmpty() || !samePlace(kept.getLast(), finding)) {
        kept.add(finding);
      }
    }
    return kept;
  }

  private static boolean samePlace(final AnalysisFinding kept, final AnalysisFinding next) {
    return next.line() != null
        && next.column() != null
        && kept.ruleId().equals(next.ruleId())
        && Objects.equals(kept.file(), next.file())
        && Objects.equals(kept.line(), next.line())
        && Objects.equals(kept.column(), next.column())
        && kept.message().equals(next.message());
  }
}
