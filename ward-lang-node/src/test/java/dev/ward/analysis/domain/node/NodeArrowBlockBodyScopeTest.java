package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.scope.Binding;
import dev.ward.analysis.domain.scope.BindingKind;
import dev.ward.analysis.domain.scope.ReferenceAccess;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks that an arrow function with a block body resolves the reads of its parameters. */
class NodeArrowBlockBodyScopeTest {
  private static List<UnitScopes> bothLanguages(final String source) {
    return List.of(NodeScopeFixtures.typescript(source), NodeScopeFixtures.javascript(source));
  }

  private static List<Binding> parameters(final UnitScopes scopes) {
    return scopes.scopes().stream()
        .flatMap(scope -> scope.bindings().stream())
        .filter(binding -> binding.kind() == BindingKind.PARAMETER)
        .toList();
  }

  private static void assertEveryParameterIsRead(final String source, final int count) {
    for (final UnitScopes scopes : bothLanguages(source)) {
      final List<Binding> parameters = parameters(scopes);
      assertThat(parameters).hasSize(count);
      for (final Binding parameter : parameters) {
        assertThat(scopes.usesOf(parameter))
            .as(parameter.name())
            .anyMatch(use -> use.access() != ReferenceAccess.WRITE);
      }
    }
  }

  @Test
  void aParameterReadInAnIfOfABlockBodyIsRead() {
    assertEveryParameterIsRead("const g = (b) => { if (b) { return 1; } };\n", 1);
  }

  @Test
  void aParameterReadInANestedFunctionOfABlockBodyIsRead() {
    assertEveryParameterIsRead("const g = (b) => { return () => b; };\n", 1);
  }

  @Test
  void aParameterReadInADestructuringDefaultOfABlockBodyIsRead() {
    assertEveryParameterIsRead("const g = (b) => { const { x = b } = {}; return x; };\n", 1);
  }
}
