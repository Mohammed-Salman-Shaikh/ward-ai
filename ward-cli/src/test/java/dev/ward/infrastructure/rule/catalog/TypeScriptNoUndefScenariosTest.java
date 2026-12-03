package dev.ward.infrastructure.rule.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import dev.ward.analysis.domain.ir.AnalysisFinding;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The {@code no-undef} scenarios of the TypeScript false positives: globals, predicates, exports. */
class TypeScriptNoUndefScenariosTest {
  private static final String NO_UNDEF = "ward:typescript/no-undef";

  private static List<AnalysisFinding> undefinedNames(final String text) {
    return TypeScriptFalsePositivesScenariosTest.run(NO_UNDEF, text);
  }

  @Test
  @DisplayName("a declared global constant")
  void declaredGlobalConstant() {
    final String source = "declare const __DEV__: boolean;\nif (__DEV__) { console.log(1); }\n";
    assertThat(undefinedNames(source)).isEmpty();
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
    assertThat(undefinedNames(source)).isEmpty();
  }

  @Test
  @DisplayName("an imported name inside a module augmentation")
  void moduleAugmentation() {
    final String source =
        "import type { Foo } from './foo';\n"
            + "declare module 'lib' {\n"
            + "  interface Node { extra: Foo; }\n"
            + "}\n";
    assertThat(undefinedNames(source)).isEmpty();
  }

  @Test
  @DisplayName("a predicate subject that names nothing is still reported")
  void predicateSubjectUndefined() {
    final String source = "export function f(a: string): b is string { return true; }\n";
    assertThat(undefinedNames(source)).hasSize(1);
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
    assertThat(undefinedNames(source)).isEmpty();
  }

  @Test
  @DisplayName("an export assignment reads its value and defines nothing else")
  void exportAssignment() {
    final String declared = "declare const libValue: { run(): void };\nexport = libValue;\n";
    assertThat(undefinedNames(declared)).isEmpty();
    assertThat(undefinedNames("export = lib;\n")).hasSize(1);
    assertThat(undefinedNames("export = { a: 1 };\n")).isEmpty();
  }

  @Test
  @DisplayName("an import equals defines its name")
  void importEquals() {
    final String source = "import x = require('m');\nexport = x;\n";
    assertThat(undefinedNames(source)).isEmpty();
  }
}
