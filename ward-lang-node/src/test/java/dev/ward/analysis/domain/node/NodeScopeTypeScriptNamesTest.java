package dev.ward.analysis.domain.node;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.scope.NameReference;
import dev.ward.analysis.domain.scope.ReferenceAccess;
import dev.ward.analysis.domain.scope.UnitScopes;
import org.junit.jupiter.api.Test;

class NodeScopeTypeScriptNamesTest {
  @Test
  void anExportAssignmentReadsItsValueAndNeverTheExportKeyword() {
    final UnitScopes scopes =
        NodeScopeFixtures.typescript("const libValue = 1;\nexport = libValue;\n");

    assertThat(scopes.references().stream().map(NameReference::name))
        .contains("libValue")
        .doesNotContain("export");
    assertThat(scopes.unresolved()).isEmpty();
  }

  @Test
  void anImportEqualsNameIsDefined() {
    final UnitScopes scopes =
        NodeScopeFixtures.typescript("import x = require('m');\nconsole.log(x);\n");

    assertThat(scopes.unresolved().stream().map(NameReference::name)).doesNotContain("x");
  }

  @Test
  void aTypeScriptReadInAnInitializerIsAnUnresolvedReference() {
    final UnitScopes scopes = NodeScopeFixtures.typescript("const total = unknownName + 1;\n");

    assertThat(scopes.references().stream().map(NameReference::name)).contains("unknownName");
    final NameReference read =
        scopes.references().stream()
            .filter(reference -> "unknownName".equals(reference.name()))
            .findFirst()
            .orElseThrow();
    assertThat(read.access()).isEqualTo(ReferenceAccess.READ);
    assertThat(read.resolved()).isEmpty();
  }
}
