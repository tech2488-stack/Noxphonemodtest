package dev.phonemod.phone.web;

import java.net.URI;
import java.util.Locale;

/**
 * Best-effort YouTube ad blocker for the Videos app.
 *
 * The embedded browser (Rinku / MCEF) only lets us run JavaScript in the page, so there is no
 * network-level blocking. Instead one small, static script (no user input is ever put into it)
 * is injected once per page load. It
 *   1. hides known ad containers with CSS,
 *   2. strips ad data from the JSON the YouTube player parses (JSON.parse / Response.json),
 *   3. mutes, fast-forwards and skips any ad that still reaches the player, then restores sound,
 *   4. dismisses the "ad blockers are not allowed" nag if YouTube shows it.
 * YouTube changes its page often, so selectors here may need updating over time.
 */
public final class YouTubeAdBlock {
    private YouTubeAdBlock() {}

    /** Runs inside the page. Idempotent: a second injection is a no-op. */
    static final String SCRIPT = """
(function(){
 if(window.__npAdb) return; window.__npAdb = 1;
 try{
  var css = [
   '#masthead-ad','#player-ads','.video-ads','.ytp-ad-module','.ytp-ad-overlay-container',
   '.ytp-ad-overlay-slot','.ytp-ad-image-overlay','.ytp-ad-text-overlay',
   'ytd-ad-slot-renderer','ytd-in-feed-ad-layout-renderer','ytd-display-ad-renderer',
   'ytd-promoted-sparkles-web-renderer','ytd-promoted-video-renderer','ytd-banner-promo-renderer',
   'ytd-statement-banner-renderer','ytd-companion-slot-renderer','ytd-action-companion-ad-renderer',
   'ytd-player-legacy-desktop-watch-ads-renderer','ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-ads"]',
   'ytm-promoted-sparkles-web-renderer','ytm-promoted-video-renderer','ytm-companion-ad-renderer',
   'ytm-ad-slot-renderer','ytm-in-feed-ad-layout-renderer','ytm-display-ad-renderer',
   'ytm-statement-banner-renderer','ytm-banner-promo-renderer','ytm-mealbar-promo-renderer',
   'ad-slot-renderer'
  ].join(',') + '{display:none!important}';
  var st = document.createElement('style');
  st.textContent = css;
  (document.head || document.documentElement).appendChild(st);
 }catch(e){}

 // remove ad data from player/next responses before the player sees it
 var KEYS = ['adPlacements','playerAds','adSlots','adBreakHeartbeatParams'];
 function strip(o, d){
  if(!o || typeof o !== 'object' || d > 4) return o;
  if(Array.isArray(o)){ for(var i=0;i<o.length;i++) strip(o[i], d+1); return o; }
  for(var i=0;i<KEYS.length;i++) if(KEYS[i] in o){ try{ delete o[KEYS[i]]; }catch(e){} }
  if(o.playerResponse) strip(o.playerResponse, d+1);
  if(o.response) strip(o.response, d+1);
  if(o.data) strip(o.data, d+1);
  return o;
 }
 try{
  var parse = JSON.parse;
  JSON.parse = function(){ var r = parse.apply(this, arguments); try{ strip(r, 0); }catch(e){} return r; };
 }catch(e){}
 try{
  var rjson = Response.prototype.json;
  Response.prototype.json = function(){ return rjson.apply(this, arguments).then(function(r){ try{ strip(r, 0); }catch(e){} return r; }); };
 }catch(e){}

 // ads that get through anyway: mute, fast-forward, skip, then put things back
 var saved = null;
 var SKIP = '.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-skip-button-container button';
 var CLOSE = '.ytp-ad-overlay-close-button,.ytp-ad-overlay-close-container';
 function sweep(){
  try{
   var player = document.querySelector('.html5-video-player');
   var v = document.querySelector('video.html5-main-video') || document.querySelector('video');
   var ad = (player && player.classList.contains('ad-showing')) ||
            !!document.querySelector('.ytp-ad-player-overlay,.ytp-ad-player-overlay-layout');
   if(ad && v){
    if(!saved) saved = {m: v.muted, r: v.playbackRate};
    v.muted = true;
    try{ v.playbackRate = 16; }catch(e){}
    if(isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.1){
     try{ v.currentTime = v.duration; }catch(e){}
    }
    var b = document.querySelector(SKIP); if(b) b.click();
   } else if(saved && v){
    v.muted = saved.m; try{ v.playbackRate = saved.r; }catch(e){}
    saved = null;
   }
   document.querySelectorAll(CLOSE).forEach(function(x){ try{ x.click(); }catch(e){} });
   var nag = document.querySelector('ytd-enforcement-message-view-model');
   if(nag){
    var box = nag.closest('tp-yt-paper-dialog') || nag;
    box.remove();
    document.querySelectorAll('tp-yt-iron-overlay-backdrop').forEach(function(x){ x.remove(); });
    if(v && v.paused){ try{ v.play(); }catch(e){} }
   }
  }catch(e){}
 }
 setInterval(sweep, 300);
 sweep();
})();
""";

    private static boolean wasLoading;
    private static boolean pending = true;
    private static String lastUrl = "";
    private static int ticks;

    /** true for YouTube pages (the only place the script is ever injected) */
    public static boolean applies(String url) {
        if (url == null) return false;
        try {
            String host = URI.create(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("youtu.be") || host.equals("youtube.com") || host.endsWith(".youtube.com");
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /** forget page state, e.g. when the browser is closed */
    public static void reset() {
        wasLoading = false;
        pending = true;
        lastUrl = "";
        ticks = 0;
    }

    /**
     * Call once per tick while the browser is showing. Injects after each page load (and every
     * ~5 seconds as a safety net; the script ignores repeats).
     */
    public static void tick(Web.Engine web, boolean enabled) {
        if (web == null || !enabled) return;
        String url = web.url();
        if (!applies(url)) { lastUrl = ""; return; }
        boolean loading = web.loading();
        if (!url.equals(lastUrl)) { lastUrl = url; pending = true; }
        if (wasLoading && !loading) pending = true;
        wasLoading = loading;
        if (loading) return;
        if (pending || ++ticks % 100 == 0) {
            pending = false;
            web.js(SCRIPT);
        }
    }
}
