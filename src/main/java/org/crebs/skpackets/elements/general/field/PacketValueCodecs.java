package org.crebs.skpackets.elements.general.field;

import ch.njol.skript.aliases.ItemType;
import ch.njol.skript.util.Color;
import ch.njol.skript.util.ColorRGB;
import ch.njol.skript.util.Direction;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.HumanoidArm;
import com.github.retrooper.packetevents.protocol.potion.PotionType;
import com.github.retrooper.packetevents.protocol.sound.Sound;
import com.github.retrooper.packetevents.protocol.sound.SoundCategory;
import com.github.retrooper.packetevents.protocol.sound.Sounds;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.protocol.world.Difficulty;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.util.Vector2i;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.configuration.client.WrapperConfigClientResourcePackStatus;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientResourcePackStatus;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.bukkit.util.Vector;
import org.crebs.skpackets.api.general.Vector2;
import org.crebs.skpackets.api.simple.FakeEquipmentManager;
import org.crebs.skpackets.api.util.ConversionUtil;
import org.skriptlang.skript.bukkit.bossbar.BossBarUtils;
import org.skriptlang.skript.bukkit.entity.EntityData;
import org.skriptlang.skript.bukkit.entity.EntityUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.crebs.skpackets.elements.general.field.PacketValueCodec.of;

final class PacketValueCodecs {
    private static final Map<Class<?>, PacketValueCodec<?, ?>> CODECS = codecs();

    private PacketValueCodecs() {}

