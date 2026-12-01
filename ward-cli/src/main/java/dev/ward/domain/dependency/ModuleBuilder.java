package dev.ward.domain.dependency;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns the nodes, edges and declarations a source read into the entries of one module: direct
 * wins, the widest scope wins, equal packages are one entry. Readers feed it and never compute
 * relation, scope or {@code requiredBy} themselves.
 */
public final class ModuleBuilder {
  private final String source;
  private final boolean propagateScope;
  private final Map<PackageId, PendingPackage> nodes = new HashMap<>();

  /**
   * Creates a builder for entries read from {@code source}.
   *
   * @param source the project-relative lockfile or build file
   * @param propagateScope whether a package takes the widest scope of the packages requiring it;
   *     {@code false} for a source whose scopes are already mediated (Maven, Gradle)
   */
  public ModuleBuilder(final String source, final boolean propagateScope) {
    this.source = source;
    this.propagateScope = propagateScope;
  }

  /** Adds a package; adding it again keeps it {@code released} only if both adds say so. */
  public ModuleBuilder add(final PackageId id, final boolean released) {
    final PendingPackage node = node(id);
    node.released = node.seen ? node.released && released : released;
    node.seen = true;
    return this;
  }

  /** Records that {@code parent} requires {@code child}. Both are added if unknown. */
  public ModuleBuilder edge(final PackageId parent, final PackageId child) {
    node(parent);
    node(child).requiredBy.add(parent);
    return this;
  }

  /** Marks {@code id} as declared by the module, in {@code declaredIn}, with {@code scope}. */
  public ModuleBuilder direct(
      final PackageId id,
      final DependencyScope scope,
      final String declaredIn
  ) {
    final PendingPackage node = node(id);
    node.direct = true;
    node.declaredIn = node.declaredIn.isEmpty() ? declaredIn : min(node.declaredIn, declaredIn);
    return scope(id, scope);
  }

  /** Gives {@code id} a scope of its own; the widest of all it is given wins. */
  public ModuleBuilder scope(final PackageId id, final DependencyScope scope) {
    final PendingPackage node = node(id);
    node.scope = node.scope == null ? scope : DependencyScope.widest(node.scope, scope);
    return this;
  }

  /** Records a version requested for {@code id} before mediation. */
  public ModuleBuilder requested(final PackageId id, final RequestedVersion request) {
    node(id).requested.add(request);
    return this;
  }

  /** Records the line of the source that names {@code id}; the lowest line wins. */
  public ModuleBuilder line(final PackageId id, final int line) {
    final PendingPackage node = node(id);
    node.line = node.line == 0 ? line : Math.min(node.line, line);
    return this;
  }

  /** Records that the build tool resolves {@code id} in the context {@code configuration}. */
  public ModuleBuilder configuration(final PackageId id, final String configuration) {
    node(id).configurations.add(configuration);
    return this;
  }

  /**
   * Builds the module.
   *
   * @throws IllegalStateException if a package has no scope, from itself or from a requirer
   */
  public ModuleDependencies build(final String modulePath) {
    if (propagateScope) {
      ScopePropagation.propagate(nodes);
    }
    final List<Dependency> entries = new ArrayList<>();
    for (final Map.Entry<PackageId, PendingPackage> entry : nodes.entrySet()) {
      final PendingPackage node = entry.getValue();
      if (node.scope == null) {
        throw new IllegalStateException("No scope for " + entry.getKey());
      }
      entries.add(
          new Dependency(
              entry.getKey(),
              node.direct ? DependencyRelation.DIRECT : DependencyRelation.TRANSITIVE,
              node.scope,
              node.released,
              source,
              node.direct ? node.declaredIn : "",
              node.requiredBy,
              node.requested,
              node.configurations,
              node.line
          )
      );
    }
    return new ModuleDependencies(modulePath, entries);
  }

  private PendingPackage node(final PackageId id) {
    return nodes.computeIfAbsent(id, key -> new PendingPackage());
  }

  private static String min(final String first, final String second) {
    return first.compareTo(second) <= 0 ? first : second;
  }
}
