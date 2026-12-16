package org.crebs.skpackets.elements.general.field;

import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.util.Vector2i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkBiomes;
import org.crebs.skpackets.api.general.Vector2;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketMapBuilderTest {
    private Map<Integer, String> numericKeys;

    @Test
    void buildsChunkBiomeMapsAndRoundTripsCopiedValues() throws ReflectiveOperationException {
        Type type = chunkMapType();
        PacketValue[] entries = {biomeEntry(2, -3)};

        var map = assertInstanceOf(Map.class, PacketArguments.convert(entries, type, "chunks"));

        assertEquals(PacketValue[].class, PacketArguments.expressionType(type));
        assertTrue(PacketRecords.isList(type));
        assertNotNull(PacketRecords.shape(type));
        assertEquals(1, map.size());
        assertInstanceOf(WrapperPlayServerChunkBiomes.ChunkBiomeData.class, map.get(new Vector2i(2, -3)));
        assertEquals(map, PacketArguments.convert(PacketArguments.toSkript(map), type, "chunks"));
    }

    @Test
    void discoversAndInvokesConstructorsWithoutRegistration() {
        var shape = PacketValueDiscovery.discover(UserProfile.class);
        assertNotNull(shape);
        UUID uuid = new UUID(1, 2);

        var profile = assertInstanceOf(UserProfile.class, shape.factory().apply(Map.of(
                "uuid", uuid, "name", "Builder", "texture properties", List.of())));

        assertEquals(uuid, profile.getUUID());
        assertEquals("Builder", profile.getName());
    }

    @Test
    void rejectsDuplicateChunks() throws ReflectiveOperationException {
        Type type = chunkMapType();
        PacketValue[] entries = {biomeEntry(0, 0), biomeEntry(0, 0)};

        var error = assertThrows(IllegalArgumentException.class, () -> PacketArguments.convert(entries, type, "chunks"));

        assertTrue(error.getMessage().contains("Duplicate map key"));
    }

    @Test
    void rejectsMapKeysThatCollideAfterNumericConversion() throws ReflectiveOperationException {
        Map<Number, String> input = new LinkedHashMap<>();
        input.put(1, "first");
        input.put(1L, "second");
        Type type = getClass().getDeclaredField("numericKeys").getGenericType();

        var error = assertThrows(IllegalArgumentException.class, () -> PacketArguments.convert(input, type, "slots"));

        assertTrue(error.getMessage().contains("Duplicate map key"));
    }

    @Test
    void emptyHashedSlotsSurviveReadAndCopy() throws ReflectiveOperationException {
        Type type = WrapperPlayClientClickWindow.class.getMethod("getHashedSlots").getGenericReturnType();
        var slots = Map.of(4, Optional.empty());

        assertEquals(slots, PacketArguments.convert(PacketArguments.toSkript(slots), type, "slots"));
    }

    private static Type chunkMapType() throws ReflectiveOperationException {
        return WrapperPlayServerChunkBiomes.class.getMethod("getChunks").getGenericReturnType();
    }

    private static PacketValue biomeEntry(int x, int z) {
        var biomeData = new PacketValue(new PacketRecord(Map.of("biome id", 1, "section count", 24)));
        return new PacketValue(new PacketRecord(Map.of("key", new Vector2(x, z), "value", biomeData)));
    }
}