    private static Map<Class<?>, PacketValueCodec<?, ?>> codecs() {
        List<PacketValueCodec<?, ?>> values = List.of(
                text(com.github.retrooper.packetevents.protocol.nbt.NBTCompound.class,
                        com.github.retrooper.packetevents.util.adventure.AdventureNbtUtil::toString,
                        value -> com.github.retrooper.packetevents.util.adventure.AdventureNbtUtil.fromString(value)
                                .castOrThrow(com.github.retrooper.packetevents.protocol.nbt.NBTCompound.class)),
                text(com.github.retrooper.packetevents.protocol.nbt.NBT.class,
                        com.github.retrooper.packetevents.util.adventure.AdventureNbtUtil::toString,
                        com.github.retrooper.packetevents.util.adventure.AdventureNbtUtil::fromString),
                text(com.google.gson.JsonObject.class, Object::toString,
                        value -> com.google.gson.JsonParser.parseString(value).getAsJsonObject()),
                text(java.time.Instant.class, java.time.Instant::toString, java.time.Instant::parse),
                text(java.security.PublicKey.class,
                        value -> java.util.Base64.getEncoder().encodeToString(value.getEncoded()),
                        value -> java.security.KeyFactory.getInstance("RSA").generatePublic(
                                new java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(value)))),
                registry(com.github.retrooper.packetevents.protocol.chat.Parsers.Parser.class,
                        com.github.retrooper.packetevents.protocol.chat.Parsers::getByName),
                registry(com.github.retrooper.packetevents.protocol.entity.data.EntityDataType.class,
                        com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.item.trimpattern.TrimPattern.class,
                        com.github.retrooper.packetevents.protocol.item.trimpattern.TrimPatterns::getByName),
                registry(com.github.retrooper.packetevents.protocol.component.ComponentType.class,
                        com.github.retrooper.packetevents.protocol.component.ComponentTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.debug.DebugSubscription.class,
                        key -> com.github.retrooper.packetevents.protocol.debug.DebugSubscriptions.getRegistry().getByName(key)),
                registry(com.github.retrooper.packetevents.protocol.particle.type.ParticleType.class,
                        com.github.retrooper.packetevents.protocol.particle.type.ParticleTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.recipe.RecipeSerializer.class,
                        com.github.retrooper.packetevents.protocol.recipe.RecipeSerializers::getByName),
                registry(com.github.retrooper.packetevents.protocol.world.dimension.DimensionType.class,
                        key -> com.github.retrooper.packetevents.protocol.world.dimension.DimensionTypes.getRegistry().getByName(key)),
                registry(com.github.retrooper.packetevents.protocol.dialog.Dialog.class,
                        key -> com.github.retrooper.packetevents.protocol.dialog.Dialogs.getRegistry().getByName(key)),
                registry(com.github.retrooper.packetevents.protocol.attribute.Attribute.class,
                        com.github.retrooper.packetevents.protocol.attribute.Attributes::getByName),
                registry(com.github.retrooper.packetevents.protocol.chat.ChatType.class,
                        com.github.retrooper.packetevents.protocol.chat.ChatTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.item.mapdecoration.MapDecorationType.class,
                        com.github.retrooper.packetevents.protocol.item.mapdecoration.MapDecorationTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.world.damagetype.DamageType.class,
                        com.github.retrooper.packetevents.protocol.world.damagetype.DamageTypes::getByName),
                registry(com.github.retrooper.packetevents.protocol.recipe.category.RecipeBookCategory.class,
                        key -> com.github.retrooper.packetevents.protocol.recipe.category.RecipeBookCategories.getRegistry().getByName(key)),
                registry(com.github.retrooper.packetevents.protocol.world.clock.WorldClock.class,
                        key -> com.github.retrooper.packetevents.protocol.world.clock.WorldClocks.getRegistry().getByName(key)),
                new PacketValueCodec<>(Vector2i.class, Vector2.class,
                        value -> new Vector2(value.getX(), value.getZ()),
                        (value, name) -> new Vector2i((int) PacketNumbers.convert(value.x(), int.class, name + " x"),
                                (int) PacketNumbers.convert(value.y(), int.class, name + " z"))),
                of(Vector3i.class, Vector.class,
                        value -> new Vector(value.getX(), value.getY(), value.getZ()), ConversionUtil::toPeVectorI),
                of(Vector3f.class, Vector.class,
                        value -> new Vector(value.getX(), value.getY(), value.getZ()), ConversionUtil::toPeVectorF),
                of(Vector3d.class, Vector.class,
                        value -> new Vector(value.getX(), value.getY(), value.getZ()),
                        value -> new Vector3d(value.getX(), value.getY(), value.getZ())),
                of(com.github.retrooper.packetevents.protocol.world.Location.class, org.bukkit.Location.class,
                        ConversionUtil::toBukkitLocation, ConversionUtil::toPeLocation),
                of(ItemStack.class, org.bukkit.inventory.ItemStack.class,
                        SpigotConversionUtil::toBukkitItemStack, SpigotConversionUtil::fromBukkitItemStack),
                of(WrappedBlockState.class, org.bukkit.block.data.BlockData.class,
                        SpigotConversionUtil::toBukkitBlockData, SpigotConversionUtil::fromBukkitBlockData),
                of(EquipmentSlot.class, org.bukkit.inventory.EquipmentSlot.class,
                        PacketValueCodecs::equipmentSlot, FakeEquipmentManager::packetSlot),
                of(GameMode.class, org.bukkit.GameMode.class,
                        SpigotConversionUtil::toBukkitGameMode, SpigotConversionUtil::fromBukkitGameMode),
                of(Difficulty.class, org.bukkit.Difficulty.class,
                        value -> org.bukkit.Difficulty.valueOf(value.name()), value -> Difficulty.valueOf(value.name())),
                of(BlockFace.class, Direction.class,
                        value -> new Direction(value == BlockFace.OTHER ? org.bukkit.block.BlockFace.SELF
                                : org.bukkit.block.BlockFace.valueOf(value.name()), 1),
                        value -> blockFace(value)),
                of(com.github.retrooper.packetevents.protocol.world.Direction.class, Direction.class,
                        value -> new Direction(org.bukkit.block.BlockFace.valueOf(value.name()), 1),
                        value -> com.github.retrooper.packetevents.protocol.world.Direction.valueOf(absoluteFace(value).name())),
                of(com.github.retrooper.packetevents.protocol.entity.type.EntityType.class, EntityData.class,
                        value -> EntityUtils.toSkriptEntityData(SpigotConversionUtil.toBukkitEntityType(value)),
                        value -> SpigotConversionUtil.fromBukkitEntityType(EntityUtils.toBukkitEntityType(value))),
                of(PotionType.class, org.bukkit.potion.PotionEffectType.class,
                        SpigotConversionUtil::toBukkitPotionEffectType, SpigotConversionUtil::fromBukkitPotionEffectType),
                new PacketValueCodec<>(com.github.retrooper.packetevents.protocol.item.type.ItemType.class, ItemType.class,
                        value -> new ItemType(SpigotConversionUtil.toBukkitItemMaterial(value)),
                        PacketValueCodecs::itemType),
                of(SoundCategory.class, org.bukkit.SoundCategory.class,
                        PacketValueCodecs::soundCategory, PacketValueCodecs::soundCategory),
                of(HumanoidArm.class, org.bukkit.inventory.MainHand.class,
                        SpigotConversionUtil::toBukkitHand, value -> HumanoidArm.valueOf(value.name())),
                of(EntityPose.class, org.bukkit.entity.Pose.class,
                        SpigotConversionUtil::toBukkitPose, SpigotConversionUtil::fromBukkitPose),
                of(ResourceLocation.class, NamespacedKey.class,
                        PacketValueCodecs::namespacedKey, value -> new ResourceLocation(value.toString())),
                of(BossBar.Color.class, Color.class,
                        value -> BossBarUtils.rgbFromBarColor(BarColor.valueOf(value.name())), PacketValueCodecs::bossBarColor),
                of(BossBar.Overlay.class, BarStyle.class,
                        value -> BarStyle.valueOf(value == BossBar.Overlay.PROGRESS ? "SOLID" : value.name().replace("NOTCHED_", "SEGMENTED_")),
                        value -> BossBar.Overlay.valueOf(value == BarStyle.SOLID ? "PROGRESS" : value.name().replace("SEGMENTED_", "NOTCHED_"))),
                of(WrapperPlayClientResourcePackStatus.Result.class, Status.class,
                        value -> Status.valueOf(value.name()), value -> WrapperPlayClientResourcePackStatus.Result.valueOf(value.name())),
                of(WrapperConfigClientResourcePackStatus.Result.class, Status.class,
                        value -> Status.valueOf(value.name()), value -> WrapperConfigClientResourcePackStatus.Result.valueOf(value.name())),
                of(TextColor.class, Color.class,
                        value -> ColorRGB.fromRGB(value.red(), value.green(), value.blue()), PacketValueCodecs::textColor),
                of(NamedTextColor.class, Color.class,
                        value -> ColorRGB.fromRGB(value.red(), value.green(), value.blue()), value -> NamedTextColor.nearestTo(textColor(value))),
                of(Component.class, Component.class, value -> value, value -> value),
                of(Sound.class, String.class, value -> value.getSoundId().toString(), PacketValueCodecs::sound)
        );
        Map<Class<?>, PacketValueCodec<?, ?>> result = new LinkedHashMap<>();
        for (var codec : values) result.put(codec.packetType(), codec);
        return java.util.Collections.unmodifiableMap(result);
    }

    static PacketValueCodec<?, ?> find(Class<?> type) {
        var exact = CODECS.get(type);
        if (exact != null) return exact;
        for (var codec : CODECS.values()) {
            if (codec.packetType().isAssignableFrom(type)) return codec;
        }
        return null;
    }

    private static NamespacedKey namespacedKey(ResourceLocation value) {
        NamespacedKey key = NamespacedKey.fromString(value.toString());
        if (key == null) throw new IllegalArgumentException("Invalid resource key: " + value);
        return key;
    }

    private static com.github.retrooper.packetevents.protocol.item.type.ItemType itemType(ItemType value, String name) {
        org.bukkit.inventory.ItemStack item = value.getRandom();
        if (item == null) throw new IllegalArgumentException("Packet field '" + name + "' needs a type that can produce an item");
        return SpigotConversionUtil.fromBukkitItemMaterial(item.getType());
    }

    @FunctionalInterface
    private interface TextParser<P> {
        P parse(String value) throws java.security.NoSuchAlgorithmException, java.security.spec.InvalidKeySpecException;
    }

    private static <P> PacketValueCodec<P, String> text(Class<P> type,
            java.util.function.Function<P, String> reader, TextParser<P> parser) {
        return new PacketValueCodec<>(type, String.class, reader, (value, name) -> {
            try {
                return parser.parse(value);
            } catch (java.security.NoSuchAlgorithmException exception) {
                throw new IllegalStateException("Missing RSA key factory", exception);
            } catch (java.security.spec.InvalidKeySpecException | RuntimeException exception) {
                throw invalidText(type, name, exception);
            }
        });
    }

    private static IllegalArgumentException invalidText(Class<?> type, String name, Exception exception) {
        return new IllegalArgumentException("Invalid " + PacketValueTypes.label(type)
                + " for packet field '" + name + "': " + exception.getMessage(), exception);
    }

    private static <P extends com.github.retrooper.packetevents.protocol.mapper.MappedEntity>
    PacketValueCodec<P, String> registry(Class<P> type, java.util.function.Function<String, P> lookup) {
        return new PacketValueCodec<>(type, String.class, value -> value.getName().toString(), (key, name) -> {
            P result = lookup.apply(key);
            if (result == null) throw new IllegalArgumentException("Unknown " + PacketValueTypes.label(type)
                    + " key for packet field '" + name + "': " + key);
            return result;
        });
    }

    private static org.bukkit.inventory.EquipmentSlot equipmentSlot(EquipmentSlot value) {
        return switch (value) {
            case MAIN_HAND -> org.bukkit.inventory.EquipmentSlot.HAND;
            case OFF_HAND -> org.bukkit.inventory.EquipmentSlot.OFF_HAND;
            case BOOTS -> org.bukkit.inventory.EquipmentSlot.FEET;
            case LEGGINGS -> org.bukkit.inventory.EquipmentSlot.LEGS;
            case CHEST_PLATE -> org.bukkit.inventory.EquipmentSlot.CHEST;
            case HELMET -> org.bukkit.inventory.EquipmentSlot.HEAD;
            case BODY -> org.bukkit.inventory.EquipmentSlot.BODY;
            case SADDLE -> org.bukkit.inventory.EquipmentSlot.SADDLE;
        };
    }

    private static org.bukkit.SoundCategory soundCategory(SoundCategory value) {
        return org.bukkit.SoundCategory.valueOf(switch (value) {
            case RECORD -> "RECORDS";
            case BLOCK -> "BLOCKS";
            case PLAYER -> "PLAYERS";
            default -> value.name();
        });
    }

    private static SoundCategory soundCategory(org.bukkit.SoundCategory value) {
        return SoundCategory.valueOf(switch (value) {
            case RECORDS -> "RECORD";
            case BLOCKS -> "BLOCK";
            case PLAYERS -> "PLAYER";
            default -> value.name();
        });
    }

    private static org.bukkit.block.BlockFace absoluteFace(Direction value) {
        if (value.isRelative()) throw new IllegalArgumentException("Use an absolute direction like north or up");
        Vector vector = value.getDirection();
        if (vector.lengthSquared() == 0) throw new IllegalArgumentException("Packet direction can't be zero");
        return Direction.toNearestCartesianBlockFace(vector);
    }

    private static BlockFace blockFace(Direction value) {
        if (!value.isRelative() && value.getDirection().lengthSquared() == 0) return BlockFace.OTHER;
        return BlockFace.valueOf(absoluteFace(value).name());
    }

    private static BossBar.Color bossBarColor(Color value) {
        BarColor nearest = BossBarUtils.nearest(value);
        return BossBar.Color.valueOf(nearest == null ? "WHITE" : nearest.name());
    }

    private static TextColor textColor(Color value) {
        return TextColor.color(value.getRed(), value.getGreen(), value.getBlue());
    }

    private static Sound sound(String value) {
        if (NamespacedKey.fromString(value) == null) throw new IllegalArgumentException("Invalid sound key: " + value);
        return Sounds.getByNameOrCreate(value);
    }
}
