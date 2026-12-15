package dev.phonemod.phone;

import dev.phonemod.phone.api.App;
import dev.phonemod.phone.apps.CallApp;
import dev.phonemod.phone.apps.HomeApp;
import dev.phonemod.phone.apps.LockApp;
import dev.phonemod.phone.apps.StatsApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.Settings;
import dev.phonemod.phone.ui.ControlCenter;
import dev.phonemod.phone.ui.PhoneScreen;
import dev.phonemod.phone.media.MusicPlayer;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import dev.phonemod.phone.ui.Switcher;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class Phone {
   private static final Phone INSTANCE = new Phone();
   private Phone.Mode mode = Phone.Mode.AWAY;
   public float out;
   public float outPrev;
   private final Deque<App> stack = new ArrayDeque<>();
   private final Map<String, App> apps = new LinkedHashMap<>();
   private final Set<String> storeApps = new HashSet<>();
   public final HomeApp home = new HomeApp();
   public final LockApp lock = new LockApp();
   private boolean locked = true;
   private final List<Phone.Banner> banners = new ArrayList<>();
   private final List<Phone.Banner> hudBanners = new ArrayList<>();
   private volatile boolean dirty;
   private int lastMinute;
   public float openAnim = 1.0F;
   public float openAnimPrev = 1.0F;
   public float focus;
   public float focusPrev;
   private boolean landscape;
   public float land;
   public float landPrev;
   private float landVel;
   private float outVel;
   private float focusVel;
   private App lastVisible;
   private final List<App> recents = new ArrayList<>();
   public static float unlockFrom;
   public Phone.Anim anim = Phone.Anim.NONE;
   public long animStart;
   public App animApp;
   public float[] animRect;
   public static final long ANIM_MS = 360L;

   public static Phone get() {
      return INSTANCE;
   }

   public boolean landscapeWanted() {
      return this.landscape;
   }

   public void toggleLandscape() {
      this.landscape = !this.landscape;
      App cur = this.current();
      if (this.landscape && (cur == null || !cur.supportsLandscape())) {
         this.notify("Landscape", "Turns sideways in apps that support it", null, "settings", null);
      }
   }

   public boolean landscapeTarget() {
      App cur = this.current();
      return this.landscape && this.mode != Phone.Mode.AWAY && cur != null && cur.supportsLandscape() && !Switcher.isOpen() && !ControlCenter.active();
   }

   public boolean landscapeUI() {
      return this.land > 0.5F && this.landscapeTarget();
   }

   public List<App> recents() {
      return this.recents;
   }

   public void openDirect(App app) {
      this.open(app);
      this.anim = Phone.Anim.NONE;
      this.openAnim = this.openAnimPrev = 1.0F;
   }

   public void goHomeDirect() {
      this.goHome();
      this.anim = Phone.Anim.NONE;
   }

   public void removeRecent(App app) {
      this.recents.remove(app);
      this.stack.remove(app);
   }

   public float animProgress() {
      if (this.anim == Phone.Anim.NONE) {
         return 1.0F;
      } else {
         float t = (float)(System.nanoTime() - this.animStart) / 1000000.0F / 360.0F;
         if (t >= 1.0F) {
            this.anim = Phone.Anim.NONE;
            return 1.0F;
         } else {
            return t;
         }
      }
   }

   private void startAnim(Phone.Anim a, App app) {
      this.anim = a;
      this.animApp = app;
      this.animRect = app == null ? null : this.home.iconRect(app.id());
      this.animStart = System.nanoTime();
   }

   private Phone() {
   }

   public void register(App app, boolean store) {
      this.apps.put(app.id(), app);
      if (store) {
         this.storeApps.add(app.id());
      }
   }

   public Collection<App> allApps() {
      return this.apps.values();
   }

   public App app(String id) {
      return this.apps.get(id);
   }

   public boolean isStoreApp(String id) {
      return this.storeApps.contains(id);
   }

   public boolean installed(String id) {
      return !this.storeApps.contains(id) || Settings.get().installed.contains(id);
   }

   public List<App> homeApps() {
      List<App> l = new ArrayList<>();

      for (App a : this.apps.values()) {
         if (this.installed(a.id())) {
            l.add(a);
         }
      }

      return l;
   }

   public App current() {
      if (this.locked && Settings.get().lockScreen) {
         return this.lock;
      } else {
         return (App)(this.stack.isEmpty() ? this.home : this.stack.peek());
      }
   }

   public void open(App app) {
      if (app != null) {
         CallManager cm = CallManager.get();
         if (cm.busy() && cm.state() != CallManager.State.ENDED && (app.id().equals("phone") || app.id().equals("facetime"))) {
            app = CallApp.INSTANCE;
         }

         boolean fromHome = this.current() == this.home;
         this.unlock();
         App cur = this.stack.peek();
         if (cur != app) {
            this.stack.remove(app);
            this.stack.push(app);
            if (app != this.home && app != this.lock) {
               this.recents.remove(app);
               this.recents.add(0, app);

               while (this.recents.size() > 8) {
                  this.recents.remove(this.recents.size() - 1);
               }
            }

            if (fromHome && this.anim != Phone.Anim.UNLOCK) {
               this.startAnim(Phone.Anim.OPEN, app);
               Sounds.play(Sounds.OPEN, 1.0F, 0.35F);
            } else {
               this.openAnim = this.openAnimPrev = 0.0F;
            }
         }
      }
   }

   public void open(String id) {
      this.open(this.apps.get(id));
   }

   public void goHome() {
      App cur = this.stack.peek();
      this.stack.clear();
      if (cur != null && !this.locked()) {
         this.startAnim(Phone.Anim.CLOSE, cur);
         Sounds.play(Sounds.CLOSE);
      }
   }

   public boolean back() {
      if (ControlCenter.active()) {
         ControlCenter.close();
         return true;
      } else if (Switcher.isOpen()) {
         Switcher.close(this.current() == this.home ? null : this.current());
         return true;
      } else {
         App cur = this.current();
         if (cur == this.lock || cur == this.home) {
            return false;
         } else if (cur.back()) {
            return true;
         } else {
            this.stack.pop();
            if (this.stack.isEmpty()) {
               this.startAnim(Phone.Anim.CLOSE, cur);
               Sounds.play(Sounds.CLOSE);
            } else {
               this.openAnim = this.openAnimPrev = 0.0F;
            }

            return true;
         }
      }
   }

   public boolean isOpen(App app) {
      return this.current() == app;
   }

   public void lock() {
      this.locked = true;
   }

   public void unlock() {
      this.unlock(0.0F);
   }

   public void unlock(float from) {
      unlockFrom = from;
      if (this.locked() && this.mode != Phone.Mode.AWAY) {
         this.startAnim(Phone.Anim.UNLOCK, null);
         Sounds.play(Sounds.UNLOCK);
      }

      this.locked = false;
   }

   public boolean locked() {
      return this.locked && Settings.get().lockScreen;
   }

   public Phone.Mode mode() {
      return this.mode;
   }

   private ClientPacketListener session;

   void joined(ClientPacketListener handler) {
      this.session = handler;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) StatsApp.resetSession(mc.player.getStats());
   }

   public boolean inWorld() {
      Minecraft mc = Minecraft.getInstance();
      //? if >=26.2 {
      /*return !(mc.gui.screen() instanceof TitleScreen || mc.gui.screen() instanceof ConnectScreen
         || mc.gui.screen() instanceof LevelLoadingScreen || mc.gui.screen() instanceof DisconnectedScreen)
      *///?} else {
      return !(mc.screen instanceof TitleScreen || mc.screen instanceof ConnectScreen
         || mc.screen instanceof LevelLoadingScreen || mc.screen instanceof DisconnectedScreen)
      //?}
         && this.session != null && this.session == mc.getConnection() && this.session.getConnection().isConnected()
         && mc.level != null && mc.player != null && mc.gameMode != null && (mc.hasSingleplayerServer() || mc.getCurrentServer() != null);
   }

   void leaveWorld() {
      this.session = null;
      dev.phonemod.phone.media.ViewCapture.cancelPhoto();
      dev.phonemod.phone.media.VoiceNotes.stopPlaying();
      if (MusicPlayer.current() != null) MusicPlayer.stop();
      Switcher.cancel();
      CallManager.get().hangUp();
      CallManager.get().relayLost();
      this.mode = Mode.AWAY;
      this.out = this.outPrev = this.outVel = 0;
      this.land = this.landPrev = this.landVel = 0;
      this.focus = this.focusPrev = this.focusVel = 0;
      this.anim = Anim.NONE;
      this.animApp = null;
      this.locked = true;
      this.show(null);
      dev.phonemod.phone.media.VoiceNotes.cancel();
      this.stack.clear();
      Minecraft mc = Minecraft.getInstance();
      //? if >=26.2 {
      /*if (mc.gui.screen() instanceof PhoneScreen) mc.gui.setScreen(null);
      *///?} else {
      if (mc.screen instanceof PhoneScreen) mc.setScreen(null);
      //?}
   }

   public boolean visible() {
      return (this.mode != Phone.Mode.AWAY || this.out > 0.001F) && this.inWorld();
   }

   /** True while open/close, landscape or focus motion is still settling. */
   public boolean settling() {
      return this.anim != Phone.Anim.NONE || Math.abs(this.outVel) > 0.002F
         || Math.abs(this.landVel) > 0.002F || Math.abs(this.focusVel) > 0.002F;
   }

   /** Marks screen content changed so the renderer repaints once (event-driven rendering). */
   public void dirty() {
      this.dirty = true;
   }

   public boolean takeDirty() {
      boolean d = this.dirty;
      this.dirty = false;
      return d;
   }

   public void takeOut() {
      if (!this.inWorld()) return;
      if (this.mode == Phone.Mode.AWAY) {
         this.mode = Phone.Mode.HELD;
         this.locked = true;
         playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.6F, 0.6F);
      }
   }

   public void putAway() {
      Switcher.cancel();
      Minecraft mc = Minecraft.getInstance();
      //? if >=26.2 {
      /*if (mc.gui.screen() instanceof PhoneScreen) {
         mc.gui.setScreen(null);
      *///?} else {
      if (mc.screen instanceof PhoneScreen) {
         mc.setScreen(null);
      //?}
      }

      if (this.mode != Phone.Mode.AWAY) {
         CallManager.get().phoneAway();
         playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.2F, 0.5F);
         Sounds.play(Sounds.LOCK, 1.0F, 0.7F);
      }

      this.mode = Phone.Mode.AWAY;
   }

   public void focus() {
      if (!this.inWorld()) return;
      this.takeOut();
      this.mode = Phone.Mode.FOCUS;
      Minecraft mc = Minecraft.getInstance();
      //? if >=26.2 {
      /*if (!(mc.gui.screen() instanceof PhoneScreen)) {
         mc.gui.setScreen(new PhoneScreen());
      *///?} else {
      if (!(mc.screen instanceof PhoneScreen)) {
         mc.setScreen(new PhoneScreen());
      //?}
      }
   }

   public void cursor() {
      if (!this.inWorld()) return;
      this.takeOut();
      Minecraft mc = Minecraft.getInstance();
      //? if >=26.2 {
      /*if (!(mc.gui.screen() instanceof PhoneScreen)) {
         mc.gui.setScreen(new PhoneScreen());
      *///?} else {
      if (!(mc.screen instanceof PhoneScreen)) {
         mc.setScreen(new PhoneScreen());
      //?}
      }
   }

   public void unfocused() {
      if (this.mode == Phone.Mode.FOCUS) {
         this.mode = Phone.Mode.HELD;
      }
   }

   private void show(App vis) {
      if (vis == this.lastVisible) return;
      if (this.lastVisible != null) this.lastVisible.onClose();
      this.lastVisible = vis;
      if (vis != null) vis.onOpen();
      this.dirty();
   }

   public void tick() {
      if ((this.mode != Mode.AWAY || this.lastVisible != null) && !this.inWorld()) this.putAway();
      if (!this.banners.isEmpty() && this.banners.removeIf(Phone.Banner::expired)) this.dirty();
      if (!this.hudBanners.isEmpty() && this.hudBanners.removeIf(Phone.Banner::expired)) this.dirty();
      if (this.mode == Mode.AWAY && this.lastVisible == null && this.out == 0 && this.outPrev == 0 && this.outVel == 0
         && this.land == 0 && this.landPrev == 0 && this.focus == 0 && this.focusPrev == 0 && this.openAnimPrev == 1) return;

      this.outPrev = this.out;
      float target = this.mode == Phone.Mode.AWAY ? 0.0F : 1.0F;
      this.outVel = this.outVel * 0.52F + (target - this.out) * 0.3F;
      this.out = Math.max(0.0F, this.out + this.outVel);
      if (Math.abs(target - this.out) < 0.002F && Math.abs(this.outVel) < 0.002F) {
         this.out = target;
         this.outVel = 0.0F;
      }

      this.openAnimPrev = this.openAnim;
      this.openAnim = Math.min(1.0F, this.openAnim + 0.25F);
      this.focusPrev = this.focus;
      float ft = this.mode == Phone.Mode.FOCUS ? 1.0F : 0.0F;
      this.landPrev = this.land;
      float lt = this.landscapeTarget() ? 1.0F : 0.0F;
      this.landVel = this.landVel * 0.5F + (lt - this.land) * 0.3F;
      this.land = Math.max(-0.05F, Math.min(1.05F, this.land + this.landVel));
      if (Math.abs(lt - this.land) < 0.002F && Math.abs(this.landVel) < 0.002F) {
         this.land = lt;
         this.landVel = 0.0F;
      }

      this.focusVel = this.focusVel * 0.5F + (ft - this.focus) * 0.33F;
      this.focus = Math.max(-0.05F, this.focus + this.focusVel);
      if (Math.abs(ft - this.focus) < 0.002F && Math.abs(this.focusVel) < 0.002F) {
         this.focus = ft;
         this.focusVel = 0.0F;
      }

      App vis = this.mode == Phone.Mode.AWAY ? null : this.current();
      int minute = (int)(System.currentTimeMillis() / 60000L);
      if (minute != this.lastMinute) {
         this.lastMinute = minute;
         this.dirty();
      }

      this.show(vis);
      if (vis != null) {
         vis.tick();
      }
   }

   public List<Phone.Banner> banners() {
      return this.banners;
   }

   public List<Phone.Banner> hudBanners() {
      return this.hudBanners;
   }

   public void notify(String title, String body, UUID face, String appId, Runnable onClick) {
      this.dirty();
      Phone.Banner b = new Phone.Banner(title, body, face, appId, onClick, 4500L);
      if (Settings.get().dnd == 2) {
         this.lock.addNotification(b);
      } else {
         this.banners.add(0, b);

         while (this.banners.size() > 3) {
            this.banners.remove(this.banners.size() - 1);
         }

         if (this.mode == Phone.Mode.AWAY && Settings.get().notifyWhenAway) {
            this.hudBanners.add(0, b);

            while (this.hudBanners.size() > 3) {
               this.hudBanners.remove(this.hudBanners.size() - 1);
            }
         }

         this.lock.addNotification(b);
         Sounds.notifySound(1.0F);
      }
   }

   public void dismissBanner(Phone.Banner b) {
      this.banners.remove(b);
      this.hudBanners.remove(b);
   }

   public static void playSound(SoundEvent sound, float pitch, float volume) {
      if (Settings.get().sounds) {
         //? if >=26.4 {
         /*Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(sound), pitch, volume));
         *///?} else {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
         //?}
      }
   }

   public static enum Anim {
      NONE,
      OPEN,
      CLOSE,
      UNLOCK;
   }

   public static final class Banner {
      public final String title;
      public final String body;
      public final UUID face;
      public final String appId;
      public final Runnable onClick;
      public final long created = System.currentTimeMillis();
      public final long duration;

      public Banner(String title, String body, UUID face, String appId, Runnable onClick, long duration) {
         this.title = title;
         this.body = body;
         this.face = face;
         this.appId = appId;
         this.onClick = onClick;
         this.duration = duration;
      }

      public float age() {
         return (float)(System.currentTimeMillis() - this.created) / 1000.0F;
      }

      public boolean expired() {
         return System.currentTimeMillis() - this.created > this.duration;
      }
   }

   public static enum Mode {
      AWAY,
      HELD,
      FOCUS;
   }
}
