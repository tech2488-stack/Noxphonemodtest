package dev.phonemod.phone.apps;

import dev.phonemod.phone.Phone;
import dev.phonemod.phone.net.Roles;
import dev.phonemod.phone.ui.G;
import net.minecraft.util.Util;
import java.net.URI;

public final class DiscordApp extends BaseApp {
    public DiscordApp() { super("discord", "Discord"); }

    @Override public boolean lightStatusBar() { return true; }
    @Override public int splashColor() { return 0xff5865f2; }
    static String code(String link) {
        if (link == null) return null;
        String s = link.trim();
        if (s.isEmpty()) return null;
        s = s.replaceFirst("^https?://", "").replaceFirst("^(www\\.)?", "");
        for (String pre : new String[]{"discord.gg/", "discord.com/invite/", "discordapp.com/invite/"})
            if (s.startsWith(pre)) s = s.substring(pre.length());
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s.matches("[A-Za-z0-9-]{2,40}") ? s : null;
    }

    static String url(String link) {
        String c = code(link);
        return c == null ? null : "https://discord.gg/" + c;
    }

    @Override
    protected void draw(G g, int mx, int my, float pt) {
        g.fill(0, 0, G.W, G.H, 0xff313338);
        int cx = G.W / 2, y = G.H / 2 - 66;
        g.image(icon(), cx - 18, y, 36, 36, 128, 128);
        g.center("Discord", cx, y + 44, -1, 1.2F);
        if (dev.phonemod.phone.data.Settings.get().offlineMode) {
            g.center("Local only", cx, y + 70, 0xffb5bac1, 0.7F);
            return;
        }
        String link = url(Roles.discord);
        if (link == null) {
            g.center("No relay invite available", cx, y + 70, 0xffb5bac1, 0.7F);
            return;
        }
        g.center(g.ellipsize(link.substring(8), G.W - 20, 0.65F), cx, y + 68, -1, 0.65F);
        button(g, "Open invite", 24, y + 88, G.W - 48, 22, splashColor(), -1, () -> {
            if (dev.phonemod.phone.data.Settings.get().offlineMode || !link.equals(url(Roles.discord))) return;
            //? if >=26.2 {
            /*try { dev.phonemod.phone.OsOpen.uri(URI.create(link)); }
            *///?} else {
            try { Util.getPlatform().openUri(URI.create(link)); }
            //?}
            catch (RuntimeException e) { Phone.get().notify("Discord", "Could not open invite", null, "discord", null); }
        });
    }
}
