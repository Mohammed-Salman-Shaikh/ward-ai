package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.scope.NameReference;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks that a {@code using} declaration binds its names, so later reads resolve to it. */
class NodeUsingScopeTest {
  @Test
  void usingAndAwaitUsingBindTheirNames() {
    final UnitScopes scopes =
        NodeScopeFixtures.typescript(
            "async function f(open) {\n  using a = open();\n  await using b = open();\n"
                + "  a.x(b);\n}\n"
        );

    final List<NameReference> unresolved = scopes.unresolved();

    assertThat(unresolved).extracting(NameReference::name).doesNotContain("a", "b");
  }
}
