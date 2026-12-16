package org.crebs.skpackets.elements.general.field;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import org.crebs.skpackets.api.general.packet.PacketAccessManager;
import org.crebs.skpackets.api.util.field.ConstructionContext;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.TypeReference;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Type;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;

record PacketConstructor(Constructor<?> method, List<PacketConstructor.Argument> arguments,
                         Function<Object[], Object> factory) {
    private static final ClassValue<PacketConstructor> CONSTRUCTORS = new ClassValue<>() {
        @Override protected PacketConstructor computeValue(Class<?> type) { return discover(type); }
    };

    // Keep existing Skript field schemas independent of bytecode method order.
    private static final Map<String, List<String>> PREFERRED = Map.ofEntries(
            Map.entry("WrapperConfigClientPluginMessage", List.of("String", "byte[]")),
            Map.entry("WrapperConfigServerPluginMessage", List.of("String", "byte[]")),
            Map.entry("WrapperLoginServerEncryptionRequest", List.of("long", "String", "byte[]", "boolean")),
            Map.entry("WrapperPlayClientChatAck", List.of("int")),
            Map.entry("WrapperPlayClientChatCommand", List.of("String", "MessageSignData", "List", "Update")),
            Map.entry("WrapperPlayClientChatMessage", List.of("String", "MessageSignData", "Update")),
            Map.entry("WrapperPlayClientCraftRecipeRequest", List.of("int", "ResourceLocation", "boolean")),
            Map.entry("WrapperPlayClientInteractEntity", List.of("int", "InteractionHand", "Vector3d", "boolean")),
            Map.entry("WrapperPlayClientPlayerDigging", List.of("DiggingAction", "Vector3i", "BlockFace", "int")),
            Map.entry("WrapperPlayClientPluginMessage", List.of("String", "byte[]")),
            Map.entry("WrapperPlayClientSetDisplayedRecipe", List.of("RecipeDisplayId")),
            Map.entry("WrapperPlayClientSpectateEntity", List.of("Integer")),
            Map.entry("WrapperPlayServerBlockChange", List.of("Vector3i", "WrappedBlockState")),
            Map.entry("WrapperPlayServerChangeGameState", List.of("Reason", "float")),
            Map.entry("WrapperPlayServerCraftRecipeResponse", List.of("int", "RecipeDisplay")),
            Map.entry("WrapperPlayServerDeleteChat", List.of("byte[]")),
            Map.entry("WrapperPlayServerDestroyEntities", List.of("int[]")),
            Map.entry("WrapperPlayServerEntityMetadata", List.of("int", "List")),
            Map.entry("WrapperPlayServerExplosion", List.of("Vector3d", "float", "List", "Vector3d", "Particle", "Particle", "BlockInteraction", "Sound", "WeightedList")),
            Map.entry("WrapperPlayServerPlayerInfo", List.of("Action", "List")),
            Map.entry("WrapperPlayServerPlayerInfoRemove", List.of("UUID[]")),
            Map.entry("WrapperPlayServerPlayerInfoUpdate", List.of("EnumSet", "List")),
            Map.entry("WrapperPlayServerPluginMessage", List.of("String", "byte[]")),
            Map.entry("WrapperPlayServerRespawn", List.of("DimensionTypeRef", "String", "Difficulty", "long", "GameMode", "GameMode", "boolean", "boolean", "byte", "WorldBlockPosition", "Integer", "int")),
            Map.entry("WrapperPlayServerSetCooldown", List.of("ResourceLocation", "int")),
            Map.entry("WrapperPlayServerSetTitleText", List.of("Component")),
            Map.entry("WrapperPlayServerSoundEffect", List.of("Sound", "SoundCategory", "Vector3d", "float", "float", "long")),
            Map.entry("WrapperPlayServerSpawnLivingEntity", List.of("int", "UUID", "EntityType", "Vector3d", "float", "float", "float", "Vector3d", "List")),
            Map.entry("WrapperPlayServerSpawnPlayer", List.of("int", "UUID", "Vector3d", "float", "float", "List")),
            Map.entry("WrapperPlayServerStatistics", List.of("List")),
            Map.entry("WrapperPlayServerTeams", List.of("String", "TeamMode", "ScoreBoardTeamInfo", "Collection")),
            Map.entry("WrapperPlayServerWindowProperty", List.of("int", "int", "int")),
            Map.entry("WrapperStatusServerResponse", List.of("String")));

    record Argument(String name, Type type, boolean nullable) {
        boolean injected() {
            Class<?> raw = PacketArguments.raw(type);
            return raw == PacketTypeCommon.class || raw == ClientVersion.class;
        }
    }

    static PacketConstructor find(Class<?> wrapper) {
        return CONSTRUCTORS.get(wrapper);
    }

    private static PacketConstructor discover(Class<?> wrapper) {
        List<String> preferred = PREFERRED.get(wrapper.getSimpleName());
        List<Constructor<?>> candidates = Arrays.stream(wrapper.getConstructors())
                .filter(constructor -> !constructor.isAnnotationPresent(Deprecated.class))
                .filter(constructor -> Arrays.stream(constructor.getParameterTypes())
                        .noneMatch(type -> type == PacketReceiveEvent.class || type == PacketSendEvent.class))
                .filter(constructor -> preferred == null || Arrays.stream(constructor.getParameterTypes())
                        .map(Class::getSimpleName).toList().equals(preferred))
                .sorted(Comparator.<Constructor<?>>comparingInt(Constructor::getParameterCount).reversed())
                .toList();
        if (candidates.isEmpty()) {
            throw new IllegalStateException("No supported PacketEvents constructor for " + wrapper.getName());
        }
        Constructor<?> constructor = candidates.getFirst();
        if (candidates.size() > 1 && candidates.get(1).getParameterCount() == constructor.getParameterCount()) {
            throw new IllegalStateException("Ambiguous PacketEvents constructors for " + wrapper.getName()
                    + ". Declare a preferred signature.");
        }

        String descriptor = MethodType.methodType(void.class, constructor.getParameterTypes()).descriptorString();
        try (var stream = wrapper.getResourceAsStream("/" + wrapper.getName().replace('.', '/') + ".class")) {
            if (stream == null) throw new IllegalStateException("Couldn't read PacketEvents class: " + wrapper.getName());
            ClassNode classNode = new ClassNode();
            new ClassReader(stream).accept(classNode, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            for (MethodNode model : classNode.methods) {
                if (!model.name.equals("<init>") || !model.desc.equals(descriptor)) continue;
                var parameters = constructor.getParameters();
                List<Argument> arguments = new ArrayList<>();
                for (int i = 0; i < parameters.length; i++) {
                    if (!parameters[i].isNamePresent()) throw new IllegalStateException("PacketEvents constructor has no parameter names: " + constructor);
                    arguments.add(new Argument(parameters[i].getName(), parameters[i].getParameterizedType(), nullable(model, i)));
                }
                return new PacketConstructor(constructor, List.copyOf(arguments), PacketAccessManager.constructor(constructor));
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Couldn't read PacketEvents constructor for " + wrapper.getName(), exception);
        }
        throw new IllegalStateException("Couldn't find constructor in PacketEvents bytecode: " + constructor);
    }

    @SuppressWarnings("UnstableApiUsage")
    PacketWrapper<?> create(ConstructionContext<PacketTypeCommon, ?> values, Map<String, PacketFieldBinding> fields) {
        Object[] args = new Object[arguments.size()];
        for (int i = 0; i < arguments.size(); i++) {
            Argument argument = arguments.get(i);
            Class<?> raw = PacketArguments.raw(argument.type());
            if (raw == PacketTypeCommon.class) args[i] = values.getKey();
            else if (raw == ClientVersion.class) args[i] = PacketEvents.getAPI().getServerManager().getVersion().toClientVersion();
            else args[i] = fields.get(argument.name()).constructorValue(values);
        }
        try {
            PacketWrapper<?> packet = (PacketWrapper<?>) factory.apply(args);
            if (packet.getPacketTypeData().getPacketType() == null) {
                packet.getPacketTypeData().setPacketType(values.getKey());
                packet.getPacketTypeData().setNativePacketId(values.getKey().getId(packet.getServerVersion().toClientVersion()));
            }
            return packet;
        } catch (IllegalArgumentException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            throw new IllegalArgumentException("Couldn't create " + values.getKey().getName() + ": " + cause.getMessage(), cause);
        }
    }

    static boolean nullable(MethodNode model, int index) {
        return Stream.of(model.invisibleTypeAnnotations, model.visibleTypeAnnotations)
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .anyMatch(annotation -> {
                    TypeReference target = new TypeReference(annotation.typeRef);
                    return target.getSort() == TypeReference.METHOD_FORMAL_PARAMETER
                            && target.getFormalParameterIndex() == index
                            && (annotation.typePath == null || annotation.typePath.getLength() == 0)
                            && annotation.desc.endsWith("/Nullable;");
                });
    }
}
