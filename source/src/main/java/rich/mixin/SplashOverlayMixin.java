package rich.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rich.Initialization;

// Leave vanilla rendering untouched. Only prepare shaders after the resources load.
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {
    @Shadow @Final private ResourceReload reload;
    @Unique private boolean aegisWarmed;

    @Inject(method = "render", at = @At("HEAD"))
    private void onRender(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (aegisWarmed || !reload.isComplete()) return;
        Initialization initialization = Initialization.getInstance();
        if (initialization != null && initialization.getManager() != null
                && initialization.getManager().getRenderCore() != null) {
            aegisWarmed = true;
            initialization.getManager().getRenderCore().warmup();
        }
    }
}
