package dev.phonemod.phone.web;

import java.util.Locale;

/**
 * Makes the Videos browser identify as Google Chrome.
 *
 * Rinku builds its user agent with "Rinku/2" in place of Chromium's "Chrome/&lt;version&gt;" token
 * (MCEF does the same with "MCEF/2"). Google and YouTube look for that token, so without it Google
 * sign-in refuses the browser and sites treat it as unsupported. The engine is Chromium, so this
 * only puts the Chrome identity back: the user agent and client hints that desktop Chrome sends on
 * this OS. {@link ChromiumBridge} applies it per browser through the DevTools protocol
 * (Emulation.setUserAgentOverride), so Rinku's settings and other mods' browsers are untouched.
 *
 * Everything here is built from fixed text and a validated version number, never from page or
 * user input, so the JSON needs no escaping.
 */
final class ChromeIdentity {
    /** Chromium in Rinku 3.0; only used when the engine's real version can't be read */
    static final String FALLBACK_VERSION = "151.0.0.0";

    private ChromeIdentity() {}

    private enum Os {
        WINDOWS("Windows NT 10.0; Win64; x64", "Windows", "10.0.0"),
        MAC("Macintosh; Intel Mac OS X 10_15_7", "macOS", "14.0.0"),
        LINUX("X11; Linux x86_64", "Linux", "");

        final String token, platform, version;

        Os(String token, String platform, String version) {
            this.token = token;
            this.platform = platform;
            this.version = version;
        }

        static Os of(String osName) {
            String n = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
            return n.startsWith("windows") ? WINDOWS : n.startsWith("mac") ? MAC : LINUX;
        }
    }

    /** a full Chromium version ("151.0.7922.34"), or the fallback for anything else */
    static String version(String v) {
        return v != null && v.matches("[1-9][0-9]{1,3}(\\.[0-9]{1,6}){3}") ? v : FALLBACK_VERSION;
    }

    static String major(String v) {
        String full = version(v);
        return full.substring(0, full.indexOf('.'));
    }

    /** Chrome's user agent for this OS; like real Chrome, it shows only the major version */
    static String userAgent(String osName, String version) {
        return "Mozilla/5.0 (" + Os.of(osName).token + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
            + major(version) + ".0.0.0 Safari/537.36";
    }

    /** parameters for Emulation.setUserAgentOverride: the user agent plus matching client hints */
    static String overrideParams(String osName, String osArch, String version) {
        String full = version(version), major = major(full);
        Os os = Os.of(osName);
        String arch = osArch == null ? "" : osArch.toLowerCase(Locale.ROOT);
        boolean arm = arch.startsWith("aarch") || arch.startsWith("arm");
        boolean bits32 = !arch.isEmpty() && !arch.contains("64");
        return "{\"userAgent\":\"" + userAgent(osName, full) + "\",\"userAgentMetadata\":{"
            + "\"brands\":[" + brand("Google Chrome", major) + "," + brand("Chromium", major) + ","
            + brand("Not_A Brand", "24") + "],"
            + "\"fullVersionList\":[" + brand("Google Chrome", full) + "," + brand("Chromium", full) + ","
            + brand("Not_A Brand", "24.0.0.0") + "],"
            + "\"platform\":\"" + os.platform + "\",\"platformVersion\":\"" + os.version + "\","
            + "\"architecture\":\"" + (arm ? "arm" : "x86") + "\",\"model\":\"\",\"mobile\":false,"
            + "\"bitness\":\"" + (bits32 ? "32" : "64") + "\",\"wow64\":false}}";
    }

    private static String brand(String name, String version) {
        return "{\"brand\":\"" + name + "\",\"version\":\"" + version + "\"}";
    }
}
