package rich.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.Team;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class PlayerPresence {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private PlayerPresence() {}

    public record Vanished(String name, Team team) {}

    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public static Set<String> online(MinecraftClient client) {
        Set<String> names = new HashSet<>();
        if (client.getNetworkHandler() != null) {
            for (var entry : client.getNetworkHandler().getPlayerList()) {
                if (entry.getProfile() != null) names.add(key(entry.getProfile().name()));
            }
        }
        return names;
    }

    public static List<Vanished> vanished(MinecraftClient client, Set<String> online) {
        List<Vanished> result = new ArrayList<>();
        if (client.world == null) return result;
        List<Team> teams = new ArrayList<>(client.world.getScoreboard().getTeams());
        teams.sort(Comparator.comparing(Team::getName));
        for (Team team : teams) {
            if (team.getPlayerList().size() != 1) continue;
            String name = team.getPlayerList().iterator().next();
            if (validName(name) && !online.contains(key(name))) result.add(new Vanished(name, team));
        }
        return result;
    }
}
