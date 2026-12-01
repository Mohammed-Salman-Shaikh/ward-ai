package dev.ward.analysis.domain.rule.check;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Edge cases of the checks that read the syntax tree instead of the text of a node. */
final class TreeBackedChecksTest {
  private static final String MESSAGE = "message {method}";

  private static int count(final RuleCheck check, final String source) {
    return check.matches(ParsedPython.tree(source)).size();
  }

  private static int list(final String source) {
    return count(new ModifiedIterationCheck(ModifiedIterationCheck.Kind.LIST, MESSAGE), source);
  }

  @Test
  void breakOfAnInnerLoopDoesNotEndTheOuterIteration() {
    final String head = "xs = [1]\nfor x in xs:\n";
    assertThat(list(head + "    for y in xs:\n        xs.remove(y)\n        break\n")).isEqualTo(1);
    assertThat(list(head + "    xs.remove(x)\n    break\n")).isZero();
    assertThat(list(head + "    if x:\n        xs.remove(x)\n    break\n")).isZero();
    assertThat(list(head + "    if x:\n        xs.remove(x); break\n")).isZero();
    assertThat(list(head + "    xs.remove(x)\n    print(x)\n    break\n")).isEqualTo(1);
  }

  @Test
  void aNestedFunctionOrLambdaMutationIsNotTheLoopsOwn() {
    final String head = "xs = [1]\nfor x in xs:\n";
    assertThat(list(head + "    def later():\n        xs.append(1)\n")).isZero();
    assertThat(list(head + "    later = lambda: xs.append(1)\n")).isZero();
  }

  @Test
  void aClassBodyBindingIsNotVisibleFromAMethod() {
    final String source =
        "class A:\n    xs = [1]\n\n    def run(self):\n        for x in xs:\n"
            + "            xs.append(x)\n";
    assertThat(list(source)).isZero();
  }

  @Test
  void specialMethodArityFollowsDefaultsVarargsAndKeywordOnlyParameters() {
    final RuleCheck check = new SpecialMethodSignatureCheck(MESSAGE);
    assertThat(count(check, "class A:\n    def __len__(self, *a):\n        return 0\n")).isZero();
    assertThat(count(check, "class A:\n    def __len__(self, a, *b):\n        return 0\n"))
        .isEqualTo(1);
    assertThat(count(check, "class A:\n    def __len__(self, *, a):\n        return 0\n"))
        .isEqualTo(1);
    assertThat(count(check, "class A:\n    def __get__(self):\n        return 0\n")).isEqualTo(1);
    assertThat(
        check.matches(ParsedPython.tree("class A:\n    def __len__(self, a):\n        pass\n"))
    )
        .singleElement()
        .satisfies(match -> assertThat(match.message()).isEqualTo("message __len__"));
  }

  @Test
  void aMethodNestedInAFunctionOfAClassIsNotJudgedAsAMember() {
    final RuleCheck check = new SpecialMethodSignatureCheck(MESSAGE);
    assertThat(
        count(
            check,
            "class A:\n    def make(self):\n        def __len__(a, b):\n            return 0\n"
                + "        return __len__\n"
        )
    )
        .isZero();
  }

  @Test
  void stripJudgesOneLiteralArgumentOnly() {
    final RuleCheck check = new StripCharactersCheck(MESSAGE);
    assertThat(count(check, "s.strip('aa')\n")).isEqualTo(1);
    assertThat(count(check, "s.strip(\"\"\"aa\"\"\")\n")).isEqualTo(1);
    assertThat(count(check, "s.strip('a' 'a')\n")).isZero();
    assertThat(count(check, "s.strip('a', 'a')\n")).isZero();
    assertThat(count(check, "s.strip(chars='aa')\n")).isZero();
    assertThat(count(check, "s.other('aa')\n")).isZero();
  }

  @Test
  void selfAssignmentNeedsTheFirstParameterOfAMethod() {
    final RuleCheck check = new SelfClsAssignmentCheck(MESSAGE);
    assertThat(count(check, "class A:\n    def f(this):\n        this = 1\n")).isEqualTo(1);
    assertThat(count(check, "class A:\n    def f(self):\n        a = self = 1\n")).isEqualTo(1);
    assertThat(count(check, "class A:\n    def f(self):\n        self.x = 1\n")).isZero();
    assertThat(count(check, "class A:\n    def f(self):\n        self, b = 1, 2\n")).isZero();
    assertThat(count(check, "def f(self):\n    self = 1\n")).isZero();
  }
}
