package rich.mixin;

import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.Source;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import rich.util.sounds.MeteredStream;

@Mixin(Source.class)
public abstract class MusicSourceMixin {
    @Shadow @Final private int pointer;
    @Shadow private AudioStream stream;
    @Shadow public abstract void pause();
    @Shadow public abstract void resume();
    @Shadow public abstract boolean isPlaying();

    @Inject(method = "removeProcessedBuffers", at = @At("RETURN"))
    private void aegis$unqueue(CallbackInfoReturnable<Integer> cir) {
        if (stream instanceof MeteredStream music) music.processed(cir.getReturnValueI());
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void aegis$musicCursor(CallbackInfo ci) {
        if (!(stream instanceof MeteredStream music)) return;
        if (music.session.paused && isPlaying()) {
            pause();
            music.held = true;
        } else if (music.held && !music.session.paused) {
            music.held = false;
            resume();
        }
        music.sync(AL10.alGetSourcei(pointer, AL11.AL_SAMPLE_OFFSET), isPlaying());
    }
}
