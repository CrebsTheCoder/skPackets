package org.crebs.skpackets.api.util.field;

import ch.njol.skript.Skript;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.mockStatic;

class FieldValuesTest {
    @Test
    void invalidArrayValuesReportAnErrorAndPreserveTheField() {
        Object source = new Object();
        Number[] original = {1, 2};
        AtomicReference<Number[]> stored = new AtomicReference<>(original);
        FieldAccessor<Object, Number[]> accessor = new FieldAccessor<>(
                "numbers", new String[0], Number[].class, false,
                ignored -> stored.get(), (ignored, value) -> stored.set(value));
        try (var skript = mockStatic(Skript.class)) {
            assertDoesNotThrow(() -> FieldValues.set(new Object[]{source}, ignored -> accessor,
                    new Object[]{"invalid"}, "packet"));
            assertSame(original, stored.get());
            skript.verify(() -> Skript.error(anyString()));
            FieldValues.set(new Object[]{source}, ignored -> accessor, new Object[]{3, 4}, "packet");
            assertArrayEquals(new Number[]{3, 4}, stored.get());
        }
    }

    @Test
    void nullScalar() {
        var errors = new ArrayList<String>();
        FieldAccessor<Object, Number> accessor = new FieldAccessor<>(
                "count", new String[0], Number.class, false, ignored -> 1,
                (ignored, value) -> fail("setter called"));

        FieldValues.set(new Object[]{new Object()}, ignored -> accessor, new Object[]{null}, "packet", errors::add);

        assertEquals(List.of("Can't set packet field 'count' to a value of type null. Expected: Number"), errors);
    }
}
