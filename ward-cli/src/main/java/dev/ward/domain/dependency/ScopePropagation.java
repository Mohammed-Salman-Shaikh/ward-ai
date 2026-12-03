package dev.ward.domain.dependency;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Pushes the scope of each package of a module down the edges to the packages it requires. */
final class ScopePropagation {
  private ScopePropagation() {}

  /** Pushes each scope down the edges until no package gets a wider one; cycles end there. */
  static void propagate(final Map<PackageId, PendingPackage> nodes) {
    final Map<PackageId, Set<PackageId>> children = new HashMap<>();
    nodes.forEach(
        (id, node) ->
            node.requiredBy.forEach(
                parent -> children.computeIfAbsent(parent, key -> new TreeSet<>()).add(id)
            )
    );
    final Deque<PackageId> work = new ArrayDeque<>();
    nodes.forEach(
        (id, node) -> {
          if (node.scope != null) {
            work.add(id);
          }
        }
    );
    while (!work.isEmpty()) {
      final PackageId parent = work.poll();
      for (final PackageId child : children.getOrDefault(parent, Set.of())) {
        final PendingPackage node = nodes.get(child);
        final DependencyScope wider =
            node.scope == null
                ? nodes.get(parent).scope
                : DependencyScope.widest(node.scope, nodes.get(parent).scope);
        if (wider != node.scope) {
          node.scope = wider;
          work.add(child);
        }
      }
    }
  }
}
