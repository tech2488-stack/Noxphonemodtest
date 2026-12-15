package dev.phonemod.phone.apps;

import dev.phonemod.phone.Phone;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.web.Web;
import dev.phonemod.phone.web.YouTubeAdBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
//? if <26.2 {
import org.lwjgl.glfw.GLFW;
//?}


/**
 * Videos: paste a link (or search) and watch it right on the phone, in a real browser. The browser
 * comes from the Rinku mod (Chromium); without it the app says what to install.
 * Swipe on the page to scroll, tap to click, turn the phone sideways for a bigger picture.
 */
public final class VideosApp extends BaseApp {

    private static final String[][] SITES = {
        {"YouTube", "https://m.youtube.com", "FFFF3B30"},
        {"Vimeo", "https://vimeo.com", "FF1AB7EA"},
    };

    private boolean browsing;
    /** the address bar being typed in (null when not) */
    private String editing;
    private long caretMoved;
    private int soundTicks;
    private String error;

    @Override public boolean takesAudioFocus() { return browsing; }

    // a finger on the page: a tap clicks, a swipe scrolls (and glides on, like iOS)
    private boolean pagePress, pageScroll;
    private double pressPX, pressPY, lastPY;
    private float glide;
    private long lastDragAt;

    public VideosApp() {
        super("videos", "Videos");
    }

    @Override public String description() { return "Paste a link and watch it on your phone"; }

    @Override public int splashColor() { return 0xFF0B0B0F; }

    @Override public boolean lightStatusBar() { return true; }

    @Override public boolean supportsLandscape() { return true; }

    /** sideways while watching: the page gets the whole screen */
    @Override public boolean fullscreen() { return browsing && G.W > G.H; }

    /** typing in the address bar, or in a text box on the page (then O and other keys go there) */
    @Override public boolean typing() {
        return editing != null || browsing;
    }

    // ---------- layout ----------

    private boolean bar() { return !(browsing && G.W > G.H); }

    private int top() { return bar() ? App.STATUS + 28 : 0; }

    private int bottom() { return G.H - (G.W > G.H ? 0 : 14); }

    /** browser pixels for each phone unit: sharp text, and a phone-sized (mobile) page */
    private float scale() { return G.W > G.H ? 2.4f : 3f; }

    private int bx(double x) { return (int) Math.round(x * scale()); }

    private int by(double y) { return (int) Math.round((y - top()) * scale()); }

    // ---------- drawing ----------

    @Override
    protected void draw(G g, int mx, int my, float pt) {
        g.fill(0, 0, G.W, G.H, 0xFF0B0B0F);
        if (Settings.get().offlineMode) {
            if (browsing) home();
            g.center("Local only", G.W / 2f, G.H / 2f - 12, -1, 1.0f);
            g.center("Online videos are disabled", G.W / 2f, G.H / 2f + 6, 0xFFAEAEB2, 0.7f);
            return;
        }
        Web.Engine web = Web.engine();
        if (browsing && web != null && web.open()) drawPage(g, web, mx, my);
        else {
            browsing = false;
            drawStart(g, web);
        }
        if (bar()) drawBar(g, web);
    }

    private void drawPage(G g, Web.Engine web, int mx, int my) {
        int t = top(), h = bottom() - t;
        web.resize(Math.round(G.W * scale()), Math.round(h * scale()));
        Identifier tex = web.texture();
        if (tex != null) g.image(tex, 0, t, G.W, h, web.width(), web.height());
        else g.center("Loading...", G.W / 2f, t + h / 2f - 4, 0x99FFFFFF, 0.7f);
        // the pointer, so things on the page light up under it
        if (!pagePress && my >= t && my < t + h) web.mouseMove(bx(mx), by(my));
        // a swipe keeps gliding after you let go
        if (!pagePress && Math.abs(glide) > 0.6f) {
            web.js("window.scrollBy(0," + Math.round(glide * scale()) + ");");
            glide *= 0.92f;
        } else if (!pagePress) glide = 0;
        if (web.loading()) {
            float f = (System.currentTimeMillis() % 1200) / 1200f;
            int w = G.W / 3;
            g.fill(Math.round(-w + f * (G.W + w)), t, w, 1, 0xFF0A84FF);
        }
    }

