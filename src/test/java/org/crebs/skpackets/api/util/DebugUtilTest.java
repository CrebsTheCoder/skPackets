package org.crebs.skpackets.api.util;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import org.crebs.skpackets.support.PacketEventsTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebugUtilTest {
    @BeforeAll static void initialize() { PacketEventsTestBootstrap.initialize(); }

    @Test void formatsTypedMetadataIncludingNullAndMixedEntries() {
        Holder holder = new Holder(Arrays.asList(new EntityData<>(2, EntityDataTypes.STRING, "hello"), null, "other"));
        String output = DebugUtil.getDebugString(holder);
        assertTrue(output.contains("[2:"), output);
        assertTrue(output.contains(" = hello]"), output);
        assertTrue(output.contains("<empty metadata entry>"), output);
        assertTrue(output.contains("Unknown metadata entry: other"), output);
        assertFalse(output.contains("Couldn't read field"), output);
    }

    @Test void repeatedDebugReadsStillUseCurrentValues() {
        Holder holder = new Holder(List.of("first"));
        assertTrue(DebugUtil.getDebugString(holder).contains("first"));
        holder.entries = List.of("second");
        assertTrue(DebugUtil.getDebugString(holder).contains("second"));
    }

    @Test
    void reportsFailingGetterAlongsideReadableFields() {
        String output = DebugUtil.getDebugString(new Object() {
            public String getBroken() { throw new IllegalStateException("unavailable"); }
            public String getReadable() { return "still available"; }
        });

        assertTrue(output.contains("broken: [Couldn't read field: java.lang.IllegalStateException: unavailable]"), output);
        assertTrue(output.contains("readable: still available"), output);
    }

    @Test
    void nestedDebugValues() {
        Object[] loop = new Object[1];
        loop[0] = loop;
        String output = DebugUtil.getDebugString(new Holder(List.of(new DisplayComponent(), loop)));

        assertTrue(output.contains("text: hello"));
        assertTrue(output.contains("[...]"));
    }

    @Test
    void brokenIterable() {
        String output = DebugUtil.getDebugString(new Object() {
            public Iterable<?> getBroken() {
                return () -> { throw new IllegalStateException("cannot iterate"); };
            }
            public String getReadable() { return "hi"; }
        });

        assertTrue(output.contains("broken: [Couldn't read field: java.lang.IllegalStateException: cannot iterate]"));
        assertTrue(output.contains("readable: hi"));
    }

    private static class DisplayComponent {
        public String getText() { return "hello"; }
    }

    public static class Holder {
        private List<?> entries;
        Holder(List<?> entries) { this.entries = entries; }
        public List<?> getEntries() { return entries; }
    }
}
