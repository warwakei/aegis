package rich.mixin;

import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.client.sound.SoundLoader;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rich.command.impl.VibeCommand;
import rich.util.sounds.MeteredStream;
import rich.util.sounds.MusicSession;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

@Mixin(SoundLoader.class)
public abstract class VibeSoundLoaderMixin {
    @Inject(method = "loadStreamed", at = @At("HEAD"), cancellable = true)
    private void aegis$loadLocalMusic(Identifier id, boolean repeat,
            CallbackInfoReturnable<CompletableFuture<AudioStream>> callback) {
        Path file = VibeCommand.localFile(id);
        if (file == null) return;
        var song = VibeCommand.starting(id);
        callback.setReturnValue(CompletableFuture.supplyAsync(() -> {
            try {
                AudioStream stream = file.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".ogg")
                        ? new OggAudioStream(Files.newInputStream(file))
                        : new rich.util.sounds.LocalAudioStream(file);
                return song == null ? stream : new MeteredStream(stream, song);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.getIoWorkerExecutor()));
    }

    @Inject(method = "loadStreamed", at = @At("RETURN"), cancellable = true)
    private void aegis$observeMusic(Identifier id, boolean repeat,
            CallbackInfoReturnable<CompletableFuture<AudioStream>> callback) {
        if (id.getNamespace().equals("aegisvibe")) return;
        var manual = VibeCommand.starting(id);
        String path = id.getPath();
        if (manual == null && !path.startsWith("sounds/music/")) return;
        String name = path.substring(path.lastIndexOf('/') + 1).replace(".ogg", "");
        var song = manual != null ? manual : new MusicSession(id, name, false);
        callback.setReturnValue(callback.getReturnValue().thenApply(stream -> new MeteredStream(stream, song)));
    }
}