    private void drawBar(G g, Web.Engine web) {
        int y = App.STATUS + 3;
        g.fill(0, 0, G.W, App.STATUS + 28, 0xF20B0B0F);
        int x0 = 8, w = G.W - 16;
        if (browsing && editing == null) {
            // back, the address, reload
            boolean back = web != null && web.canGoBack();
            g.text("<", 9, y + 5, 0xFF0A84FF, 1.1f);
            hit(0, y - 2, 22, 24, () -> { if (back) web.back(); else home(); });
            x0 = 24;
            w = G.W - 24 - 26;
            g.text("x", G.W - 16, y + 5, 0xFF8E8E93, 0.9f);
            hit(G.W - 24, y - 2, 24, 24, this::home);
        }
        g.round(x0, y, w, 20, 10, 0xFF1C1C1E);
        if (editing != null) {
            String shown = tail(g, editing, w - 20, 0.6f);
            if (editing.isEmpty()) g.text("Search or paste a link", x0 + 10, y + 7, 0xFF6E6E73, 0.6f);
            g.text(shown, x0 + 10, y + 7, 0xFFFFFFFF, 0.6f);
            boolean on = (System.currentTimeMillis() - caretMoved) % 1000 < 550;
            if (on) g.fill(Math.round(x0 + 10 + g.width(shown, 0.6f)) + 1, y + 5, 1, 10, 0xFF0A84FF);
            hit(x0, y, w, 20, () -> {});
        } else {
            String label = browsing && web != null ? Web.host(web.url()) : "Search or paste a link";
            int col = browsing ? 0xFFFFFFFF : 0xFF6E6E73;
            if (browsing) g.center(g.ellipsize(label, w - 16, 0.6f), x0 + w / 2f, y + 7, col, 0.6f);
            else g.text(label, x0 + 10, y + 7, col, 0.6f);
            hit(x0, y, w, 20, () -> {
                editing = browsing && web != null && web.url().length() <= 1024 ? web.url() : "";
                caretMoved = System.currentTimeMillis();
            });
        }
    }

    private void drawStart(G g, Web.Engine web) {
        int y = App.STATUS + 40;
        g.bold("Videos", 12, y, 0xFFFFFFFF, 1.6f);
        y += 26;
        if (!Web.installed()) {
            // what to install
            g.round(10, y, G.W - 20, 112, 14, 0xFF1C1C1E);
            g.bold("One more mod needed", 22, y + 12, 0xFFFFFFFF, 0.8f);
            String[] lines = {"Videos plays links in a real", "browser. Install the Rinku mod", "(by Keksuccino) next to NoxPhone,", "then restart Minecraft."};
            for (int i = 0; i < lines.length; i++) g.text(lines[i], 22, y + 28 + i * 11, 0xFFAEAEB2, 0.6f);
            g.round(22, y + 80, G.W - 44, 22, 11, 0xFF0A84FF);
            g.center("Get Rinku", G.W / 2f, y + 87, 0xFFFFFFFF, 0.7f);
            hit(22, y + 80, G.W - 44, 22, () -> openOutside(Web.DOWNLOAD));
            return;
        }
        if (web == null || !web.ready()) {
            g.round(10, y, G.W - 20, 58, 14, 0xFF1C1C1E);
            g.bold("Browser unavailable", 22, y + 12, 0xFFFFFFFF, 0.75f);
            g.text("Check Rinku compatibility or", 22, y + 28, 0xFFAEAEB2, 0.6f);
            g.text("wait for Chromium to start.", 22, y + 39, 0xFFAEAEB2, 0.6f);
            return;
        }
        // shortcuts
        int tw = (G.W - 20 - 8) / 2;
        for (int i = 0; i < SITES.length; i++) {
            String[] s = SITES[i];
            int tx = 10 + (i % 2) * (tw + 8), ty = y + (i / 2) * 44;
            g.round(tx, ty, tw, 38, 12, 0xFF1C1C1E);
            g.round(tx + 9, ty + 11, 16, 16, 5, (int) Long.parseLong(s[2], 16));
            playMark(g, tx + 17, ty + 19);
            g.text(s[0], tx + 31, ty + 15, 0xFFFFFFFF, 0.7f);
            final String url = s[1];
            hit(tx, ty, tw, 38, () -> go(url));
        }
        y += 44 * ((SITES.length + 1) / 2) + 10;
        if (error != null) g.center(error, G.W / 2f, y, 0xffff6961, 0.6f);
        else g.center("YouTube or Vimeo links", G.W / 2f, y, 0xffaeaeb2, 0.6f);
    }

