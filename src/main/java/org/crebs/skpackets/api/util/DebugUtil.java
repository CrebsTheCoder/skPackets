/*
 * MIT License
 *
 * Copyright (c) 2026 3add
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software
 * and associated documentation files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use, copy, modify, merge, publish,
 * distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
 * BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.crebs.skpackets.api.util;

import ch.njol.skript.aliases.ItemType;
import com.github.retrooper.packetevents.protocol.ProtocolVersion;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3i;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

public class DebugUtil {

    private static final int MAX_DEPTH = 5;
    private static final String INDENT_STEP = "  ";

    private static final ClassValue<List<Method>> GETTERS = new ClassValue<>() {
        @Override protected List<Method> computeValue(Class<?> type) {
            return Arrays.stream(type.getDeclaredMethods())
                    .filter(method -> !method.isAnnotationPresent(Deprecated.class))
                    .filter(method -> method.getParameterCount() == 0 && method.getReturnType() != void.class)
                    .filter(method -> !Modifier.isStatic(method.getModifiers()) && !method.isBridge() && !method.isSynthetic())
                    .filter(method -> method.getName().startsWith("get") || method.getName().startsWith("is"))
                    .filter(method -> !method.getName().contains("Handle")
                            && !method.getName().contains("copy")
                            && !method.getName().contains("toString")
                            && !method.getName().contains("PacketEventsData"))
                    .filter(Method::trySetAccessible)
                    .toList();
        }
    };

    public static String getDebugString(Object obj) {
        if (obj == null) {
            return "<none>";
        }

        StringBuilder output = new StringBuilder();

        output.append(obj.getClass().getSimpleName()).append(":\n");

        appendFields(obj, 1, output);

        return output.toString().stripTrailing();
    }

    private static void appendFields(Object obj, int depth, StringBuilder output) {
        if (obj == null || depth > MAX_DEPTH) {
            return;
        }

        for (Method method : GETTERS.get(obj.getClass())) {
            String name = cleanFieldName(method.getName());
            int start = output.length();
            try {
                processValue(name, method.invoke(obj), depth, output);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Throwable cause = failure instanceof InvocationTargetException invocation
                        ? invocation.getCause() : failure;
                output.setLength(start);
                output.append(INDENT_STEP.repeat(depth)).append(name)
                        .append(": [Couldn't read field: ").append(cause).append("]\n");
            }
        }
    }

    private static void processValue(
            String fieldName, Object value, int depth, StringBuilder output) {
        String indent = INDENT_STEP.repeat(depth);

        value = unwrap(value);

        if (value instanceof Map<?, ?> map) {
            appendMap(indent, fieldName, map, depth, output);
        } else if (value != null && (value instanceof Iterable<?> || value.getClass().isArray())) {
            appendList(fieldName, value, depth, output);
        } else if (depth < MAX_DEPTH && !isSimpleValue(value)) {
            output.append(indent).append(fieldName).append(":\n");
            appendFields(value, depth + 1, output);
        } else {
            output.append(indent).append(fieldName).append(": ")
                    .append(valueToString(value)).append('\n');
        }
    }

    private static void appendMap(String indent, String name, Map<?, ?> map, int depth, StringBuilder output) {
        output.append(indent).append(name).append(':');
        if (map.isEmpty()) {
            output.append(" <empty map>\n");
        } else if (depth >= MAX_DEPTH) {
            output.append(' ').append(valueToString(map)).append('\n');
        } else {
            output.append('\n');
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                processValue(valueToString(entry.getKey()), entry.getValue(), depth + 1, output);
            }
        }
    }

    private static void appendList(String name, Object value, int depth, StringBuilder output) {
        List<?> list = asList(value);
        String indent = INDENT_STEP.repeat(depth);
        output.append(indent).append(name).append(':');
        if (list.isEmpty()) {
            output.append(" <empty list>\n");
            return;
        }

        boolean compact = true;
        boolean metadata = false;
        for (Object item : list) {
            if (item instanceof EntityData<?>) {
                metadata = true;
                break;
            }
            compact &= depth >= MAX_DEPTH || isSimpleValue(item);
        }
        if (metadata) {
            output.append('\n');
            for (Object item : list) {
                output.append(indent).append(INDENT_STEP);
                appendMetadataEntry(item, output);
            }
        } else if (compact) {
            output.append(' ').append(valueToString(list)).append('\n');
        } else {
            output.append('\n');
            int index = 0;
            for (Object item : list) {
                processValue("- " + index++, item, depth + 1, output);
            }
        }
    }

    private static List<?> asList(Object value) {
        if (value instanceof List<?> list) return list;
        if (value instanceof Iterable<?> iterable) {
            List<Object> entries = new ArrayList<>();
            iterable.forEach(entries::add);
            return entries;
        }
        int length = Array.getLength(value);
        List<Object> entries = new ArrayList<>(length);
        for (int i = 0; i < length; i++) {
            entries.add(Array.get(value, i));
        }
        return entries;
    }

    private static String cleanFieldName(String methodName) {
        String fieldName = methodName;
        if (fieldName.startsWith("get")) {
            fieldName = fieldName.substring(3);
        } else if (fieldName.startsWith("is")) {
            fieldName = fieldName.substring(2);
        }

        StringBuilder skriptName = new StringBuilder();
        for (char c : fieldName.toCharArray()) {
            if (Character.isUpperCase(c)) {
                if (!skriptName.isEmpty()) {
                    skriptName.append(" ");
                }
                skriptName.append(Character.toLowerCase(c));
            } else {
                skriptName.append(c);
            }
        }
        return skriptName.toString();
    }

    private static boolean isSimpleValue(Object value) {
        return value == null
                || value instanceof String
                || value instanceof Number
                || value instanceof Boolean
                || value instanceof Character
                || value instanceof UUID
                || value instanceof Enum<?>
                || value instanceof Component
                || value instanceof EntityType
                || value instanceof EntityDataType<?>
                || value instanceof Vector3d
                || value instanceof Vector3i
                || value instanceof Location
                || value instanceof org.bukkit.Location
                || value instanceof ItemStack
                || value instanceof org.bukkit.inventory.ItemStack
                || value instanceof ProtocolVersion
                || value instanceof ItemType
                || value instanceof com.github.retrooper.packetevents.protocol.item.type.ItemType
                || value instanceof ResourceLocation
                || value instanceof NamespacedKey;
    }

    private static String valueToString(Object value) {
        return valueToString(value, MAX_DEPTH);
    }

    private static Object unwrap(Object value) {
        while (value instanceof Optional<?> optional) {
            value = optional.orElse(null);
        }
        return value;
    }

    private static String valueToString(Object value, int remainingDepth) {
        value = unwrap(value);
        return switch (value) {
            case null -> "<none>";
            case Enum<?> anEnum -> anEnum.name().toLowerCase(Locale.ENGLISH).replace("_", " ");
            case Map<?, ?> map -> {
                if (remainingDepth == 0) yield "{...}";
                StringJoiner entries = new StringJoiner(", ", "{", "}");
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    entries.add(valueToString(entry.getKey(), remainingDepth - 1)
                            + "=" + valueToString(entry.getValue(), remainingDepth - 1));
                }
                yield entries.toString();
            }
            case Collection<?> collection -> compactList(collection, remainingDepth);
            default -> value.getClass().isArray()
                    ? compactList(asList(value), remainingDepth) : value.toString();
        };
    }

    private static String compactList(Iterable<?> values, int remainingDepth) {
        if (remainingDepth == 0) return "[...]";
        StringJoiner entries = new StringJoiner(", ", "[", "]");
        for (Object entry : values) {
            entries.add(valueToString(entry, remainingDepth - 1));
        }
        return entries.toString();
    }

    private static void appendMetadataEntry(Object data, StringBuilder builder) {
        if (data == null) {
            builder.append("<empty metadata entry>\n");
            return;
        }

        if (!(data instanceof EntityData<?> metadata)) {
            builder.append("Unknown metadata entry: ").append(valueToString(data)).append("\n");
            return;
        }

        String typeString = Objects.toString(metadata.getType());
        int start = typeString.indexOf('[');
        int end = typeString.indexOf(']');
        if (start != -1 && end != -1 && end > start) {
            typeString = typeString.substring(start + 1, end);
        }

        builder.append("[")
                .append(metadata.getIndex())
                .append(": ")
                .append(typeString.toLowerCase(Locale.ENGLISH))
                .append(" = ")
                .append(valueToString(metadata.getValue()))
                .append("]\n");
    }
}
