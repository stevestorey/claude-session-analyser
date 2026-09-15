package com.github.stevestorey.claudeanalyser;

import com.github.stevestorey.claudeanalyser.model.MessageUsage;
import com.github.stevestorey.claudeanalyser.model.Session;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MainTest {

    private static MessageUsage usage(String ts, long input) {
        return new MessageUsage(Instant.parse(ts), "claude-opus-4-7", input, 1, 0, 0, 0, false);
    }

    private static Session session(String id, String parentId, MessageUsage... usages) {
        return new Session(id, Path.of(id + ".jsonl"), "-opt-projects-paris",
                null, parentId, List.of(usages));
    }

    @Test void foldsAgentUsageIntoParent() {
        Session parent = session("parent", null, usage("2026-05-09T12:00:00Z", 100));
        Session agent = session("agent-a1", "parent", usage("2026-05-09T12:05:00Z", 40));

        List<Session> merged = Main.attributeSubagents(List.of(parent, agent));

        assertThat(merged).hasSize(1);
        Session s = merged.get(0);
        assertThat(s.sessionId()).isEqualTo("parent");
        assertThat(s.usages()).hasSize(2);
        assertThat(s.usages().stream().mapToLong(MessageUsage::inputTokens).sum()).isEqualTo(140);
    }

    @Test void emptyParentStillReceivesAgentUsage() {
        Session parent = session("parent", null);
        Session agent = session("agent-a1", "parent", usage("2026-05-09T12:05:00Z", 40));

        List<Session> merged = Main.attributeSubagents(List.of(parent, agent));

        assertThat(merged).hasSize(1);
        assertThat(merged.get(0).sessionId()).isEqualTo("parent");
        assertThat(merged.get(0).usages()).hasSize(1);
    }

    @Test void orphanAgentKeptAsStandaloneRow() {
        Session agent = session("agent-a1", "gone", usage("2026-05-09T12:05:00Z", 40));

        List<Session> merged = Main.attributeSubagents(List.of(agent));

        assertThat(merged).hasSize(1);
        assertThat(merged.get(0).sessionId()).isEqualTo("agent-a1");
    }
}
