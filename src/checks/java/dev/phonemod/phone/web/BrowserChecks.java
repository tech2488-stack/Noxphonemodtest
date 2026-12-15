package dev.phonemod.phone.web;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class BrowserChecks {
   public static void run() throws Exception {
      for (String url : new String[]{"file:///secret", "javascript:alert(1)", "http://localhost",
            "https://youtube.com.evil.example/", "https://user@youtube.com", "https://youtube.com:8080",
            "https://youtube.com\\@example.org", "a".repeat(1025)}) assert Web.toUrl(url) == null;
      assert Web.toUrl("test & video").endsWith("search_query=test+%26+video");
      assert Web.toUrl("youtu.be/test").equals("https://youtu.be/test");
      chromeIdentity();
      String fixture = BrowserChecks.class.getName();
      var engine = new ChromiumBridge(fixture, fixture);
      assert engine.ready() && !engine.open();
      engine.resize(810, 960);
      // a new browser starts blank; the first page waits until it identifies as Chrome
      devToolsUp = false;
      hold = new CompletableFuture<>();
      engine.load("https://m.youtube.com");
      BrowserChecks page = last;
      assert engine.open() && engine.width() == 810 && engine.height() == 960;
      assert page.url.equals(ChromiumBridge.BLANK) && engine.url().equals("https://m.youtube.com");
      assert engine.loading() && !engine.canGoBack() && devTools.calls.isEmpty();
      devToolsUp = true;
      engine.tick();
      assert devTools.calls.equals(List.of("Emulation.setUserAgentOverride")) && page.url.equals(ChromiumBridge.BLANK);
      String sent = devTools.params.get(0);
      assert sent.contains("\"userAgent\":\"" + ChromeIdentity.userAgent(System.getProperty("os.name"), null) + "\"");
      assert sent.contains("{\"brand\":\"Google Chrome\",\"version\":\"" + ChromeIdentity.major(null) + "\"}") && !sent.contains("Rinku");
      engine.load("https://vimeo.com");
      engine.tick();
      assert page.url.equals(ChromiumBridge.BLANK) && engine.url().equals("https://vimeo.com") && created == 1;
      hold.complete("{}");
      history = true;
      engine.tick();
      assert page.url.equals("https://vimeo.com") && !engine.loading() && !engine.canGoBack();
      engine.tick();
      assert devTools.calls.equals(List.of("Emulation.setUserAgentOverride", "Page.resetNavigationHistory")) && devTools.params.get(1) == null;
      assert engine.canGoBack();
      engine.tick();
      engine.load("https://m.youtube.com/watch?v=y");
      assert page.url.equals("https://m.youtube.com/watch?v=y") && devTools.calls.size() == 2;
      history = false;
      // ad blocker: only YouTube pages, injected once per load, never calls out, can be switched off
      assert YouTubeAdBlock.applies("https://m.youtube.com/watch?v=x") && YouTubeAdBlock.applies("https://youtu.be/x");
      assert !YouTubeAdBlock.applies("https://vimeo.com") && !YouTubeAdBlock.applies("https://youtube.com.evil.example/") && !YouTubeAdBlock.applies(null);
      assert YouTubeAdBlock.SCRIPT.contains("__npAdb") && !YouTubeAdBlock.SCRIPT.contains("http") && !YouTubeAdBlock.SCRIPT.contains("fetch(") && !YouTubeAdBlock.SCRIPT.contains("XMLHttpRequest");
      YouTubeAdBlock.reset();
      engine.load("https://m.youtube.com/watch?v=x");
      scripts = 0;
      YouTubeAdBlock.tick(engine, false);
      assert scripts == 0;
      YouTubeAdBlock.tick(engine, true);
      YouTubeAdBlock.tick(engine, true);
      assert scripts == 1;
      engine.load("https://vimeo.com");
      scripts = 0;
      YouTubeAdBlock.tick(engine, true);
      assert scripts == 0;
      engine.close();
      engine.close();
      assert closed == 1 && !engine.open();
      // DevTools never comes up: the page still loads after the wait, and Back can't reach the blank page
      devToolsUp = false;
      devTools.calls.clear();
      engine.identityWaitMs = 0;
      engine.load("https://youtu.be/test");
      assert created == 2 && last.url.equals("https://youtu.be/test") && devTools.calls.isEmpty();
      history = true;
      engine.tick();
      assert !engine.canGoBack() && devTools.calls.isEmpty();
      history = false;
      engine.resize(180, 380);
      assert !engine.open() && closed == 2 && !engine.ready();
      System.out.println("PASS video URL policy, Chrome identity, simulated browser reuse, cleanup and resize failure");
   }

   private static void chromeIdentity() {
      assert ChromeIdentity.userAgent("Windows 11", "151.0.7922.34")
         .equals("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36");
      assert ChromeIdentity.userAgent("Mac OS X", "140.0.7339.80").contains("(Macintosh; Intel Mac OS X 10_15_7)")
         && ChromeIdentity.userAgent("Mac OS X", "140.0.7339.80").contains(" Chrome/140.0.0.0 ");
      assert ChromeIdentity.userAgent("Linux", null).contains("(X11; Linux x86_64)")
         && ChromeIdentity.userAgent("Linux", null).contains(" Chrome/" + ChromeIdentity.major(null) + ".0.0.0 ");
      for (String bad : new String[]{null, "", "Rinku/2", "151", "0.1.2.3", "151.0.0.0\",\"x\":\"", "151.0.0.0 "}) {
         assert ChromeIdentity.version(bad).equals(ChromeIdentity.FALLBACK_VERSION) : bad;
      }
      String win = ChromeIdentity.overrideParams("Windows 10", "amd64", "151.0.7922.34");
      var json = JsonParser.parseString(win).getAsJsonObject();
      var hints = json.getAsJsonObject("userAgentMetadata");
      assert json.get("userAgent").getAsString().contains(" Chrome/151.0.0.0 ");
      assert hints.get("platform").getAsString().equals("Windows") && !hints.get("mobile").getAsBoolean();
      assert hints.get("architecture").getAsString().equals("x86") && hints.get("bitness").getAsString().equals("64");
      var brands = hints.getAsJsonArray("brands");
      assert brands.get(0).getAsJsonObject().get("brand").getAsString().equals("Google Chrome")
         && brands.get(0).getAsJsonObject().get("version").getAsString().equals("151");
      assert hints.getAsJsonArray("fullVersionList").get(0).getAsJsonObject().get("version").getAsString().equals("151.0.7922.34");
      var mac = JsonParser.parseString(ChromeIdentity.overrideParams("Mac OS X", "aarch64", null)).getAsJsonObject()
         .getAsJsonObject("userAgentMetadata");
      assert mac.get("platform").getAsString().equals("macOS") && mac.get("architecture").getAsString().equals("arm");
   }

   private static int created, closed, scripts;
   private static BrowserChecks last;
   private static boolean devToolsUp, history;
   private static CompletableFuture<String> hold;
   private static final DevTools devTools = new DevTools();
   private String url;
   public static boolean isInitialized() { return true; }
   public static BrowserChecks createBrowser(String url, boolean transparent, int w, int h) {
      created++;
      var browser = new BrowserChecks();
      browser.url = url;
      last = browser;
      return browser;
   }
   public Object getDevToolsClient() { return devToolsUp ? devTools : null; }
   public void loadURL(String url) { this.url = url; }
   public void close() { closed++; }
   public String getURL() { return url; }
   public void resize(int w, int h) { throw new IllegalStateException(); }
   public void setFocus(boolean focus) {}
   public boolean isTextureReady() { return false; }
   public Object getTextureIdentifier() { return null; }
   public boolean isLoading() { return false; }
   public boolean canGoBack() { return history; }
   public void goBack() {}
   public void reload() {}
   public void executeJavaScript(String code, String origin, int line) { scripts++; }
   public void sendMouseMove(int x, int y) {}
   public void sendMousePress(int x, int y, int button) {}
   public void sendMouseRelease(int x, int y, int button) {}
   public void sendMouseWheel(int x, int y, double amount, int mods) {}
   public void sendKeyPress(int key, long scan, int mods) {}
   public void sendKeyRelease(int key, long scan, int mods) {}
   public void sendKeyTyped(char c, int mods) {}

   /** JCEF's CefDevToolsClient, as far as the bridge uses it */
   public static final class DevTools {
      final List<String> calls = new ArrayList<>();
      final List<String> params = new ArrayList<>();

      public CompletableFuture<String> executeDevToolsMethod(String method, String parameters) {
         calls.add(method);
         params.add(parameters);
         return method.equals("Emulation.setUserAgentOverride") && hold != null ? hold : CompletableFuture.completedFuture("{}");
      }
   }
}
