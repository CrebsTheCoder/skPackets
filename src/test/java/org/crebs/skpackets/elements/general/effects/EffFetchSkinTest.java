package org.crebs.skpackets.elements.general.effects;

import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import org.bukkit.event.Event;
import org.crebs.skpackets.api.entity.Skin;
import org.crebs.skpackets.api.entity.SkinManager;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.MockMakers.INLINE;
import static org.mockito.Mockito.*;

class EffFetchSkinTest {
    @Test
    void writesFetchedSkinToTheDestination() throws Exception {
        Event event = mock(Event.class);
        Expression<String> name = mock(Expression.class);
        Expression<?> destination = mock(Expression.class);
        when(name.getSingle(event)).thenReturn("player1");
        Skin skin = new Skin("value", "signature");
        EffFetchSkin effect = effect(name, destination);
        try (MockedStatic<SkinManager> manager = mockStatic(SkinManager.class, withSettings().mockMaker(INLINE))) {
            manager.when(() -> SkinManager.getOfflinePlayer("player1")).thenReturn(skin);
            effect.execute(event);
            verify(destination).change(event, new Skin[]{skin}, ChangeMode.SET);
        }
    }

    @Test
    void failedFetchLeavesDestinationUnchanged() throws Exception {
        Event event = mock(Event.class);
        Expression<String> name = mock(Expression.class);
        Expression<?> destination = mock(Expression.class);
        when(name.getSingle(event)).thenReturn("player2");
        try (MockedStatic<SkinManager> manager = mockStatic(SkinManager.class, withSettings().mockMaker(INLINE))) {
            manager.when(() -> SkinManager.getOfflinePlayer("player2")).thenThrow(new IllegalStateException("offline"));
            effect(name, destination).execute(event);
            verifyNoInteractions(destination);
        }
    }

    @Test
    void testToString() throws Exception {
        Expression<String> name = mock(Expression.class);
        Expression<?> destination = mock(Expression.class);
        when(name.toString(null, false)).thenReturn("{_name}");
        when(destination.toString(null, false)).thenReturn("{_skin}");

        assertEquals("fetch skin for {_name} into {_skin}", effect(name, destination).toString(null, false));
        verify(name, never()).getSingle(null);
    }

    private EffFetchSkin effect(Expression<?> name, Expression<?> destination) throws Exception {
        EffFetchSkin effect = new EffFetchSkin();
        Field nameField = EffFetchSkin.class.getDeclaredField("nameExpr");
        nameField.setAccessible(true);
        nameField.set(effect, name);
        Field destinationField = EffFetchSkin.class.getDeclaredField("expression");
        destinationField.setAccessible(true);
        destinationField.set(effect, destination);
        return effect;
    }
}
