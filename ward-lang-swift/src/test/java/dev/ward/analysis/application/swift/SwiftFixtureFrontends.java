package dev.ward.analysis.application.swift;

import dev.ward.analysis.application.rule.FrontendSupport;
import dev.ward.analysis.application.rule.TypeFactsFixture;
import dev.ward.analysis.application.rule.TypeFactsRun;
import dev.ward.analysis.domain.ir.AnalysisLanguage;
import dev.ward.analysis.domain.port.BuiltinNames;
import dev.ward.analysis.domain.port.TypeFacts;
import dev.ward.analysis.domain.rule.RuleCapability;
import dev.ward.analysis.domain.rule.RuleDefinition;
import dev.ward.analysis.domain.scope.CachedScopes;
import dev.ward.analysis.domain.swift.SwiftControlFlow;
import dev.ward.analysis.domain.swift.SwiftScopeAnalysis;
import dev.ward.analysis.domain.types.UnitTypeFacts;
import dev.ward.analysis.frontend.antlr.AntlrLanguageFrontend;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The Swift frontend the fixture runner of this module gives the rule engine. */
final class SwiftFixtureFrontends {
  private static final String BUILTINS = "/dev/ward/analysis/lang/swift/builtins/swift.txt";

  private SwiftFixtureFrontends() {}

  /** A rule that needs types gets the facts of the fixture's {@code types.json}. */
  static List<FrontendSupport> forRule(final RuleDefinition rule, final Path directory) {
    final List<FrontendSupport> frontends = frontends();
    if (rule.capability() != RuleCapability.TYPES) {
      return frontends;
    }
    final Path types = directory.resolve("types.json");
    final UnitTypeFacts unitFacts =
        Files.isRegularFile(types) ? TypeFactsFixture.read(types) : UnitTypeFacts.none();
    final TypeFacts facts = (unit, spans, kinds) -> unitFacts;
    final Map<AnalysisLanguage, TypeFacts> sources = new EnumMap<>(AnalysisLanguage.class);
    sources.put(AnalysisLanguage.SWIFT, facts);
    return new TypeFactsRun(sources).withTypes(frontends);
  }

  private static List<FrontendSupport> frontends() {
    return List.of(
        new FrontendSupport(
            AnalysisLanguage.SWIFT,
            new AntlrLanguageFrontend(),
            Set.of(
                RuleCapability.SYNTAX,
                RuleCapability.SYMBOLS,
                RuleCapability.SCOPES,
                RuleCapability.CFG,
                RuleCapability.DATAFLOW,
                RuleCapability.TAINT
            ),
            new SwiftControlFlow(),
            new CachedScopes(new SwiftScopeAnalysis(builtins()))
        )
    );
  }

  private static BuiltinNames builtins() {
    try (InputStream stream = SwiftFixtureFrontends.class.getResourceAsStream(BUILTINS)) {
      final Set<String> names =
          Set.copyOf(
              List.of(new String(stream.readAllBytes(), StandardCharsets.UTF_8).split("\\R"))
          );
      return environments -> names;
    } catch (final IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
