package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import dev.ward.analysis.domain.rule.RuleDefinition;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The scenarios of story #598: false positives of TypeScript rules on real code. */
class TypeScriptFalsePositivesScenariosTest {
  private static RuleDefinition rule(final String id) {
    return CatalogRuleDefinitions.all().stream()
        .filter(candidate -> candidate.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private static List<AnalysisFinding> run(final String id, final String text) {
    return new RuleFixtureRunner().run(
        rule(id),
        "sample.ts",
        text,
        FixtureTypeFacts.of(Optional.empty())
    );
  }

  @Test
  @DisplayName("type parameters are declared names")
  void typeParametersAreDeclaredNames() {
    // Given a generic arrow function <T>(x: T) => x
    final String source = "const identity = <T>(x: T) => x;\nidentity(1);\n";

    // When no-undef runs
    final List<AnalysisFinding> findings = run("ward:typescript/no-undef", source);

    // Then it reports nothing for T
    assertThat(findings).isEmpty();
  }

  @Test
  @DisplayName("overload signatures")
  void overloadSignatures() {
    // Given a function with overload signatures and one implementation
    final String source =
        "function parse(text: string): number;\n"
            + "function parse(text: string, radix: number): number;\n"
            + "function parse(text: string, radix?: number): number {\n"
            + "  return Number.parseInt(text, radix);\n"
            + "}\n";

    // When no-unused-function-parameters runs
    final List<AnalysisFinding> findings =
        run("ward:typescript/no-unused-function-parameters", source);

    // Then it reports no parameter of an overload signature
    assertThat(findings).isEmpty();
  }

  @Test
  @DisplayName("XSS is a security rule")
  void xssIsASecurityRule() {
    // Given the rule ward:typescript/xss
    final RuleDefinition xss = rule("ward:typescript/xss");

    // When the got and Juice Shop corpus tests run (they label every finding of a security rule)
    final String category = xss.category();

    // Then it is a security rule, so every one of its findings is labelled
    assertThat(category).isEqualTo("security");
  }

  @Test
  @DisplayName("a declared global constant")
  void declaredGlobalConstant() {
    final String source = "declare const __DEV__: boolean;\nif (__DEV__) { console.log(1); }\n";
    assertThat(run("ward:typescript/no-undef", source)).isEmpty();
  }

  @Test
  @DisplayName("the subject of a type predicate")
  void typePredicateSubject() {
    final String source =
        "interface Token { kind: string }\n"
            + "interface Identifier extends Token { name: string }\n"
            + "export function isId(t: Token): t is Identifier { return t.kind === 'id'; }\n"
            + "export const isName = (value: unknown): value is string => typeof value === 'string';\n"
            + "export function assertId(t: Token): asserts t is Identifier {}\n"
            + "export class Box { isEmpty(): this is Box { return true; } }\n";
    assertThat(run("ward:typescript/no-undef", source)).isEmpty();
  }

  @Test
  @DisplayName("an imported name inside a module augmentation")
  void moduleAugmentation() {
    final String source =
        "import type { Foo } from './foo';\n"
            + "declare module 'lib' {\n"
            + "  interface Node { extra: Foo; }\n"
            + "}\n";
    assertThat(run("ward:typescript/no-undef", source)).isEmpty();
  }

  @Test
  @DisplayName("a predicate subject that names nothing is still reported")
  void predicateSubjectUndefined() {
    final String source = "export function f(a: string): b is string { return true; }\n";
    assertThat(run("ward:typescript/no-undef", source)).hasSize(1);
  }

  @Test
  @DisplayName("type predicates in signatures of every form")
  void typePredicateForms() {
    final String source =
        "interface Token { kind: string }\n"
            + "type Guard = (token: Token) => token is Token;\n"
            + "interface Api { isNode(node: Token): node is Token; check(x: unknown): asserts x; }\n"
            + "declare function isThing(thing: unknown): thing is Token;\n"
            + "export abstract class A { abstract is(candidate: Token): candidate is Token;\n"
            + "  static ok<T>(item: T | undefined): item is T { return item !== undefined; } }\n"
            + "export default function (arg: Token): arg is Token { return true; }\n"
            + "export const o = { guard(entry: Token): entry is Token { return true; } };\n"
            + "export function* g(a: Token): Generator<Token> {}\n"
            + "export function h(this: Token, a: Token): a is Token { return true; }\n";
    assertThat(run("ward:typescript/no-undef", source)).isEmpty();
  }

  @Test
  @DisplayName("an export assignment reads its value and defines nothing else")
  void exportAssignment() {
    final String declared = "declare const libValue: { run(): void };\nexport = libValue;\n";
    assertThat(run("ward:typescript/no-undef", declared)).isEmpty();
    assertThat(run("ward:typescript/no-undef", "export = lib;\n")).hasSize(1);
    assertThat(run("ward:typescript/no-undef", "export = { a: 1 };\n")).isEmpty();
  }

  @Test
  @DisplayName("an import equals defines its name")
  void importEquals() {
    final String source = "import x = require('m');\nexport = x;\n";
    assertThat(run("ward:typescript/no-undef", source)).isEmpty();
  }
}
