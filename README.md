# NoxPhone+

An enhanced, client-side NoxPhone mod for **Minecraft Java 1.21.11, 26.2, 26.3 and 26.4 on Fabric** (Java 21 for 1.21.11, Java 25 for 26.x). Original NoxPhone by **noxcoded (Nox)**; upstream: [phone-mod](https://github.com/sillyuh0-bit/phone-mod). Plus is a separate community development project, not an official upstream release.

## Getting started

Install Fabric and Fabric API for your Minecraft version, then install the phone mod JAR built for that version (`+mc<version>` in its name). NoxPhone and NoxPhone+ share the mod ID `phone`, so do not install both. Press K to pull out the phone and J to use it (configurable keybinds).

Local apps are available without connecting to a relay. Settings > Developer Options > Backend > Relay Address lets you opt in to the NoxPhone+ relay at `nox.ender.best` (the default) or another relay. Microphone access, nearby screen sharing, server presence and UDP are off by default on fresh installs. Existing user settings are preserved. See the settings and troubleshooting section below.

## Downloads

Official compiled downloads are intended for Modrinth only. This repository provides source and build dependencies for inspection and local builds. No compiled NoxPhone+ JARs, release attachments, or downloadable CI artifacts are provided here. The public source can still be downloaded and built independently.

## Build from source

Install JDK 25; JDK 21 is also used for 1.21.11 (Gradle downloads either if it is missing). From this checkout, run `./gradlew check assemble` (Linux/macOS) or `gradlew.bat check assemble` (Windows PowerShell: ` .\gradlew.bat check assemble`) to check and build every version, or one version with `:26.2-fabric:check :26.2-fabric:assemble`. Gradle downloads build dependencies on the first run. Use Windows x64 for the native audio regression checks. Build outputs are in `versions/<version>-fabric/build/libs/`. The source is already recovered; do not run the old source recovery setup to build this version.

One source tree serves every version through [Stonecutter](https://stonecutter.kikugie.dev): `src/` reads as the 1.21.11 code, and code for other versions sits in `//? if >=26.2 { ... }` comments. Each version's settings are in `versions/<version>-fabric/gradle.properties`. In IntelliJ, the shared run configurations in the Fabric folder start, check or build each version. To edit another version's code uncommented, switch with the Gradle task `Set active project to <version>-fabric`, then run `Reset active project` before committing.

## Network and security

Group calls and limited phone-screen sharing require the experimental, authenticated TLS [relay adapter](relay-addon/README.md); they are unavailable on an unmodified relay. This feature has not passed a live multi-client test. Legacy relays are not encrypted and TLS does not provide end-to-end encryption. Optional media features may contact external services when enabled.

See [SECURITY.md](SECURITY.md) for trust boundaries, executable components and how to report issues. Never install a mod solely because it is open source or has a clean antivirus scan.

## Attribution and licensing

Original NoxPhone metadata declares MIT. Preserve the original author's copyright and license notice and the bundled third-party notices. The complete upstream copyright notice and redistribution terms for the included native/audio components must be confirmed before public distribution. Do not assume a project license supersedes third-party terms. This checkout is a release candidate, not a certified security-audited release.

## Highlights
- Phone and tablet, Camera and Photos, local Music, Maps and waypoints, Statistics, Calculator, Tasks, Notes, Contacts and Messages.
- Improved phone rendering, microphone processing, media loading and Instacraft reels; SnapCraft restored with snaps, stories, Memories, filters and existing Messages integration.
- Report Instacraft posts, stories and comments ("•••") on relays with moderation. Moderators review reports on a Discord sign-in dashboard; see [relay/MODERATION.md](relay/MODERATION.md).
- Offline-first local features; optional NoxPhone+ (`nox.ender.best`) or self-hosted relay. Optional authenticated TLS transport. Legacy connections are unencrypted. Optional Videos/YouTube integration uses a compatible Rinku/MCEF installation.
- Experimental group voice calls and consented limited phone-screen sharing are implemented for the new authenticated relay capability only. They do not work on unmodified Nox relay servers. All participants must use compatible updated clients, be mutual contacts and accept the fixed roster; leaving ends the call. No group camera video, dynamic invites or full desktop/game capture in this candidate. See relay-addon/README.md for private-staging instructions.

## Why some settings are off by default
Fresh installations use the original wallpaper/appearance, automatic performance profile, Medium camera/video quality, Basic suppression, default audio devices and neutral settings. Existing users keep their saved preferences. The mod does not ship a personal settings file, account cache, contacts, saved media or a private test configuration.

- **Local only**: on for fresh installs. Local camera, music, maps and utility apps work without a developer-controlled relay. To use messaging, ordinary calls, Instacraft and SnapCraft social features, open Settings > Developer Options > Backend > Relay Address. Keep the default NoxPhone+ relay (`tls://nox.ender.best:25600`; typing `nox.ender.best` also reaches it) or enter another relay (an address without `tls://` tries verified TLS first), choose Save and connect, and restart Minecraft after an address change. Connecting to a legacy relay sends traffic unencrypted; prefer a verified TLS endpoint when available. Local only also disables external video/browser fetches.
- **Tablet mode**: off on fresh installations. If migrating an older profile and the phone opens as a tablet, disable Tablet in Settings > Size & Position.
- **Microphone**: off until enabled in Settings > Microphone. Enable it only if you want to send voice or record microphone audio. Choose an input and output device if Auto/default is wrong; microphone test, suppression and talk mode are configurable. Muting or leaving revokes microphone capture. Advanced DFN3 modes are opt-in because they consume extra resources and depend on supported native libraries.
- **Share my server / Nearby public screen**: off. They disclose server presence and limited phone content to nearby users; never necessary for ordinary local use. Nearby screen sharing is restricted to approved non-private apps. Group screen sharing is separately opt-in, not controlled by the nearby setting.
- **UDP next login**: off for compatibility and privacy. Ordinary calls use TCP by default; enable only for a compatible legacy relay and reconnect. TLS/group calls use encrypted TCP, not legacy UDP.
- **Safe Camera**: manual compatibility fallback, with automatic renderer safeguards. Keep normal camera unless you see black screens/crashes; enable Safe Camera when needed. Some secondary-camera effects may be unavailable on unsupported graphics backends.
- **FPS/debug information**: off. Automatic performance chooses a suitable profile; lower it to Performance for struggling devices.

## If something does not work
| Problem | Try first |
|---|---|
| Mod crashes | Confirm Fabric, Java 21, Minecraft 1.21.11 and compatible Fabric API; remove duplicate NoxPhone versions. Test the mod in a separate minimal instance, then add performance mods one by one. Send latest.log and crash report with personal information redacted. |
| Camera black or blurry | Enable Settings > Camera > Safe Camera; temporarily test without shaders/motion blur, or with a supported renderer. Send launcher, GPU, renderer, mod list and logs. Vulkan/mobile support is experimental, not guaranteed. |
| Messages/social feeds unavailable | Check Local only, relay address, restart requirement, login and connection status; try the same relay with the intended contacts. Do not mix relay accounts or bypass TLS verification. |
| Reels stuck or laggy | Retry, test multiple reels and provide latest.log. Existing relay may need an entire clip downloaded first. Slow server responses and corrupt/missing uploads can still fail. |
| Calls have no audio | Enable Microphone only if sending voice; check OS microphone permission, input/output device and volume, test both directions. Try default/Independent input if Simple Voice Chat integration fails. Verify push-to-talk is held if selected. Disable legacy UDP and reconnect if unreliable. |
| Group calls unavailable | Requires the separately upgraded, authenticated TLS relay and every participant's compatible client; old relay/clients cannot use this capability. Make all participants mutual contacts, create a group, tap the call icon and accept the complete roster. |
| Group screen share blank | Both sides must explicitly agree to share/view. Sharer must open Calculator or Clock and wait for transition/notifications to clear. Putting the phone away stops sharing. Private apps, desktop, and camera sharing in groups are not supported here. |
| Videos app does not open or has no sound | Install a compatible optional Rinku/MCEF dependency from its official page, disable Local only if using online playback, check app/device volume; test with and without the optional dependency. Not all browsers/sites/codecs are supported. |
| SnapCraft cannot send | A compatible connected relay and mutual contacts are required. Offline camera and Memories remain usable. Received media is not guaranteed to disappear or be impossible to capture. |

## Known limitations and privacy
Legacy relay media-access, persistence and moderation hardening needs cooperation with the operator. TLS protects the connection to the relay, not against the relay itself; no end-to-end encryption claim. The experimental group protocol and limited sharing must be verified on a private upgraded relay before being advertised as supported. Actual support for all combinations of Sodium, Iris, VulkanMod, motion blur, replay mods and Android Java launchers is not established. Browser playback depends on the optional engine and site policies. No telemetry or contact/media privacy guarantees beyond tested behavior should be claimed.
