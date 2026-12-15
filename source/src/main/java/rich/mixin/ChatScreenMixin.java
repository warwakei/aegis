package rich.mixin;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rich.Initialization;
import rich.client.draggables.Drag;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    protected ChatScreenMixin(Text title) {
        super(title);
    }

    // Vanilla normalizes whitespace before sendChatMessage. Capture the literal
    // arguments from the edit field first, including leading and trailing spaces.
    @Inject(method = "sendMessage", at = @At("HEAD"), cancellable = true)
    private void aegisSet(String input, boolean history, CallbackInfo ci) {
        var manager = rich.command.CommandManager.getInstance();
        if (manager == null) return;
        String line = input.stripLeading();
        if (!line.startsWith(manager.getPrefix())) return;
        String raw = line.substring(manager.getPrefix().length()).stripLeading();
        if (!raw.split("\\s+", 2)[0].equalsIgnoreCase("set")) return;
        ci.cancel();
        if (history) client.inGameHud.getChatHud().addToMessageHistory(input);
        manager.execute(raw);
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method = "sendMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/network/ClientPlayNetworkHandler;sendChatMessage(Ljava/lang/String;)V"))
    private void aegisDecorate(net.minecraft.client.network.ClientPlayNetworkHandler handler, String message) {
        var manager = rich.command.CommandManager.getInstance();
        if (manager == null || message.startsWith(manager.getPrefix())) {
            handler.sendChatMessage(message);
            return;
        }
        String decorated = rich.command.SetOptions.start + message + rich.command.SetOptions.end;
        if (decorated.length() > 256 || decorated.startsWith(manager.getPrefix())) {
            rich.util.string.chat.ChatMessage.brandmessage("Сообщение не отправлено. Проверь длину и префикс чата.");
            return;
        }
        handler.sendChatMessage(decorated);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        double mouseX = Drag.coordinate(click.x());
        double mouseY = Drag.coordinate(click.y());
        int button = click.button();

        if (Initialization.getInstance() != null && Initialization.getInstance().getManager() != null
                && Initialization.getInstance().getManager().getHudManager() != null) {
            if (Initialization.getInstance().getManager().getHudManager().mouseClicked(mouseX, mouseY, button)) {
                cir.setReturnValue(true);
                return;
            }
        }

        Drag.onMouseClick(click);
        if (Drag.isDragging()) {
            cir.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseReleased(Click click) {
        Drag.onMouseRelease(click);

        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public void removed() {
        Drag.resetDragging();
        super.removed();
    }

    @Override
    public void close() {
        Drag.resetDragging();
        super.close();
    }
}