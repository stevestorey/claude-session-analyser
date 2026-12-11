package com.github.stevestorey.claudeanalyser;

import com.github.stevestorey.claudeanalyser.model.Cost;
import com.github.stevestorey.claudeanalyser.model.MessageUsage;
import com.github.stevestorey.claudeanalyser.model.ModelRates;

/**
 * Anthropic public list pricing (USD per million tokens) for the Claude model families
 * and the cost-from-usage calculator.
 *
 * <p>Lookup is done by family <em>prefix</em> ({@code claude-fable-},
 * {@code claude-opus-}, {@code claude-sonnet-}, {@code claude-haiku-}, plus the
 * legacy {@code claude-3-*} id format) so that minor version bumps
 * (4-7, 4-6, 4-5-20250929 …) all resolve to the same rate card without code
 * changes. Where a generation changed price within a family (Opus 4/4.1 vs 4.5+ vs 5.5,
 * Sonnet 4.x vs 5 vs 5.5, Haiku 4.x vs 5.5, Fable 5 vs 5.1 vs 5.2) a more specific
 * prefix is tested first.
 * If/when Anthropic changes published prices, edit the {@code ModelRates}
 * constants below.
 *
 * <p>Fast mode ({@code usage.speed == "fast"}) is billed at a premium base with the
 * usual cache multipliers stacked on top: $10/$50 for Opus 5 / 4.8 (the same card
 * as Fable 5), $8/$40 for Opus 5.5 and $16/$80 for Fable / Mythos 5.2.
 *
 * <p>Haiku 5.5 is priced by prompt length: a request whose prompt (input + cache
 * writes + cache reads) exceeds 100,000 tokens pays the higher card for all of it.
 *
 * <p>Anything that isn't a recognised Anthropic model — including local models like
 * {@code gemma-*.gguf} that show up in the data — resolves to {@link ModelRates#ZERO},
 * meaning tokens are still counted upstream but cost is $0. {@link #isKnown} lets
 * callers detect this case for reporting.
 */
public final class Pricing {

    // Per-MTok USD. Order: input, output, cache-write-5m, cache-write-1h, cache-read.
    // Fable / Mythos 5.1 and 5.2 cache reads are 0.025x input rather than the usual 0.1x.
    private static final ModelRates FABLE_5_2      = new ModelRates( 8.00, 40.00, 10.00, 16.00, 0.20);
    private static final ModelRates FABLE_5_2_FAST = new ModelRates(16.00, 80.00, 20.00, 32.00, 0.40);
    private static final ModelRates FABLE_5_1  = new ModelRates(10.00, 50.00, 12.50, 20.00, 0.25);
    private static final ModelRates FABLE_5    = new ModelRates(10.00, 50.00, 12.50, 20.00, 1.00);
    private static final ModelRates OPUS_FAST  = FABLE_5;
    // Opus 5.5 dropped the price below Opus 5; cache reads are 0.05x input. Fast mode is 2x.
    private static final ModelRates OPUS_5_5      = new ModelRates( 4.00, 20.00,  5.00,  8.00, 0.20);
    private static final ModelRates OPUS_5_5_FAST = new ModelRates( 8.00, 40.00, 10.00, 16.00, 0.40);
    private static final ModelRates OPUS_4_5   = new ModelRates( 5.00, 25.00,  6.25, 10.00, 0.50);
    // Opus 4 and 4.1 (pre-4.5) were priced at the old Opus 3 tier.
    private static final ModelRates OPUS_4     = new ModelRates(15.00, 75.00, 18.75, 30.00, 1.50);
    // Sonnet 5.5 cache reads are 0.05x input.
    private static final ModelRates SONNET_5_5 = new ModelRates( 2.00, 10.00,  2.50,  4.00, 0.10);
    private static final ModelRates SONNET_5   = new ModelRates( 2.00, 10.00,  2.50,  4.00, 0.20);
    private static final ModelRates SONNET_4   = new ModelRates( 3.00, 15.00,  3.75,  6.00, 0.30);
    private static final ModelRates HAIKU_5_5      = new ModelRates(0.10, 0.50, 0.125, 0.20, 0.01);
    private static final ModelRates HAIKU_5_5_LONG = new ModelRates(0.50, 2.50, 0.625, 1.00, 0.05);
    private static final long HAIKU_5_5_LONG_PROMPT_THRESHOLD = 100_000;
    private static final ModelRates HAIKU_4    = new ModelRates( 1.00,  5.00,  1.25,  2.00, 0.10);
    // Legacy claude-3-* id format (older ids put the major version before the tier).
    private static final ModelRates OPUS_3     = new ModelRates(15.00, 75.00, 18.75, 30.00, 1.50);
    private static final ModelRates SONNET_3   = new ModelRates( 3.00, 15.00,  3.75,  6.00, 0.30);
    private static final ModelRates HAIKU_3_5  = new ModelRates( 0.80,  4.00,  1.00,  1.60, 0.08);
    private static final ModelRates HAIKU_3    = new ModelRates( 0.25,  1.25,  0.30,  0.50, 0.03);

