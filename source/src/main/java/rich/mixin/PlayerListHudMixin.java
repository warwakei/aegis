package rich.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rich.util.PlayerPrefixUtils;
import rich.util.PlayerPresence;

import java.util.*;

@Mixin(PlayerListHud.class)
public class PlayerListHudMixin {

    @Inject(method = "collectPlayerEntries", at = @At("RETURN"), cancellable = true)
    private void addVanishedEntries(CallbackInfoReturnable<List<PlayerListEntry>> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        List<PlayerListEntry> originalList = new ArrayList<>(cir.getReturnValue());
        List<PlayerListEntry> vanishedList = new ArrayList<>();

        for (var vanished : PlayerPresence.vanished(client, PlayerPresence.online(client))) {
            String name = vanished.name();
            Team team = vanished.team();

            MutableText displayName = Text.empty()
                    .append(Text.literal("[").formatted(Formatting.GRAY))
                    .append(Text.literal("V").formatted(Formatting.RED))
                    .append(Text.literal("] ").formatted(Formatting.GRAY))
                    .append(team.getPrefix())
                    .append(Text.literal(name).formatted(Formatting.GRAY));

            GameProfile fakeProfile = new GameProfile(UUID.randomUUID(), name);
            PlayerListEntry fake = new PlayerListEntry(fakeProfile, client.isInSingleplayer());
            fake.setDisplayName(displayName);
            fake.setListOrder(Integer.MIN_VALUE);
            vanishedList.add(fake);
        }

        // пихаем префиксы игрокам
        for (PlayerListEntry entry : originalList) {
            String playerName = entry.getProfile().name();
            if (PlayerPrefixUtils.hasPrefix(playerName)) {
                MutableText displayName = PlayerPrefixUtils.getFullNameWithPrefix(playerName);
                entry.setDisplayName(displayName);
            }
        }

        List<PlayerListEntry> finalList = new ArrayList<>();
        finalList.addAll(vanishedList);
        finalList.addAll(originalList);

        cir.setReturnValue(finalList);
    }
}
