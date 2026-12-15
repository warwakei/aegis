package rich.modules.impl.misc;

import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import rich.events.api.EventHandler;
import rich.events.impl.PacketEvent;
import rich.events.impl.TickEvent;
import rich.modules.module.ModuleStructure;
import rich.modules.module.category.ModuleCategory;
import rich.modules.module.setting.implement.*;
import rich.util.Instance;
import rich.util.string.chat.ChatMessage;

public final class AutoPay extends ModuleStructure {
    private final TextSetting nick = new TextSetting("Получатель", "Ник игрока").setText("").setMax(16);
    private final SliderSettings minutes = new SliderSettings("Интервал (мин)", "Время до следующего платежа").range(1, 180).setValue(30);
    private enum Stage { IDLE, WAIT, BALANCE, CONFIRM }
    private Stage stage = Stage.IDLE;
    private long deadline, amount;
    private String recipient = "";
    private int interval;
    private Object connection;

    public AutoPay() {
        super("AutoPay", "Перевод всего баланса игроку по таймеру", ModuleCategory.JENRO);
        settings(nick, minutes);
    }

    @Override public void deactivate() { reset(); }
    private void reset() {
        stage = Stage.IDLE;
        connection = null;
        amount = 0;
    }

    @EventHandler public void tick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.isInSingleplayer() || !mc.player.isAlive()
                || Instance.get(FunnyGameMoneyFarm.class).isState()) {
            reset();
            return;
        }
        String name = nick.getText() == null ? "" : nick.getText().strip();
        if (!name.matches("[a-zA-Z0-9_]{3,16}") || name.equalsIgnoreCase(mc.player.getName().getString())) {
            reset();
            return;
        }
        long now = System.nanoTime();
        if (stage == Stage.IDLE || connection != mc.player.networkHandler || !name.equals(recipient)
                || interval != minutes.getInt()) {
            connection = mc.player.networkHandler;
            recipient = name;
            interval = Math.clamp(minutes.getInt(), 1, 180);
            deadline = now + interval * 60_000_000_000L;
            stage = Stage.WAIT;
            ChatMessage.brandmessage("AutoPay: весь баланс → " + name + " через " + interval + " мин.");
            return;
        }
        if (now < deadline) return;
        switch (stage) {
            case WAIT -> {
                stage = Stage.BALANCE;
                deadline = now + 5_000_000_000L;
                mc.player.networkHandler.sendChatCommand("balance");
            }
            case BALANCE -> reset();
            case CONFIRM -> {
                if (now - deadline < 2_000_000_000L) {
                    send();
                    ChatMessage.brandmessage("AutoPay: отправлено подтверждение " + amount + "$ → " + recipient);
                }
                reset();
            }
            default -> {}
        }
    }

    private void send() {
        mc.player.networkHandler.sendChatMessage("pay " + recipient + " " + amount);
    }

    @EventHandler public void packet(PacketEvent event) {
        if (event.getType() != PacketEvent.Type.RECEIVE || !(event.getPacket() instanceof GameMessageS2CPacket msg)
                || msg.overlay()) return;
        long value = BalanceMessage.parse(msg.content().getString());
        if (value <= 0) return;
        mc.execute(() -> {
            if (!isState() || stage != Stage.BALANCE || mc.player == null || connection != mc.player.networkHandler
                    || System.nanoTime() >= deadline || !recipient.equals(nick.getText().strip())
                    || interval != minutes.getInt() || Instance.get(FunnyGameMoneyFarm.class).isState()) return;
            stage = Stage.CONFIRM;
            deadline = System.nanoTime() + 200_000_000L;
            amount = value;
            send();
        });
    }
}
