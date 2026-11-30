package dev.ward.analysis.domain.flow.taint;

import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the analysis of each method gave in the rounds of one file. The entries that a round adds to
 * the specification are named after the methods whose summary changed, so a method whose sites name
 * none of them matches the same entries as before and keeps its result, with no lookup.
 */
final class RoundCores {
  private final Map<String, SummaryMemo.Print> prints;
  private final Map<String, SummaryMemo.Core> cores = new HashMap<>();
  private final Map<String, LocalMethod> methods;
  private Map<String, List<String>> callers;
  private Set<String> reached;

  /** Creates the state of a file whose methods have the fingerprints {@code prints}. */
  RoundCores(final Map<String, SummaryMemo.Print> prints, final Map<String, LocalMethod> methods) {
    this.prints = prints;
    this.methods = methods;
  }

  /** The fingerprint of a method, read once for the rounds of the file. */
  SummaryMemo.Print print(final LocalMethod method) {
    return prints.get(method.key());
  }

  /**
   * Tells which names the last round changed; before the first call every method is analysed. The
   * methods that call one of them are found through an index of callers read once per file, so a
   * round costs what the changed names reach, not the sites of every method.
   */
  void changed(final Set<String> now) {
    if (callers == null) {
      callers = callersOf(methods);
    }
    final Set<String> hit = new HashSet<>();
    for (final String name : now) {
      hit.addAll(callers.getOrDefault(name, List.of()));
    }
    reached = hit;
  }

  /** The result of an earlier round for a method that no changed name reaches. */
  Optional<SummaryMemo.Core> reuse(final LocalMethod method) {
    final SummaryMemo.Core known = reached == null ? null : cores.get(method.key());
    if (known == null || reached.contains(method.key())) {
      return Optional.empty();
    }
    return Optional.of(known);
  }

  /** Keeps the result of a method and passes it on. */
  SummaryMemo.Core keep(final LocalMethod method, final SummaryMemo.Core core) {
    cores.put(method.key(), core);
    return core;
  }

  private static Map<String, List<String>> callersOf(final Map<String, LocalMethod> methods) {
    return methods.values().stream()
        .flatMap(method -> namesOf(method).stream().map(name -> Map.entry(name, method.key())))
        .collect(
            Collectors.groupingBy(
                Map.Entry::getKey,
                Collectors.mapping(Map.Entry::getValue, Collectors.toList())
            )
        );
  }

  /** The called names, and the validators that the uses of validated arguments name. */
  private static Set<String> namesOf(final LocalMethod method) {
    final Set<String> called = new HashSet<>();
    for (final BasicBlock block : method.graph().blocks()) {
      for (final FlowSite site : block.sites()) {
        called.add(site.name());
        if (site.kind() == FlowSiteKind.VALIDATED) {
          called.add(validator(site.name()));
        }
      }
    }
    return called;
  }

  /** The validator that a use named {@code what:function@index} names; the whole name otherwise. */
  private static String validator(final String use) {
    final int start = use.indexOf(':');
    final int end = use.lastIndexOf('@');
    return start < 0 || end <= start ? use : use.substring(start + 1, end);
  }
}
