package org.crebs.skpackets.elements.general.field;

import org.crebs.skpackets.api.general.packet.PacketAccessManager;
import com.github.retrooper.packetevents.wrapper.login.client.WrapperLoginClientEncryptionResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PacketFieldBindingTest {
    @ParameterizedTest
    @CsvSource({
            "keyBytes, key bytes, client key bytes, encrypted shared secret",
            "signatureBytes, signature bytes, signature, encrypted verify token"
    })
    void bindsLoginResponseFieldsWithLegacyAliases(String parameter, String fieldName, String property, String legacyName) {
        var wrapper = WrapperLoginClientEncryptionResponse.class;
        var argument = PacketConstructor.find(wrapper).arguments().stream()
                .filter(candidate -> candidate.name().equals(parameter))
                .findFirst()
                .orElseThrow();

        var binding = PacketFieldBinding.parameter(wrapper, argument, PacketAccessManager.methods(wrapper));

        assertEquals(fieldName, binding.name());
        assertEquals(List.of(property, legacyName), binding.aliases());
        assertNotNull(binding.getter());
        assertNotNull(binding.setter());
    }
}
