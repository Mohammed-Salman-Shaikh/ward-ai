package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.scope.Binding;
import dev.ward.analysis.domain.scope.BindingKind;
import dev.ward.analysis.domain.scope.UnitScopes;
import java.util.List;
import org.junit.jupiter.api.Test;

class NodeScopeOverloadSignaturesTest {
  /** The overload signatures and the implementation, each with its own parameters. */
  private static final int SIGNATURES = 3;

  private static final String OVERLOADS =
      """
      class Overloads {
        on(a: string): number;
        on(a: number): string;
        on(a: string | number): number | string { return a; }
        constructor(b: string);
        constructor(b: number);
        constructor(b: string | number) {}
      }
      """;

  @Test
  void eachBodylessOverloadSignatureOwnsItsParameters() {
    final UnitScopes scopes = NodeScopeFixtures.typescript(OVERLOADS);

    final List<Binding> parameters =
        scopes.bindings().stream().filter(b -> b.kind() == BindingKind.PARAMETER).toList();
    for (final String name : List.of("a", "b")) {
      assertThat(parameters.stream().filter(b -> name.equals(b.name())))
          .hasSize(SIGNATURES)
          .extracting(Binding::scope)
          .doesNotHaveDuplicates();
    }
  }
}
