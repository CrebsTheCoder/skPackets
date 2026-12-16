package org.crebs.skpackets.elements.general.field;

import com.google.common.primitives.Primitives;

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Locale;

final class PacketReflection {
    private PacketReflection() {}

    static String fieldName(String name) {
        return name.replaceAll("([A-Z]{2,})s$", "$1S").replaceAll("([A-Z]+)([A-Z][a-z])", "$1 $2")
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
    }

    static String normalized(String name) {
        return name.replace("_", "").replace(" ", "").toLowerCase(Locale.ROOT);
    }

    static String property(Class<?> wrapper, String parameter) {
        return switch (wrapper.getSimpleName() + ":" + parameter) {
            case "WrapperLoginClientEncryptionResponse:keyBytes" -> "clientKeyBytes";
            case "WrapperLoginClientEncryptionResponse:signatureBytes" -> "signature";
            case "WrapperPlayClientAnimation:interactionHand", "WrapperPlayClientPlayerBlockPlacement:interactionHand" -> "hand";
            case "WrapperPlayClientGenerateStructure:keepJigsaws" -> "keepingJigsaws";
            case "WrapperPlayClientPlayerAbilities:godMode", "WrapperPlayServerPlayerAbilities:godMode" -> "inGodMode";
            case "WrapperPlayClientPlayerAbilities:creativeMode", "WrapperPlayServerPlayerAbilities:creativeMode" -> "inCreativeMode";
            case "WrapperPlayClientSettings:visibility" -> "chatVisibility";
            case "WrapperPlayClientSettings:hand" -> "mainHand";
            case "WrapperPlayClientSettings:allowServerListings", "WrapperConfigClientSettings:allowServerListings" -> "serverListingAllowed";
            case "WrapperPlayClientSpectate:uuid" -> "targetUUID";
            case "WrapperPlayServerBlockChange:state" -> "blockState";
            case "WrapperPlayServerOpenSignEditor:isFrontText", "WrapperPlayClientUpdateSign:isFrontText" -> "frontText";
            case "WrapperPlayServerBlockAction:actionParam" -> "actionData";
            case "WrapperPlayServerBlockEntityData:type" -> "blockEntityType";
            case "WrapperPlayServerParticle:maxSpeed" -> "maxSpeedVec";
            case "WrapperPlayServerCloseWindow:id" -> "windowId";
            case "WrapperPlayServerEntityEffect:amplifier" -> "effectAmplifier";
            case "WrapperPlayServerEntityEffect:duration" -> "effectDurationTicks";
            case "WrapperPlayServerExplosion:smallParticle" -> "smallExplosionParticles";
            case "WrapperPlayServerExplosion:playerMotion" -> "knockback";
            case "WrapperPlayServerJoinGame:enableRespawnScreen" -> "respawnScreenEnabled";
            case "WrapperPlayServerMultiBlockChange:blockData" -> "blocks";
            case "WrapperPlayServerPlayerInfo:playerData" -> "playerDataList";
            case "WrapperPlayServerPlayerPositionAndLook:flags" -> "relativeMask";
            case "WrapperPlayServerTimeUpdate:gameTime" -> "worldAge";
            case "WrapperPlayServerWindowProperty:windowId" -> "containerId";
            default -> parameter;
        };
    }

    static Method getter(List<Method> methods, String name, Type expectedType) {
        Class<?> expected = PacketArguments.expressionType(expectedType);
        String property = normalized(name);
        for (Method method : methods) {
            if (method.getParameterCount() != 0) continue;
            String methodName = method.getName();
            int prefixLength;
            if (methodName.startsWith("get") || methodName.startsWith("has")) {
                prefixLength = 3;
            } else if (methodName.startsWith("is")) {
                prefixLength = 2;
            } else {
                continue;
            }
            if ((normalized(methodName.substring(prefixLength)).equals(property)
                    || normalized(methodName).equals(property))
                    && PacketArguments.expressionType(method.getGenericReturnType()) == expected) {
                return method;
            }
        }
        return null;
    }

    static Method setter(List<Method> methods, String name, Class<?> parameter) {
        String property = normalized(name);
        Class<?> expected = Primitives.wrap(parameter);
        for (Method method : methods) {
            if (method.getParameterCount() == 1 && method.getName().startsWith("set")
                    && normalized(method.getName().substring(3)).equals(property)
                    && Primitives.wrap(method.getParameterTypes()[0]) == expected) {
                return method;
            }
        }
        return null;
    }

}
