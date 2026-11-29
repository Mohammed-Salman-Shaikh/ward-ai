package dev.ward.analysis.frontend.antlr;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Logger;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ParserATNSimulator;
import org.antlr.v4.runtime.atn.PredictionContextCache;
import org.antlr.v4.runtime.dfa.DFA;

/**
 * Bounds the prediction cache that every parser of one grammar shares: the DFA of each decision,
 * which the generated parser keeps in a static array, and the prediction contexts its states point
 * to. Both only make parsing faster and grow with every unit parsed, so a run over thousands of
 * files would fill the heap; when the DFA holds more states than the budget, the DFA is emptied and
 * the parsers move to a new context cache before their next unit. Clearing never changes a tree.
 *
 * <p>The registry of grammars is static because the DFA it bounds is static in the generated
 * parser, shared by every parser of that grammar on every thread. A parse on another thread keeps
 * the DFA and the context cache it already holds until its next decision or unit, so it never sees
 * a half-cleared cache.
 */
public final class SharedPrediction {
  /**
   * The DFA states one grammar keeps before its cache is emptied: about 0.5 GB, since a state with
   * its configurations and contexts weighs about 10.8 KB on the Swift corpus. Over that corpus with
   * a 2 GB heap, 50,000 took 114 s against 108 s for 100,000 and 134 s for 10,000.
   */
  static final int MAX_DFA_STATES = 50_000;

  private static final Logger LOG = Logger.getLogger(SharedPrediction.class.getName());
  private static final Map<ATN, SharedPrediction> GRAMMARS = new ConcurrentHashMap<>();

  private final int maxStates;
  private final Lock clearing = new ReentrantLock();
  private final AtomicInteger clears = new AtomicInteger();
  private final AtomicReference<PredictionContextCache> contexts =
      new AtomicReference<>(new PredictionContextCache());

  /**
   * Bounds the DFA of one grammar.
   *
   * @param maxStates the number of DFA states above which the cache is emptied
   */
  SharedPrediction(final int maxStates) {
    this.maxStates = maxStates;
  }

  /**
   * Makes the parser use the bounded cache of its grammar, and empties that cache first when it is
   * over the budget. Call it before each parse.
   *
   * @param parser the generated parser
   */
  public static void prepare(final Parser parser) {
    GRAMMARS.computeIfAbsent(parser.getATN(), atn -> new SharedPrediction(MAX_DFA_STATES)).bind(
        parser
    );
  }

  /**
   * Empties the cache when it is over the budget, and gives the parser a simulator over the current
   * context cache when it does not use it yet.
   *
   * @param parser a parser of the grammar whose DFA this object bounds
   */
  void bind(final Parser parser) {
    trim(parser.getInterpreter());
    final ParserATNSimulator current = parser.getInterpreter();
    final PredictionContextCache shared = contexts.get();
    if (current.getSharedContextCache() != shared) {
      parser.setInterpreter(
          new ParserATNSimulator(parser, parser.getATN(), current.decisionToDFA, shared)
      );
    }
  }

  /** Returns how many times the cache was emptied. */
  int clears() {
    return clears.get();
  }

  /** One thread clears at a time; a thread that finds the lock taken goes on with its parse. */
  private void trim(final ParserATNSimulator simulator) {
    if (!clearing.tryLock()) {
      return;
    }
    try {
      final int states = states(simulator.decisionToDFA);
      if (states > maxStates) {
        simulator.clearDFA();
        contexts.set(new PredictionContextCache());
        clears.incrementAndGet();
        LOG.fine(() -> "prediction cache cleared: states=" + states);
      }
    } finally {
      clearing.unlock();
    }
  }

  /** Counts without the simulator's lock: a count a few states stale only delays a clear. */
  private static int states(final DFA... decisions) {
    int states = 0;
    for (final DFA decision : decisions) {
      states += decision.states.size();
    }
    return states;
  }
}
