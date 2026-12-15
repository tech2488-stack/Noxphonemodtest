package dev.phonemod.phone.media;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.phonemod.phone.render.BackView;
import dev.phonemod.phone.render.SelfieView;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

public final class ViewCapture {
   private static final List<ViewCapture.Feed> FEEDS = new CopyOnWriteArrayList<>();
   private record PhotoRequest(float aspect, float crop, Consumer<Images.Pixels> sink, Runnable failed, long requestedAt, long generation) {}
   private static volatile PhotoRequest photoRequest;
   private static volatile long photoGeneration;
   private static volatile boolean busy;
   private static long lastFrameNanos;
   private static volatile boolean bgBusy;
   private static long lastBg;

   private ViewCapture() {
   }

   public static ViewCapture.Feed open(int width, int height, int fps, Consumer<Images.Pixels> sink) {
      ViewCapture.Feed f = new ViewCapture.Feed(width, height, fps, sink);
      FEEDS.add(f);
      return f;
   }

   public static void close(ViewCapture.Feed f) {
      if (f != null) {
         f.active = false;
         FEEDS.remove(f);
      }
   }

   public static void takePhoto(Consumer<Images.Pixels> sink) {
      takePhoto(0.5625F, 1.0F, sink);
   }

   public static void takePhoto(float aspect, float crop, Consumer<Images.Pixels> sink) {
      takePhoto(aspect, crop, sink, () -> {});
   }

   public static void takePhoto(float aspect, float crop, Consumer<Images.Pixels> sink, Runnable failed) {
      photoRequest = new PhotoRequest(aspect, Math.clamp(crop, 0.05F, 1.0F), sink, failed, System.nanoTime(), ++photoGeneration);
   }

   public static void cancelPhoto() {
      ++photoGeneration;
      photoRequest = null;
   }

   private static void fail(PhotoRequest request) {
      if (request != null && request.generation == photoGeneration) request.failed.run();
   }

   public static boolean worldFeed() {
      return !FEEDS.isEmpty() && !SelfieView.active();
   }

   public static void frame() {
      if (photoRequest == null && FEEDS.isEmpty() && !SelfieView.active()) return;
      long nanos = System.nanoTime();
      if (nanos - lastFrameNanos >= 2000000L) {
         lastFrameNanos = nanos;
         Minecraft mc = Minecraft.getInstance();
         long now = System.currentTimeMillis();
         boolean selfie = SelfieView.active();
         if (selfie && !SelfieView.real() && !bgBusy && now - lastBg > 400L) {
            lastBg = now;
            bgBusy = true;

            try {
               //? if >=26.2 {
               /*Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> Images.WORKER.submit(() -> {
               *///?} else {
               Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> Images.WORKER.submit(() -> {
               //?}
                  try {
                     SelfieView.setBackground(sample(image, 27, 48));
                  } finally {
                     image.close();
                     bgBusy = false;
                  }
               }));
            } catch (Throwable var16) {
               bgBusy = false;
            }
         }

         if (!busy) {
            PhotoRequest pending = photoRequest;
            if (pending != null && nanos - pending.requestedAt > 3_000_000_000L) {
               photoRequest = null;
               fail(pending);
               pending = null;
            }
            final PhotoRequest photo = pending;
            boolean due = photo != null;

            for (ViewCapture.Feed f : FEEDS) {
               if (f.active && now - f.last >= f.intervalMs) {
                  due = true;
               }
            }

            if (due && (!selfie || SelfieView.ready())) {
               boolean back = !selfie && BackView.active() && BackView.ready();
               //? if >=26.2 {
               /*RenderTarget source = selfie ? SelfieView.target() : (back ? BackView.target() : mc.gameRenderer.mainRenderTarget());
               *///?} else {
               RenderTarget source = selfie ? SelfieView.target() : (back ? BackView.target() : mc.getMainRenderTarget());
               //?}
               busy = true;
               photoRequest = null;
               List<ViewCapture.Feed> feeds = FEEDS.stream().filter(fx -> fx.active && now - fx.last >= fx.intervalMs).toList();

               for (ViewCapture.Feed fx : feeds) {
                  fx.last = now;
               }

               try {
                  Screenshot.takeScreenshot(source, image -> Images.WORKER.submit(() -> {
                     try {
                        for (ViewCapture.Feed fx : feeds) {
                           if (fx.active) {
                              fx.sink.accept(sample(image, fx.width, fx.height, fx.crop));
                           }
                        }

                        if (photo != null && photo.generation == photoGeneration) {
                           float aspect = photo.aspect, pcrop = photo.crop;
                           int iw = image.getWidth();
                           int ih = image.getHeight();
                           int w = Math.min(iw, Math.round(ih * aspect));
                           int h = Math.min(ih, Math.round(w / aspect));
                           float scale = Math.min(1.0F, Math.max(pcrop, 0.5F));
                           Images.Pixels pixels = sample(image, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), pcrop);
                           if (photo.generation == photoGeneration) photo.sink.accept(pixels);
                        }
                     } catch (Throwable var13) {
                        fail(photo);
                        System.err.println("[phone] capture failed: " + var13);
                     } finally {
                        image.close();
                        busy = false;
                     }
                  }));
               } catch (Throwable var15) {
                  busy = false;
                  fail(photo);
               }
            }
         }
      }
   }

   public static Images.Pixels sample(NativeImage img, int w, int h) {
      return sample(img, w, h, 1.0F);
   }

   static Images.Pixels sample(NativeImage img, int w, int h, float crop) {
      int iw = img.getWidth();
      int ih = img.getHeight();
      float aspect = (float)w / h;
      int cw = Math.min(iw, Math.round(ih * aspect));
      int ch = Math.min(ih, Math.round(cw / aspect));
      cw = Math.max(1, Math.round(cw * crop));
      ch = Math.max(1, Math.round(ch * crop));
      int x0 = (iw - cw) / 2;
      int y0 = (ih - ch) / 2;
      int[] out = new int[w * h];
      float sx = (float)cw / w;
      float sy = (float)ch / h;
      int stepX = Math.max(1, (int)sx);
      int stepY = Math.max(1, (int)sy);
      int maxX = x0 + cw - 1;
      int maxY = y0 + ch - 1;

      for (int y = 0; y < h; y++) {
         int py = y0 + (int)(y * sy);

         for (int x = 0; x < w; x++) {
            int px = x0 + (int)(x * sx);
            int r = 0;
            int gg = 0;
            int bb = 0;
            int n = 0;

            for (int dy = 0; dy < stepY; dy++) {
               int yy = Math.min(maxY, py + dy);

               for (int dx = 0; dx < stepX; dx++) {
                  int c = img.getPixel(Math.min(maxX, px + dx), yy);
                  r += c >> 16 & 0xFF;
                  gg += c >> 8 & 0xFF;
                  bb += c & 0xFF;
                  n++;
               }
            }

            out[y * w + x] = 0xFF000000 | r / n << 16 | gg / n << 8 | bb / n;
         }
      }

      return new Images.Pixels(out, w, h);
   }

   public static final class Feed {
      public final int width;
      public final int height;
      public final long intervalMs;
      final Consumer<Images.Pixels> sink;
      long last;
      public volatile boolean active = true;
      public volatile float crop = 1.0F;

      public Feed(int width, int height, int fps, Consumer<Images.Pixels> sink) {
         this.width = width;
         this.height = height;
         this.intervalMs = 1000L / fps;
         this.sink = sink;
      }
   }
}
