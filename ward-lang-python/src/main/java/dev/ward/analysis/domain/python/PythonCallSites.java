package dev.ward.analysis.domain.python;

import dev.ward.analysis.domain.ir.FlowSite;
import dev.ward.analysis.domain.ir.FlowSiteKind;
import dev.ward.analysis.domain.ir.Span;
import dev.ward.analysis.domain.ir.SyntaxNode;
import java.util.List;
import java.util.Optional;

/** The call sites that {@link PythonFlowSites} makes of a call in a chain. */
final class PythonCallSites {
  private static final String SUBPROCESS = "subprocess";
  private static final String VECTOR = "argument-vector";

  private PythonCallSites() {}

  /** The call site, and for a vector given to {@code subprocess} the site of the vector. */
  static List<FlowSite> withVector(
      final FlowSite call,
      final List<SyntaxNode> values,
      final SyntaxNode trailer
  ) {
    if (!PythonCallArguments.isVector(call.receiverType().orElse(""), values, trailer)) {
      return List.of(call);
    }
    final FlowSite vector =
        new FlowSite(
            FlowSiteKind.CALL,
            VECTOR,
            "",
            Optional.of(SUBPROCESS),
            List.of(),
            List.of(values.get(0).span()),
            call.span()
        );
    return List.of(call, vector);
  }

  /** The call site of a name, spanning the whole chain that calls it. */
  static FlowSite site(
      final String name,
      final String qualifier,
      final Optional<String> receiver,
      final Span chain,
      final List<Span> spans
  ) {
    return new FlowSite(FlowSiteKind.CALL, name, qualifier, receiver, List.of(), spans, chain);
  }
}
