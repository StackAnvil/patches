package net.pistonmaster.stackanvil.replay.fabric.mixin;

import io.netty.channel.ChannelFutureListener;
import net.pistonmaster.stackanvil.replay.fabric.JoinTimeline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Times the first Java packet of each type in both directions. Observes only. */
@Mixin(targets = "net.minecraft.network.Connection", remap = false)
public abstract class MixinJoinPackets {
    @Inject(method = "genericsFtw", at = @At("HEAD"))
    private static void received(@Coerce Object packet, @Coerce Object listener, CallbackInfo callback) {
        JoinTimeline.javaPacket("javaReceived", packet);
    }

    @Inject(method = "doSendPacket", at = @At("HEAD"))
    private void sent(@Coerce Object packet, ChannelFutureListener listener, boolean flush, CallbackInfo callback) {
        JoinTimeline.javaPacket("javaSent", packet);
    }
}