    private Pricing() {}

    /**
     * Resolve a model identifier to its rate card, or {@link ModelRates#ZERO} if
     * the model isn't a known Anthropic family. Null-safe.
     */
    public static ModelRates rates(String model) {
        return rates(model, false);
    }

    /**
     * As {@link #rates(String)}, but applies fast-mode pricing when {@code fast}
     * is set and the model is one that offers it (Opus, Fable / Mythos 5.2).
     */
    public static ModelRates rates(String model, boolean fast) {
        return rates(model, fast, 0);
    }

    /**
     * As {@link #rates(String, boolean)}, additionally selecting the long-prompt
     * card for models priced by prompt length (Haiku 5.5). {@code promptTokens}
     * counts every input token of the request, cached or not.
     */
    public static ModelRates rates(String model, boolean fast, long promptTokens) {
        if (model == null) return ModelRates.ZERO;
        var m = model.toLowerCase();
        // Guarded patterns let the switch match by prefix instead of exact value,
        // which keeps the code working as Anthropic ships new minor revisions.
        // More specific prefixes must precede the family-wide fallbacks.
        return switch (m) {
            case String s when s.startsWith("claude-fable-5-2")
                            || s.startsWith("claude-mythos-5-2") -> fast ? FABLE_5_2_FAST : FABLE_5_2;
            case String s when s.startsWith("claude-fable-5-1")
                            || s.startsWith("claude-mythos-5-1") -> FABLE_5_1;
            case String s when s.startsWith("claude-fable-")
                            || s.startsWith("claude-mythos-")    -> FABLE_5;
            case String s when s.startsWith("claude-opus-5-5") -> fast ? OPUS_5_5_FAST : OPUS_5_5;
            case String s when s.startsWith("claude-opus-4-1")
                            || s.startsWith("claude-opus-4-2025") -> OPUS_4;
            case String s when s.startsWith("claude-opus-")   -> fast ? OPUS_FAST : OPUS_4_5;
            case String s when s.startsWith("claude-sonnet-5-5") -> SONNET_5_5;
            case String s when s.startsWith("claude-sonnet-5") -> SONNET_5;
            case String s when s.startsWith("claude-sonnet-") -> SONNET_4;
            case String s when s.startsWith("claude-haiku-5-5") ->
                    promptTokens > HAIKU_5_5_LONG_PROMPT_THRESHOLD ? HAIKU_5_5_LONG : HAIKU_5_5;
            case String s when s.startsWith("claude-haiku-")  -> HAIKU_4;
            // Legacy claude-3-* ids; 3-5-haiku must be tested before 3-haiku.
            case String s when s.startsWith("claude-3-opus")    -> OPUS_3;
            case String s when s.startsWith("claude-3-sonnet")
                            || s.startsWith("claude-3-5-sonnet")
                            || s.startsWith("claude-3-7-sonnet") -> SONNET_3;
            case String s when s.startsWith("claude-3-5-haiku") -> HAIKU_3_5;
            case String s when s.startsWith("claude-3-haiku")   -> HAIKU_3;
            default -> ModelRates.ZERO;
        };
    }

    /** True iff the model resolves to a non-zero Anthropic rate card. */
    public static boolean isKnown(String model) {
        return rates(model) != ModelRates.ZERO;
    }

    /**
     * Convert one message's token counts into a USD {@link Cost}, broken into the
     * four billing buckets. Cache writes at the two TTLs are summed into a single
     * {@code cacheWrite} field on the result; the per-tier split lives only on
     * the input {@link MessageUsage}.
     */
    public static Cost cost(MessageUsage u) {
        long prompt = u.inputTokens() + u.cacheCreate5mTokens() + u.cacheCreate1hTokens() + u.cacheReadTokens();
        var r = rates(u.model(), u.fast(), prompt);
        double input  = u.inputTokens()  * r.input()  / 1_000_000.0;
        double output = u.outputTokens() * r.output() / 1_000_000.0;
        double cw     = u.cacheCreate5mTokens() * r.cacheWrite5m() / 1_000_000.0
                      + u.cacheCreate1hTokens() * r.cacheWrite1h() / 1_000_000.0;
        double cr     = u.cacheReadTokens() * r.cacheRead() / 1_000_000.0;
        return new Cost(input, output, cw, cr);
    }
}