    private static void playMark(G g, int cx, int cy) {
        for (int i = 0; i < 6; i++) {
            int hh = Math.max(1, 9 - i * 3 / 2);
            g.fill(cx - 2 + i, cy - hh / 2, 1, hh, 0xFFFFFFFF);
        }
    }

    /** the end of a long string that fits (so you see what you're typing) */
    private static String tail(G g, String s, int maxW, float size) {
        if (g.width(s, size) <= maxW) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (g.width("..." + s.substring(mid), size) > maxW) lo = mid + 1;
            else hi = mid;
        }
        return "..." + s.substring(lo);
    }

    // ---------- going places ----------

    /** opens a link, or searches for what was typed */
    public void go(String input) {
        if (Settings.get().offlineMode) return;
        String url = Web.toUrl(input);
        if (url == null || CallManager.get().busy()) {
            error = url == null ? "Use YouTube or Vimeo HTTPS links" : "Finish the call first";
            editing = null;
            if (browsing) Phone.get().notify("Videos", error, null, "videos", null);
            return;
        }
        error = null;
        Web.Engine web = Web.engine();
        if (web == null || !web.ready()) return;
        editing = null;
        soundTicks = 0;
        glide = 0;
        web.resize(bx(G.W), by(bottom()));
        web.load(url);
        browsing = web.open();
        if (!browsing) error = "Browser unavailable";
    }

    private void home() {
        Web.closeExisting();
        browsing = false;
        editing = null;
    }

    private static void openOutside(String url) {
        if (Settings.get().offlineMode) return;
        try {
            //? if >=26.2 {
            /*dev.phonemod.phone.OsOpen.uri(java.net.URI.create(url));
            *///?} else {
            net.minecraft.util.Util.getPlatform().openUri(java.net.URI.create(url));
            //?}
        } catch (Exception ignored) {}
    }

    // ---------- life ----------

    @Override
    public void onClose() {
        if (browsing) home();
        error = null;
        editing = null;
        pagePress = pageScroll = false;
        glide = 0;
    }

    @Override
    public void tick() {
        if (!browsing) return;
        if (Phone.get().mode() == Phone.Mode.AWAY || !Phone.get().inWorld() || CallManager.get().busy()) {
            home();
            return;
        }
        Web.Engine web = Web.engine();
        if (web == null || !web.open()) {
            browsing = false;
            return;
        }
        web.tick();
        YouTubeAdBlock.tick(web, Settings.get().blockYouTubeAds);
        if (soundTicks++ % 10 == 0) {
            float volume = Math.clamp(Settings.get().volume, 0f, 1f)
                * Minecraft.getInstance().options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
            web.js("document.querySelectorAll('video,audio').forEach(m=>{if(m.__npVol!==" + volume
                + "){m.volume=" + volume + ";m.__npVol=" + volume + ";}})");
        }
    }

    @Override
    public boolean back() {
        if (editing != null) { editing = null; return true; }
        Web.Engine web = Web.engine();
        if (browsing && web != null && web.canGoBack()) { web.back(); return true; }
        if (browsing) { home(); return true; }
        return false;
    }

    // ---------- touch on the page ----------

    private boolean onPage(double x, double y) {
        Web.Engine web = Web.engine();
        return browsing && editing == null && web != null && web.open() && y >= top() && y < bottom();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (onPage(x, y)) {
            if (button != 0) { Web.engine().mousePress(bx(x), by(y), button); return true; }
            pagePress = true;
            pageScroll = false;
            pressPX = x;
            pressPY = lastPY = y;
            glide = 0;
            return true;
        }
        if (editing != null && !(y >= App.STATUS && y < App.STATUS + 26)) editing = null; // tapped away
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, double dx, double dy) {
        if (pagePress) {
            if (!pageScroll && Math.abs(y - pressPY) + Math.abs(x - pressPX) > 5) pageScroll = true;
            if (pageScroll) {
                double d = lastPY - y;
                lastPY = y;
                Web.engine().js("window.scrollBy(0," + Math.round(d * scale()) + ");");
                long now = System.currentTimeMillis();
                glide = now - lastDragAt > 80 ? (float) d : glide * 0.5f + (float) d * 0.5f;
                lastDragAt = now;
            }
            return true;
        }
        return super.mouseDragged(x, y, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (pagePress) {
            pagePress = false;
            Web.Engine web = Web.engine();
            if (!pageScroll && web != null) {
                web.mousePress(bx(pressPX), by(pressPY), 0);
                web.mouseRelease(bx(pressPX), by(pressPY), 0);
            }
            if (System.currentTimeMillis() - lastDragAt > 90) glide = 0;
            return true;
        }
        if (button != 0 && onPage(x, y)) { Web.engine().mouseRelease(bx(x), by(y), button); return true; }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (onPage(x, y)) { Web.engine().wheel(bx(x), by(y), amount); return true; }
        return super.mouseScrolled(x, y, amount);
    }

    // ---------- keys ----------

    @Override
    public boolean keyPressed(int key, int mods) {
        if (editing != null) {
            //? if >=26.2 {
            /*boolean ctrl = (mods & (com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL | com.mojang.blaze3d.platform.InputConstants.MOD_SUPER)) != 0;
            *///?} else {
            boolean ctrl = (mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
            //?}
            switch (key) {
                //? if >=26.2 {
                /*case com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER -> go(editing);
                case com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE -> {
                *///?} else {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> go(editing);
                case GLFW.GLFW_KEY_BACKSPACE -> {
                //?}
                    if (ctrl) editing = "";
                    else if (!editing.isEmpty()) editing = editing.substring(0, editing.length() - 1);
                }
                //? if >=26.2 {
                /*case com.mojang.blaze3d.platform.InputConstants.KEY_V -> {
                *///?} else {
                case GLFW.GLFW_KEY_V -> {
                //?}
                    if (ctrl) {
                        String c = Minecraft.getInstance().keyboardHandler.getClipboard();
                        if (c != null && c.length() + editing.length() <= 1024) editing += c.replace("\n", " ").trim();
                    }
                }
                //? if >=26.2 {
                /*case com.mojang.blaze3d.platform.InputConstants.KEY_A -> { if (ctrl) editing = ""; }
                case com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE -> editing = null;
                *///?} else {
                case GLFW.GLFW_KEY_A -> { if (ctrl) editing = ""; }
                case GLFW.GLFW_KEY_ESCAPE -> editing = null;
                //?}
                default -> {}
            }
            caretMoved = System.currentTimeMillis();
            return true;
        }
        Web.Engine web = Web.engine();
        //? if >=26.2 {
        /*if (browsing && web != null && web.open() && key != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
        *///?} else {
        if (browsing && web != null && web.open() && key != GLFW.GLFW_KEY_ESCAPE) {
        //?}
            web.key(key, mods);
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char c) {
        if (editing != null) {
            if (c >= 32 && editing.length() < 1024) editing += c;
            caretMoved = System.currentTimeMillis();
            return true;
        }
        Web.Engine web = Web.engine();
        if (browsing && web != null && web.open()) { web.type(c); return true; }
        return false;
    }
}
