package rich.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MusicTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rich.command.impl.VibeCommand;

@Mixin(MusicTracker.class)
public abstract class MusicTrackerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void aegis$pauseBackgroundMusic(CallbackInfo ci) {
        if (VibeCommand.suppressBackgroundMusic(MinecraftClient.getInstance())) {
            ci.cancel();
        }
    }
}
