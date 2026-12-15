package dev.phonemod.phone.web;

import net.minecraft.resources.Identifier;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * The browser from Rinku (Keksuccino's Chromium mod), or from his older MCEF fork: both have the
 * same calls. Reached by reflection, so NoxPhone doesn't need either one to build or run.
 *
 * Where the engine has JCEF's DevTools client (Rinku), the browser identifies as Google Chrome
 * (see {@link ChromeIdentity}). A new browser starts on a blank page, and the first page waits
 * (at most {@link #IDENTITY_WAIT_MS}) until the identity is set, so even the first request says
 * Chrome. The blank page is then dropped from the history.
 */
final class ChromiumBridge implements Web.Engine {
    static final String BLANK = "about:blank";
    static final long IDENTITY_WAIT_MS = 3000;
    private final Method isInitialized, createBrowser;
    private final Method loadURL, setFocus, resize, isTextureReady, getTextureIdentifier, getURL, isLoading,
        canGoBack, goBack, reload, executeJavaScript, mouseMove, mousePress, mouseRelease, mouseWheel,
        keyPress, keyRelease, keyTyped, close;
    private Object browser;
    private int w = 1, h = 1;
    private boolean broken;
    /** CefBrowser.getDevToolsClient(), or null on engines without it (MCEF's older JCEF) */
    private final Method getDevToolsClient;
    /** the first page, held back while the browser takes on the Chrome identity */
    private String pendingUrl;
    private long pendingSince;
    /** {@link #IDENTITY_WAIT_MS}; checks shorten it */
    long identityWaitMs = IDENTITY_WAIT_MS;
    /** Emulation.setUserAgentOverride in flight or done; null until DevTools is up */
    private CompletableFuture<?> identity;
    /** the blank start page is still in the history */
    private boolean forgetBlank;

    ChromiumBridge(String mainClass, String browserClass) throws ReflectiveOperationException {
        Class<?> m = Class.forName(mainClass);
        Class<?> b = Class.forName(browserClass);
        isInitialized = m.getMethod("isInitialized");
        createBrowser = m.getMethod("createBrowser", String.class, boolean.class, int.class, int.class);
        loadURL = b.getMethod("loadURL", String.class);
        setFocus = b.getMethod("setFocus", boolean.class);
        resize = b.getMethod("resize", int.class, int.class);
        isTextureReady = b.getMethod("isTextureReady");
        getTextureIdentifier = b.getMethod("getTextureIdentifier");
        getURL = b.getMethod("getURL");
        isLoading = b.getMethod("isLoading");
        canGoBack = b.getMethod("canGoBack");
        goBack = b.getMethod("goBack");
        reload = b.getMethod("reload");
        executeJavaScript = b.getMethod("executeJavaScript", String.class, String.class, int.class);
        mouseMove = b.getMethod("sendMouseMove", int.class, int.class);
        mousePress = b.getMethod("sendMousePress", int.class, int.class, int.class);
        mouseRelease = b.getMethod("sendMouseRelease", int.class, int.class, int.class);
        mouseWheel = b.getMethod("sendMouseWheel", int.class, int.class, double.class, int.class);
        keyPress = b.getMethod("sendKeyPress", int.class, long.class, int.class);
        keyRelease = b.getMethod("sendKeyRelease", int.class, long.class, int.class);
        keyTyped = b.getMethod("sendKeyTyped", char.class, int.class);
        close = b.getMethod("close");
        getDevToolsClient = devToolsAccessor(b);
    }

    /** looked up on the public CefBrowser interface, so the reflective call is always allowed */
    private static Method devToolsAccessor(Class<?> browserClass) {
        try {
            return Class.forName("org.cef.browser.CefBrowser", false, browserClass.getClassLoader())
                .getMethod("getDevToolsClient");
        } catch (ReflectiveOperationException | LinkageError notThere) {
            try {
                return browserClass.getMethod("getDevToolsClient");
            } catch (NoSuchMethodException old) {
                return null;
            }
        }
    }

    private Object call(Method m, Object... args) {
        if (browser == null || broken) return null;
        try {
            return m.invoke(browser, args);
        } catch (Throwable t) {
            if (m == resize || m == isTextureReady || m == getTextureIdentifier) {
                close();
                broken = true;
            }
            return null;
        }
    }

    private boolean bool(Object o) { return o instanceof Boolean b && b; }

    @Override
    public boolean ready() {
        if (broken) return false;
        try {
            return (Boolean) isInitialized.invoke(null);
        } catch (Throwable t) {
            return false;
        }
    }

    @Override public boolean open() { return browser != null; }

    @Override
    public void load(String url) {
        if (!ready()) return;
        if (browser == null) {
            boolean identify = getDevToolsClient != null;
            try {
                browser = createBrowser.invoke(null, identify ? BLANK : url, false, w, h);
            } catch (Throwable t) {
                System.err.println("[phone] Browser creation failed");
                broken = true;
                return;
            }
            if (identify) {
                pendingUrl = url;
                pendingSince = System.currentTimeMillis();
            }
        } else if (pendingUrl != null) pendingUrl = url;
        else call(loadURL, url);
        call(setFocus, true);
        tick();
    }

    @Override
    public void tick() {
        if (browser == null || broken || getDevToolsClient == null) return;
        if (identity == null) {
            identity = devTools("Emulation.setUserAgentOverride", () -> ChromeIdentity.overrideParams(
                System.getProperty("os.name"), System.getProperty("os.arch"), chromeVersion()));
        }
        if (pendingUrl != null) {
            boolean identified = identity != null && identity.isDone();
            if (!identified && System.currentTimeMillis() - pendingSince < identityWaitMs) return;
            String first = pendingUrl;
            pendingUrl = null;
            forgetBlank = true;
            call(loadURL, first);
        } else if (forgetBlank && !bool(call(isLoading)) && pageUrl().startsWith("https://")) {
            // until it's gone, Back leaves the Videos app instead of showing the blank page
            forgetBlank = devTools("Page.resetNavigationHistory", () -> null) == null;
        }
    }

    /** runs a DevTools protocol method; null while the browser's DevTools client isn't up yet */
    private CompletableFuture<?> devTools(String method, Supplier<String> params) {
        try {
            Object client = getDevToolsClient.invoke(browser);
            if (client == null) return null;
            Object result = client.getClass().getMethod("executeDevToolsMethod", String.class, String.class)
                .invoke(client, method, params.get());
            if (result instanceof CompletableFuture<?> future) return future;
        } catch (Throwable t) {
            System.err.println("[phone] browser DevTools " + method + " failed: " + t);
        }
        return CompletableFuture.completedFuture(null);
    }

    /** the engine's Chromium version, or null; asked only once a browser exists, so it never starts CEF */
    private String chromeVersion() {
        try {
            Class<?> app = Class.forName("org.cef.CefApp", false, browser.getClass().getClassLoader());
            if (!String.valueOf(app.getMethod("getState").invoke(null)).equals("INITIALIZED")) return null;
            Object version = app.getMethod("getVersion").invoke(app.getMethod("getInstance").invoke(null));
            return version == null ? null : String.valueOf(version.getClass().getMethod("getChromeVersion").invoke(version));
        } catch (Throwable notJcef) {
            return null;
        }
    }

    @Override
    public void resize(int width, int height) {
        width = Math.max(1, width);
        height = Math.max(1, height);
        if (width == w && height == h) return;
        w = width;
        h = height;
        call(resize, w, h);
    }

    @Override
    public Identifier texture() {
        if (!bool(call(isTextureReady))) return null;
        return call(getTextureIdentifier) instanceof Identifier id ? id : null;
    }

    @Override public int width() { return w; }

    @Override public int height() { return h; }

    @Override
    public String url() {
        return pendingUrl != null ? pendingUrl : pageUrl();
    }

    private String pageUrl() {
        Object u = call(getURL);
        return u == null ? "" : u.toString();
    }

    @Override public boolean loading() { return pendingUrl != null || bool(call(isLoading)); }

    @Override public boolean canGoBack() { return pendingUrl == null && !forgetBlank && bool(call(canGoBack)); }

    @Override public void back() { call(goBack); }

    @Override public void reload() { call(reload); }

    @Override public void js(String code) { call(executeJavaScript, code, url(), 0); }

    @Override public void mouseMove(int x, int y) { call(mouseMove, x, y); }

    @Override
    public void mousePress(int x, int y, int button) {
        call(mouseMove, x, y);
        //? if >=26.2 {
        /*call(mousePress, x, y, dev.phonemod.phone.ui.PhoneScreen.gameButton(button));
        *///?} else {
        call(mousePress, x, y, button);
        //?}
        call(setFocus, true);
    }

    //? if >=26.2 {
    /*@Override public void mouseRelease(int x, int y, int button) { call(mouseRelease, x, y, dev.phonemod.phone.ui.PhoneScreen.gameButton(button)); }
    *///?} else {
    @Override public void mouseRelease(int x, int y, int button) { call(mouseRelease, x, y, button); }
    //?}

    @Override public void wheel(int x, int y, double amount) { call(mouseWheel, x, y, amount, 0); }

    @Override
    public void key(int key, int modifiers) {
        call(keyPress, key, 0L, modifiers);
        call(keyRelease, key, 0L, modifiers);
    }

    @Override public void type(char c) { call(keyTyped, c, 0); }

    @Override
    public void close() {
        Object old = browser;
        browser = null;
        pendingUrl = null;
        identity = null;
        forgetBlank = false;
        if (old != null) {
            try { close.invoke(old); } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
    }
}
