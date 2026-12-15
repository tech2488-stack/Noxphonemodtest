package dev.phonemod.phone.web;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;

/**
 * A real web browser for the Videos app, from the Rinku mod (Chromium in Minecraft) when it's
 * installed. Without Rinku, {@link #engine()} is null and the app explains what to install.
 */
public final class Web {
    /** what the Videos app needs from a browser */
    public interface Engine {
        boolean ready();
        boolean open();
        void load(String url);
        void resize(int width, int height);
        Identifier texture();
        int width();
        int height();
        String url();
        boolean loading();
        boolean canGoBack();
        void back();
        void reload();
        void js(String code);
        void mouseMove(int x, int y);
        void mousePress(int x, int y, int button);
        void mouseRelease(int x, int y, int button);
        void wheel(int x, int y, double amount);
        void key(int key, int modifiers);
        void type(char c);
        void close();
        /** once per game tick while browsing (finishes setting up a new browser) */
        void tick();
    }

    public static final String MOD_ID = "rinku";
    public static final String DOWNLOAD = "https://modrinth.com/mod/rinku";

    private static Engine engine;
    private static boolean tried;

    private Web() {}

    public static boolean installed() {
        FabricLoader fl = FabricLoader.getInstance();
        return fl.isModLoaded(MOD_ID) || fl.isModLoaded("mcef");
    }

    /** the browser, or null when Rinku isn't installed (or failed to start) */
    public static void closeExisting() {
        if (engine != null) engine.close();
        YouTubeAdBlock.reset();
    }

    public static Engine engine() {
        if (dev.phonemod.phone.data.Settings.get().offlineMode) return null;
        if (!tried) {
            tried = true;
            if (installed()) {
                try {
                    engine = FabricLoader.getInstance().isModLoaded(MOD_ID)
                        ? new ChromiumBridge("de.keksuccino.rinku.Rinku", "de.keksuccino.rinku.RinkuBrowser")
                        : new ChromiumBridge("com.cinemamod.mcef.MCEF", "com.cinemamod.mcef.MCEFBrowser");
                } catch (Throwable t) {
                    System.err.println("[phone] couldn't start the browser: " + t);
                }
            }
        }
        return engine;
    }

    /** a link, or a search on YouTube for anything that isn't one */
    public static String toUrl(String input) {
        if (input == null || input.length() > 1024) return null;
        String s = input.trim();
        if (s.isEmpty() || s.chars().anyMatch(Character::isISOControl)) return null;
        if (s.matches("(?i)^[a-z][a-z0-9+.-]*:.*") || s.startsWith("//") || s.contains("\\")) {
            if (!s.startsWith("https://")) return null;
        } else if (s.matches("^[^\\s/]+\\.[a-zA-Z]{2,}(/.*)?$")) s = "https://" + s;
        if (s.startsWith("https://")) {
            try {
                java.net.URI uri = java.net.URI.create(s);
                if (uri.getUserInfo() != null || uri.getPort() != -1 || uri.getHost() == null) return null;
                String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
                return switch (host) {
                    case "youtu.be", "youtube.com", "www.youtube.com", "m.youtube.com",
                         "vimeo.com", "www.vimeo.com", "player.vimeo.com" -> s;
                    default -> null;
                };
            } catch (IllegalArgumentException invalid) { return null; }
        }
        return "https://m.youtube.com/results?search_query=" + java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** the site's name for the address bar (youtube.com, vimeo.com, ...) */
    public static String host(String url) {
        try {
            String h = java.net.URI.create(url).getHost();
            if (h == null) return url;
            for (String p : new String[]{"www.", "m.", "mobile."}) if (h.startsWith(p)) h = h.substring(p.length());
            return h;
        } catch (Exception e) {
            return url;
        }
    }
}
