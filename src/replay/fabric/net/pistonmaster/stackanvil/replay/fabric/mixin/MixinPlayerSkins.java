package net.pistonmaster.stackanvil.replay.fabric.mixin;

import net.pistonmaster.stackanvil.replay.fabric.RenderAudit;
import java.util.UUID;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.viaversion.viafabricplus.bedrock.render.BedrockPlayerSkins", remap = false)
public abstract class MixinPlayerSkins {
    // Both calls run on the Minecraft thread. A preview uses a private UUID, never a roster entry.
    @Unique private static UUID stackanvil$preview;

    @ModifyArg(method = "preview", index = 0, at = @At(value = "INVOKE",
            target = "Lcom/viaversion/viafabricplus/bedrock/render/BedrockPlayerSkins;install(Ljava/util/UUID;Lnet/raphimc/viabedrock/protocol/model/SkinData;)Lnet/minecraft/world/entity/player/PlayerSkin;"))
    private static UUID markPreview(UUID uuid) {
        stackanvil$preview = uuid;
        return uuid;
    }

    @Inject(method = "install", at = @At("RETURN"))
    private static void installed(UUID uuid, SkinData skin, CallbackInfoReturnable<?> result) {
        if (uuid == stackanvil$preview) {
            stackanvil$preview = null;
            return;
        }
        RenderAudit.skin(uuid, skin, result.getReturnValue() != null);
    }

    @Inject(method = "renderer(Ljava/util/UUID;)Lnet/minecraft/client/renderer/entity/player/AvatarRenderer;", at = @At("RETURN"))
    private static void selected(UUID uuid, CallbackInfoReturnable<?> result) {
        if (result.getReturnValue() != null) RenderAudit.playerRenderer();
    }
}
