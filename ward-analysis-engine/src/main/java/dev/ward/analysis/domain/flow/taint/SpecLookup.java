package dev.ward.analysis.domain.flow.taint;

import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.ControlFlowGraph;
import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The entries of a specification found by the name of a site, so asking whether any entry matches a
 * site costs the entries that share its name, not every entry of the specification. The answers
 * equal those of {@link TaintSpans#matched}, {@link TaintSpans#hasSource} and {@link
 * TaintSpans#mayReachSink}. The analysis asks this of every site of every method a file reaches,
 * so a linear scan of the entries made the cost grow with the entries a project adds.
 */
final class SpecLookup {
  private final Entries sources;
  private final Entries sinks;
  private final Entries sanitizers;
  private final Entries propagators;
  private final boolean parameterSink;

  private SpecLookup(final TaintSpec spec) {
    this.sources = new Entries(spec.sources());
    this.sinks = new Entries(spec.sinks());
    this.sanitizers = new Entries(spec.sanitizers());
    this.propagators = new Entries(spec.propagators());
    this.parameterSink =
        spec.sinks().stream().anyMatch(entry -> entry.kind() == FlowSiteKind.PARAMETER);
  }

  static SpecLookup of(final TaintSpec spec) {
    return new SpecLookup(spec);
  }

  /** Reports whether a source, sink or sanitizer entry matches the site. */
  boolean matched(final FlowSite site) {
    return sources.matches(site) || sinks.matches(site) || sanitizers.matches(site);
  }

  /** Reports whether a propagator entry matches the site. */
  boolean propagated(final FlowSite site) {
    return propagators.matches(site);
  }

  /** Reports whether a source entry matches a site of the graph. */
  boolean hasSource(final ControlFlowGraph graph) {
    return anySite(graph, sources);
  }

  /** Reports whether a marked parameter of the body can reach a sink. */
  boolean mayReachSink(final ControlFlowGraph graph) {
    return parameterSink || anySite(graph, sinks);
  }

  private static boolean anySite(final ControlFlowGraph graph, final Entries entries) {
    for (final BasicBlock block : graph.blocks()) {
      for (final FlowSite site : block.sites()) {
        if (entries.matches(site)) {
          return true;
        }
      }
    }
    return false;
  }

  /** The entries of one list: those with an exact name by name, the others by kind. */
  private static final class Entries {
    private static final String ANY_SUFFIX = "*";

    private final Map<String, List<TaintEntry>> byName = new HashMap<>();
    private final Map<FlowSiteKind, List<TaintEntry>> byKind = new HashMap<>();

    Entries(final List<TaintEntry> entries) {
      for (final TaintEntry entry : entries) {
        if (isNamed(entry)) {
          byName.computeIfAbsent(entry.name(), Entries::emptyList).add(entry);
        } else {
          byKind.computeIfAbsent(entry.kind(), Entries::emptyList).add(entry);
        }
      }
    }

    private static <K> List<TaintEntry> emptyList(final K key) {
      return new ArrayList<>();
    }

    /** An entry that a site matches only by an equal name: not a pattern, a parameter or a prefix. */
    private static boolean isNamed(final TaintEntry entry) {
      return entry.kind() != FlowSiteKind.STRING_BUILD
          && entry.kind() != FlowSiteKind.LITERAL
          && entry.kind() != FlowSiteKind.PARAMETER
          && !entry.name().endsWith(ANY_SUFFIX);
    }

    boolean matches(final FlowSite site) {
      return any(byName.get(site.name()), site) || any(byKind.get(site.kind()), site);
    }

    private static boolean any(final List<TaintEntry> candidates, final FlowSite site) {
      if (candidates == null) {
        return false;
      }
      for (final TaintEntry entry : candidates) {
        if (entry.matches(site)) {
          return true;
        }
      }
      return false;
    }
  }
}
