package net.pistonmaster.stackanvil.replay.fabric;

import com.viaversion.viaversion.libs.gson.Gson;
import com.viaversion.viaversion.api.Via;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.EntityTracker;
import java.nio.file.Files;
import java.nio.file.Path;
import net.pistonmaster.stackanvil.replay.PrivateFiles;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Private, bounded scene observations. Never changes player, camera, or world state. */
final class ReplaySceneDiagnostics {
    private static final long started = System.nanoTime();
    private static long previous;

    private ReplaySceneDiagnostics() { }

    static void sample(Object minecraft, Object player, Path directory, boolean identityMatches) {
        long now = System.nanoTime();
        if (now - previous < 1_000_000_000L || now - started > 360_000_000_000L) return;
        previous = now;
        try {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("capturedAtUtc", java.time.Instant.now().toString());
            state.put("elapsedSeconds", (now - started) / 1_000_000_000D);
            state.put("identityMatches", identityMatches);
            state.put("playerPresent", player != null);
            Object screen = call(minecraft.getClass().getField("gui").get(minecraft), "screen");
            state.put("screen", screen == null ? null : screen.getClass().getName());
            Object options = minecraft.getClass().getField("options").get(minecraft);
            state.put("cameraType", call(options, "getCameraType").toString());
            state.put("gamma", call(call(options, "gamma"), "get"));
            Object renderer = minecraft.getClass().getField("gameRenderer").get(minecraft);
            Object camera = call(renderer, "mainCamera");
            state.put("cameraInitialized", call(camera, "isInitialized"));
            state.put("cameraDetached", call(camera, "isDetached"));
            state.put("cameraPosition", vector(call(camera, "position")));
            state.put("cameraRotation", List.of(call(camera, "xRot"), call(camera, "yRot")));
            Object listener = call(call(minecraft, "getSoundManager"), "getListenerTransform");
            state.put("listenerPosition", vector(call(listener, "position")));
            state.put("listenerForward", vector(call(listener, "forward")));
            state.put("listenerUp", vector(call(listener, "up")));
            state.put("cameraUsesLocalPlayer", call(minecraft, "getCameraEntity") == player);
            if (player != null) {
                state.put("playerPosition", List.of(call(player, "getX"), call(player, "getY"), call(player, "getZ")));
                state.put("playerEyeHeight", call(player, "getEyeHeight"));
                state.put("playerMotion", vector(call(player, "getDeltaMovement")));
                state.put("onGround", call(player, "onGround"));
                state.put("invisible", call(player, "isInvisible"));
                state.put("spectator", call(player, "isSpectator"));
                state.put("rotation", List.of(call(player, "getYRot"), call(player, "getXRot")));
                Object world = minecraft.getClass().getField("level").get(minecraft);
                if (world != null) {
                    state.put("overworldClockTime", call(world, "getOverworldClockTime"));
                    state.put("defaultClockTime", call(world, "getDefaultClockTime"));
                    state.put("skyDarken", call(world, "getSkyDarken"));
                    state.put("rainLevel", world.getClass().getMethod("getRainLevel", float.class).invoke(world, 0F));
                    int x = (int) Math.floor(((Number) call(player, "getX")).doubleValue()) >> 4;
                    int z = (int) Math.floor(((Number) call(player, "getZ")).doubleValue()) >> 4;
                    nearbyChunks(world, x, z, state);
                    Object position = call(player, "blockPosition");
                    Class<?> blockPosition = Class.forName("net.minecraft.core.BlockPos");
                    Class<?> lightLayer = Class.forName("net.minecraft.world.level.LightLayer");
                    for (String layer : List.of("SKY", "BLOCK")) {
                        Object value = lightLayer.getField(layer).get(null);
                        state.put(layer.toLowerCase(java.util.Locale.ROOT) + "LightAtPlayer",
                                world.getClass().getMethod("getBrightness", lightLayer, blockPosition).invoke(world, value, position));
                    }
                    Object probe = call(camera, "attributeProbe");
                    Class<?> attribute = Class.forName("net.minecraft.world.attribute.EnvironmentAttribute");
                    Object skyFactor = Class.forName("net.minecraft.world.attribute.EnvironmentAttributes").getField("SKY_LIGHT_FACTOR").get(null);
                    state.put("skyLightFactor", probe.getClass().getMethod("getValue", attribute, float.class).invoke(probe, skyFactor, 0F));
                    Map<String, Object> colors = new LinkedHashMap<>();
                    Class<?> attributes = Class.forName("net.minecraft.world.attribute.EnvironmentAttributes");
                    for (String name : List.of("SKY_COLOR", "FOG_COLOR", "CLOUD_COLOR", "SUNRISE_SUNSET_COLOR")) {
                        Object value = probe.getClass().getMethod("getValue", attribute, float.class)
                                .invoke(probe, attributes.getField(name).get(null), 0F);
                        colors.put(name, new Gson().toJsonTree(value));
                    }
                    state.put("environmentColors", colors);
                    nativeLightmap(renderer, state);
                    Object foot = world.getClass().getMethod("getBlockState", blockPosition).invoke(world, position);
                    Object below = world.getClass().getMethod("getBlockState", blockPosition).invoke(world, call(position, "below"));
                    state.put("footIsAir", call(foot, "isAir"));
                    state.put("belowIsAir", call(below, "isAir"));
                    state.put("footBlockState", foot.toString());
                    state.put("belowBlockState", below.toString());
                    Object above = call(position, "above");
                    state.put("headBlockState", world.getClass().getMethod("getBlockState", blockPosition).invoke(world, above).toString());
                    nativeBlocks(position, state);
                    nativePalette(state);
                    int entities = 0;
                    for (Object ignored : (Iterable<?>) call(world, "entitiesForRendering")) entities++;
                    state.put("loadedEntities", entities);
                }
            }
            Path file = directory.resolve("camera-audit.jsonl");
            PrivateFiles.append(file, (new Gson().toJson(state) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            TerrainLightAudit.sample(minecraft, directory);
        } catch (ReflectiveOperationException | java.io.IOException error) {
            throw new IllegalStateException("Could not observe private replay scene", error);
        }
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getMethod(name).invoke(target);
    }

    private static void nearbyChunks(Object world, int x, int z, Map<String, Object> state) throws ReflectiveOperationException {
        Object source = call(world, "getChunkSource");
        Class<?> status = Class.forName("net.minecraft.world.level.chunk.status.ChunkStatus");
        Object full = status.getField("FULL").get(null);
        var lookup = source.getClass().getMethod("getChunk", int.class, int.class, status, boolean.class);
        var sections = lookup.getReturnType().getMethod("getSections");
        var onlyAir = sections.getReturnType().getComponentType().getMethod("hasOnlyAir");
        int loaded = 0;
        int nonAir = 0;
        for (int column = x - 4; column <= x + 4; column++) {
            for (int row = z - 4; row <= z + 4; row++) {
                // A missing column must stay absent. Never request it or accept a fallback chunk.
                Object chunk = lookup.invoke(source, column, row, full, false);
                if (column == x && row == z) state.put("playerChunkLoaded", chunk != null);
                if (chunk == null) continue;
                loaded++;
                for (Object section : (Object[]) sections.invoke(chunk)) {
                    if (!(boolean) onlyAir.invoke(section)) {
                        nonAir++;
                        break;
                    }
                }
            }
        }
        state.put("loadedChunks9x9", loaded);
        state.put("nonAirChunks9x9", nonAir);
    }

    private static void nativeBlocks(Object position, Map<String, Object> state) throws ReflectiveOperationException {
        Class<?> blocks;
        try {
            blocks = Class.forName("com.viaversion.viafabricplus.bedrock.appearance.BedrockNativeBlocks");
        } catch (ClassNotFoundException ignored) {
            return;
        }
        int x = ((Number) call(position, "getX")).intValue();
        int y = ((Number) call(position, "getY")).intValue();
        int z = ((Number) call(position, "getZ")).intValue();
        var lookup = blocks.getMethod("state", int.class, int.class, int.class, int.class);
        state.put("nativeFootPrimary", String.valueOf(lookup.invoke(null, x, y, z, 0)));
        state.put("nativeFootSecondary", String.valueOf(lookup.invoke(null, x, y, z, 1)));
        state.put("nativeHeadPrimary", String.valueOf(lookup.invoke(null, x, y + 1, z, 0)));
    }

    private static void nativePalette(Map<String, Object> state) {
        for (var connection : Via.getManager().getConnectionManager().getConnections()) {
            if (!connection.getChannel().isActive()
                    || !connection.getProtocolInfo().getPipeline().contains(BedrockProtocol.class)) continue;
            BlockStateRewriter blocks = connection.get(BlockStateRewriter.class);
            if (blocks == null) continue;
            var tracker = connection.get(EntityTracker.class);
            var player = tracker == null ? null : tracker.getClientPlayer();
            if (player != null) {
                String feature = player.currentStructureFeature();
                if (feature.length() <= 256) state.put("currentStructureFeature", feature);
            }
            state.put("nativeAirRuntimeId", blocks.bedrockId(BedrockBlockState.AIR));
            state.put("nativeVanillaPaletteSize", BedrockProtocol.MAPPINGS.getBedrockBlockStates().size());
            state.put("coreCodeSource", BedrockProtocol.class.getProtectionDomain().getCodeSource().getLocation().toString());
            state.put("corePaletteResource", String.valueOf(BedrockProtocol.class.getResource("/assets/viabedrock/data/bedrock/block_palette.nbt")));
            break;
        }
    }

    private static void nativeLightmap(Object renderer, Map<String, Object> state) throws ReflectiveOperationException {
        Class<?> bridge;
        try {
            bridge = Class.forName("com.viaversion.viafabricplus.bedrock.injection.access.IBedrockLightmapState");
        } catch (ClassNotFoundException ignored) {
            state.put("nativeLightmap", false);
            return;
        }
        Object frame = call(renderer, "gameRenderState");
        Object lightmap = frame.getClass().getField("lightmapRenderState").get(frame);
        Object parameters = bridge.getMethod("viaFabricPlusBedrock$lightmap").invoke(lightmap);
        state.put("nativeLightmap", parameters != null);
        if (parameters == null) return;
        state.put("nativeSkyLightFactor", call(parameters, "skyFactor"));
        state.put("nativeGammaFactor", call(parameters, "gammaFactor"));
        state.put("nativeDarknessPulse", call(parameters, "darknessPulse"));
        state.put("nativeNightVision", call(parameters, "nightVision"));
        state.put("nativeSunriseColor", new Gson().toJsonTree(call(parameters, "skyColor")));
    }

    private static List<Object> vector(Object vector) throws ReflectiveOperationException {
        return List.of(vector.getClass().getField("x").get(vector), vector.getClass().getField("y").get(vector), vector.getClass().getField("z").get(vector));
    }
}
