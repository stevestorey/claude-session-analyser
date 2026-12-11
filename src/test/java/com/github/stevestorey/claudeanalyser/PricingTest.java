package com.github.stevestorey.claudeanalyser;

import com.github.stevestorey.claudeanalyser.model.MessageUsage;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PricingTest {

    @Test void opusInputAndOutput() {
        var u = new MessageUsage(Instant.EPOCH, "claude-opus-4-7", 1_000_000, 1_000_000, 0, 0, 0, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(5.00, within(1e-9));
        assertThat(c.output()).isCloseTo(25.00, within(1e-9));
        assertThat(c.total()).isCloseTo(30.00, within(1e-9));
    }

    @Test void sonnetCacheTiers() {
        var u = new MessageUsage(Instant.EPOCH, "claude-sonnet-4-5-20250929",
                0, 0, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.cacheWrite()).isCloseTo(3.75 + 6.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.30, within(1e-9));
    }

    @Test void haikuRates() {
        var u = new MessageUsage(Instant.EPOCH, "claude-haiku-4-5-20251001", 1_000_000, 1_000_000, 0, 0, 0, false);
        var c = Pricing.cost(u);
        assertThat(c.total()).isCloseTo(6.00, within(1e-9));
    }

    @Test void fableInputAndOutput() {
        var u = new MessageUsage(Instant.EPOCH, "claude-fable-5", 1_000_000, 1_000_000, 0, 0, 0, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(10.00, within(1e-9));
        assertThat(c.output()).isCloseTo(50.00, within(1e-9));
        assertThat(c.total()).isCloseTo(60.00, within(1e-9));
    }

    @Test void fableCacheTiers() {
        var u = new MessageUsage(Instant.EPOCH, "claude-fable-5",
                0, 0, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.cacheWrite()).isCloseTo(12.50 + 20.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(1.00, within(1e-9));
    }

    @Test void fable51CheaperCacheReads() {
        var u = new MessageUsage(Instant.EPOCH, "claude-fable-5-1", 1_000_000, 0, 0, 0, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(10.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.25, within(1e-9));
        assertThat(Pricing.rates("claude-mythos-5-1").cacheRead()).isEqualTo(0.25);
        assertThat(Pricing.rates("claude-mythos-5").cacheRead()).isEqualTo(1.00);
    }

    @Test void sonnet5IsCheaperThanSonnet4() {
        var u = new MessageUsage(Instant.EPOCH, "claude-sonnet-5",
                1_000_000, 1_000_000, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(2.00, within(1e-9));
        assertThat(c.output()).isCloseTo(10.00, within(1e-9));
        assertThat(c.cacheWrite()).isCloseTo(2.50 + 4.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.20, within(1e-9));
        assertThat(Pricing.rates("claude-sonnet-4-6").input()).isEqualTo(3.00);
    }

    @Test void opusGenerations() {
        assertThat(Pricing.rates("claude-opus-4-20250514").input()).isEqualTo(15.00);
        assertThat(Pricing.rates("claude-opus-4-1-20250805").output()).isEqualTo(75.00);
        assertThat(Pricing.rates("claude-opus-4-5-20251101").input()).isEqualTo(5.00);
        assertThat(Pricing.rates("claude-opus-4-8").input()).isEqualTo(5.00);
        assertThat(Pricing.rates("claude-opus-5").input()).isEqualTo(5.00);
    }

    @Test void fastModeOpusUsesPremiumCard() {
        var std  = new MessageUsage(Instant.EPOCH, "claude-opus-5", 1_000_000, 1_000_000, 0, 0, 1_000_000, false);
        var fast = new MessageUsage(Instant.EPOCH, "claude-opus-5", 1_000_000, 1_000_000, 0, 0, 1_000_000, true);
        assertThat(Pricing.cost(std).total()).isCloseTo(30.50, within(1e-9));
        assertThat(Pricing.cost(fast).total()).isCloseTo(61.00, within(1e-9));
        // Fast mode only exists for Opus; the flag is ignored elsewhere.
        assertThat(Pricing.rates("claude-sonnet-5", true)).isEqualTo(Pricing.rates("claude-sonnet-5"));
    }

    @Test void opus55IsCheaperThanOpus5() {
        var u = new MessageUsage(Instant.EPOCH, "claude-opus-5-5",
                1_000_000, 1_000_000, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(4.00, within(1e-9));
        assertThat(c.output()).isCloseTo(20.00, within(1e-9));
        assertThat(c.cacheWrite()).isCloseTo(5.00 + 8.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.20, within(1e-9));
        assertThat(Pricing.rates("claude-opus-5").input()).isEqualTo(5.00);
    }

    @Test void fastModeOpus55() {
        var fast = new MessageUsage(Instant.EPOCH, "claude-opus-5-5", 1_000_000, 1_000_000, 0, 0, 1_000_000, true);
        assertThat(Pricing.cost(fast).total()).isCloseTo(8.00 + 40.00 + 0.40, within(1e-9));
    }

    @Test void fable52() {
        var u = new MessageUsage(Instant.EPOCH, "claude-fable-5-2",
                1_000_000, 1_000_000, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(8.00, within(1e-9));
        assertThat(c.output()).isCloseTo(40.00, within(1e-9));
        assertThat(c.cacheWrite()).isCloseTo(10.00 + 16.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.20, within(1e-9));
        assertThat(Pricing.rates("claude-mythos-5-2")).isEqualTo(Pricing.rates("claude-fable-5-2"));
    }

    @Test void fastModeFable52() {
        var fast = new MessageUsage(Instant.EPOCH, "claude-fable-5-2", 1_000_000, 1_000_000, 0, 0, 1_000_000, true);
        assertThat(Pricing.cost(fast).total()).isCloseTo(16.00 + 80.00 + 0.40, within(1e-9));
        // Fable 5.1 has no fast mode.
        assertThat(Pricing.rates("claude-fable-5-1", true)).isEqualTo(Pricing.rates("claude-fable-5-1"));
    }

    @Test void sonnet55CheaperCacheReads() {
        var u = new MessageUsage(Instant.EPOCH, "claude-sonnet-5-5",
                1_000_000, 1_000_000, 1_000_000, 1_000_000, 1_000_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(2.00, within(1e-9));
        assertThat(c.output()).isCloseTo(10.00, within(1e-9));
        assertThat(c.cacheWrite()).isCloseTo(2.50 + 4.00, within(1e-9));
        assertThat(c.cacheRead()).isCloseTo(0.10, within(1e-9));
    }

    @Test void haiku55ShortPrompt() {
        var u = new MessageUsage(Instant.EPOCH, "claude-haiku-5-5", 40_000, 1_000_000, 20_000, 10_000, 30_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(40_000 * 0.10 / 1e6, within(1e-12));
        assertThat(c.output()).isCloseTo(0.50, within(1e-12));
        assertThat(c.cacheWrite()).isCloseTo((20_000 * 0.125 + 10_000 * 0.20) / 1e6, within(1e-12));
        assertThat(c.cacheRead()).isCloseTo(30_000 * 0.01 / 1e6, within(1e-12));
    }

    @Test void haiku55LongPromptCountsCachedTokens() {
        // 1k uncached input + 100k cache read = 101k prompt tokens: over the threshold.
        var u = new MessageUsage(Instant.EPOCH, "claude-haiku-5-5", 1_000, 1_000_000, 0, 0, 100_000, false);
        var c = Pricing.cost(u);
        assertThat(c.input()).isCloseTo(1_000 * 0.50 / 1e6, within(1e-12));
        assertThat(c.output()).isCloseTo(2.50, within(1e-12));
        assertThat(c.cacheRead()).isCloseTo(100_000 * 0.05 / 1e6, within(1e-12));
        // Exactly 100k stays on the short card.
        assertThat(Pricing.rates("claude-haiku-5-5", false, 100_000).input()).isEqualTo(0.10);
        assertThat(Pricing.rates("claude-haiku-4-5-20251001").input()).isEqualTo(1.00);
    }

    @Test void legacyClaude3Families() {
        assertThat(Pricing.rates("claude-3-opus-20240229").input()).isEqualTo(15.00);
        assertThat(Pricing.rates("claude-3-5-sonnet-20241022").input()).isEqualTo(3.00);
        assertThat(Pricing.rates("claude-3-7-sonnet-20250219").input()).isEqualTo(3.00);
        assertThat(Pricing.rates("claude-3-5-haiku-20241022").input()).isEqualTo(0.80);
        assertThat(Pricing.rates("claude-3-haiku-20240307").input()).isEqualTo(0.25);
    }

    @Test void unknownModelHasZeroCost() {
        var u = new MessageUsage(Instant.EPOCH, "gemma-9b.gguf", 1_000_000, 1_000_000, 0, 0, 0, false);
        assertThat(Pricing.isKnown(u.model())).isFalse();
        assertThat(Pricing.cost(u).total()).isZero();
    }
}
