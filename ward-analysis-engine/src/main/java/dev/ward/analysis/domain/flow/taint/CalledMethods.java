package dev.ward.analysis.domain.flow.taint;

import dev.ward.analysis.domain.ir.BasicBlock;
import dev.ward.analysis.domain.ir.ControlFlowGraph;
import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.ArrayList;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** Picks the methods that the calls of a file can reach, so the analysis reads only those. */
final class CalledMethods {
  private CalledMethods() {}

  /** Keeps the methods of the file that some call of the file names with the right arity. */
  static Map<String, LocalMethod> local(
      final List<ControlFlowGraph> graphs,
      final Map<String,
      LocalMethod> methods
  ) {
    final Map<String, LocalMethod> kept = new HashMap<>(methods);
    kept.keySet().retainAll(callKeys(graphs));
    return kept;
  }

  /**
   * Keeps the methods of other files that a call in the file names, or that a kept method calls, by
   * name and arity.
   */
  static Map<String, LocalMethod> reachable(
      final List<ControlFlowGraph> graphs,
      final Map<String,
      LocalMethod> external,
      final SummaryMemo memo
  ) {
    final Map<String, LocalMethod> kept = new HashMap<>();
    final Map<String, List<LocalMethod>> byCall =
        external.values().stream()
            .collect(
                Collectors.groupingBy(method -> LocalMethod.key(method.name(), method.arity()))
            );
    final Set<String> seen = new HashSet<>();
    final Deque<String> pending = new ArrayDeque<>(callKeys(graphs));
    while (!pending.isEmpty()) {
      final String call = pending.pop();
      if (!seen.add(call)) {
        continue;
      }
      for (final LocalMethod method : byCall.getOrDefault(call, List.of())) {
        if (kept.putIfAbsent(method.key(), method) == null) {
          pending.addAll(memo.facts(method.graph()).callKeys());
        }
      }
    }
    return kept;
  }

  /**
   * Keeps, of the methods that {@link #reachable} found, those that a call of the file or of a kept
   * method can name, with their graphs dispatched. Every later step finds the method of a call by
   * the call's name and one of the method's qualifiers, so a method whose name and qualifiers no
   * call of the file or of a kept method has changes no step and costs none. The methods that share
   * a name with a call but belong to other types, which a project with many files has by the
   * thousand, are left out. The calls are those of the dispatched graphs, as the later steps read
   * them.
   *
   * @param graphs the dispatched graphs of the file
   * @param reachable the methods of other files that the calls of the file reach by name and arity
   * @param dispatch gives a graph its calls' owners, as for the graphs of the file
   * @return the kept methods by key, each with its dispatched graph
   */
  static Map<String, LocalMethod> named(
      final List<ControlFlowGraph> graphs,
      final Map<String,
      LocalMethod> reachable,
      final UnaryOperator<ControlFlowGraph> dispatch
  ) {
    final Map<String, List<LocalMethod>> byQualifiedName = new HashMap<>();
    final List<LocalMethod> always = new ArrayList<>();
    for (final LocalMethod method : reachable.values()) {
      if (method.name().endsWith("*")) {
        always.add(method);
      }
      for (final String qualifier : method.qualifiers()) {
        byQualifiedName.computeIfAbsent(
            qualified(method.name(), qualifier),
            CalledMethods::emptyList
        )
            .add(method);
      }
    }
    final Map<String, LocalMethod> kept = new HashMap<>();
    final Deque<ControlFlowGraph> pending = new ArrayDeque<>(graphs);
    for (final LocalMethod method : always) {
      keep(method, kept, pending, dispatch);
    } while (!pending.isEmpty()) {
      for (final BasicBlock block : pending.pop().blocks()) {
        for (final FlowSite site : block.sites()) {
          named(site, byQualifiedName, kept, pending, dispatch);
        }
      }
    }
    return kept;
  }

  private static List<LocalMethod> emptyList(final String key) {
    return new ArrayList<>();
  }

  private static void named(
      final FlowSite site,
      final Map<String,
      List<LocalMethod>> byQualifiedName,
      final Map<String,
      LocalMethod> kept,
      final Deque<ControlFlowGraph> pending,
      final UnaryOperator<ControlFlowGraph> dispatch
  ) {
    final Optional<String> function = functionOf(site);
    if (function.isEmpty()) {
      return;
    }
    final List<String> qualifiers = new ArrayList<>(SpecIndex.chainOf(site));
    qualifiers.add(site.qualifier());
    for (final String qualifier : qualifiers) {
      for (final LocalMethod method :
          byQualifiedName.getOrDefault(qualified(function.get(), qualifier), List.of())) {
        keep(method, kept, pending, dispatch);
      }
    }
  }

  private static void keep(
      final LocalMethod method,
      final Map<String,
      LocalMethod> kept,
      final Deque<ControlFlowGraph> pending,
      final UnaryOperator<ControlFlowGraph> dispatch
  ) {
    if (!kept.containsKey(method.key())) {
      final ControlFlowGraph dispatched = dispatch.apply(method.graph());
      kept.put(method.key(), method.withGraph(dispatched));
      pending.add(dispatched);
    }
  }

  /** The name a derived entry gives the site: a call's own, a validated use's validator. */
  private static Optional<String> functionOf(final FlowSite site) {
    if (site.kind() == FlowSiteKind.CALL) {
      return Optional.of(site.name());
    }
    return site.kind() == FlowSiteKind.VALIDATED && isValidatedUse(site.name())
        ? Optional.of(ValidatedUses.function(site))
        : Optional.empty();
  }

  /** A name of the form {@code <what>:<function>@<index>}; another validated site has no entry. */
  private static boolean isValidatedUse(final String name) {
    return name.indexOf(':') >= 0 && name.lastIndexOf('@') > name.indexOf(':');
  }

  private static String qualified(final String name, final String qualifier) {
    return name + '\0' + qualifier;
  }

  static Set<String> callKeys(final List<ControlFlowGraph> graphs) {
    final Set<String> calls = new HashSet<>();
    for (final ControlFlowGraph graph : graphs) {
      for (final BasicBlock block : graph.blocks()) {
        for (final FlowSite site : block.sites()) {
          if (site.kind() == FlowSiteKind.CALL) {
            calls.add(callKey(site));
          }
        }
      }
    }
    return calls;
  }

  private static String callKey(final FlowSite site) {
    return LocalMethod.key(site.name(), site.arguments().size());
  }
}
