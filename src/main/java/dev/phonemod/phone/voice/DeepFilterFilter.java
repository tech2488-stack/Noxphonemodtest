package dev.phonemod.phone.voice;

import com.sun.jna.Native;
import com.sun.jna.Library;
import com.sun.jna.Platform;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;

final class DeepFilterFilter implements SuppressionEngine {
   private static final int BLOCK = 480;
   // SHA-256 of the shipped, path-redacted DLL (see ARTIFACT-VERIFICATION.md), not the original build
   private static final String DLL_HASH = "3388A41174E2AD6AE9AA609ED16DDA1F4969E04E76607DC48C8AD0475932579D";
   private static final String MODEL_HASH = "C94D91F70911001C946E0FABB4AA9ADC37045F45A03B56008CB0C8244CB63616";
   private static final long DLL_SIZE = 38004393L;
   private static final long MODEL_SIZE = 7983136L;
   private static volatile boolean unavailable;
   static volatile String lastError = "not initialized";
   private final float[] input = new float[BLOCK];
   private final float[] output = new float[BLOCK];
   private final short[] result = new short[2 * BLOCK];
   private long state;

   private interface Api extends Library {
      long df_create(String modelPath, float attenuationLimit);
      long df_get_frame_length(long state);
      float df_process_frame(long state, float[] input, float[] output);
      void df_set_atten_lim(long state, float limit);
      void df_free(long state);
   }

   private static class Loader {
      static Api api;
      static {
         try {
            Path dll = Path.of(System.getProperty("java.io.tmpdir"), "noxphone-dfn3-" + DLL_HASH.toLowerCase() + ".dll");
            if (Files.notExists(dll, LinkOption.NOFOLLOW_LINKS)) {
               try (var in = Loader.class.getResourceAsStream("/win32-x86-64/noxphone_df.dll")) {
                  Files.copy(in, dll);
               } catch (java.nio.file.FileAlreadyExistsException concurrentLaunch) {
               }
            }
            if (!Files.isRegularFile(dll, LinkOption.NOFOLLOW_LINKS) || Files.size(dll) != DLL_SIZE || !hash(dll).equals(DLL_HASH.toLowerCase())) {
               throw new SecurityException();
            }
            api = Native.load(dll.toAbsolutePath().toString(), Api.class);
         } catch (Exception e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            throw new ExceptionInInitializerError(e);
         }
      }

      static String hash(Path file) throws Exception {
         MessageDigest digest = MessageDigest.getInstance("SHA-256");
         try (var in = new DigestInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS), digest)) {
            in.transferTo(java.io.OutputStream.nullOutputStream());
         }
         return HexFormat.of().formatHex(digest.digest());
      }
   }

   static boolean supported() {
      return !unavailable && Platform.isWindows() && Platform.isIntel() && Platform.is64Bit();
   }

   static DeepFilterFilter open(int deepFilterLimit) {
      try {
         if (!supported()) return null;
         Path model = Path.of(System.getProperty("java.io.tmpdir"), "noxphone-dfn3-" + MODEL_HASH.toLowerCase() + ".tar.gz");
         if (Files.notExists(model, LinkOption.NOFOLLOW_LINKS)) {
            try (var in = DeepFilterFilter.class.getResourceAsStream("/win32-x86-64/DeepFilterNet3_onnx.tar.gz")) {
               Files.copy(in, model);
            } catch (java.nio.file.FileAlreadyExistsException concurrentLaunch) {
            }
         }
         if (!Files.isRegularFile(model, LinkOption.NOFOLLOW_LINKS) || Files.size(model) != MODEL_SIZE || !Loader.hash(model).equals(MODEL_HASH.toLowerCase())) {
            throw new SecurityException();
         }
         long state = Loader.api.df_create(model.toAbsolutePath().toString(), deepFilterLimit);
         if (state != 0) {
            if (Loader.api.df_get_frame_length(state) == BLOCK) return new DeepFilterFilter(state);
            Loader.api.df_free(state);
         }
      } catch (Exception | LinkageError failed) {
         unavailable = true;
         Throwable root = failed;
         while (root.getCause() != null) root = root.getCause();
         lastError = failed.getClass().getSimpleName() + " / " + root.getClass().getSimpleName() + ": " + root.getMessage();
      }
      unavailable = true;
      return null;
   }

   private DeepFilterFilter(long state) {
      this.state = state;
   }

   void attenuation(float limit) {
      if (state != 0) {
         try {
            Loader.api.df_set_atten_lim(state, limit);
         } catch (RuntimeException | LinkageError failed) {
            unavailable = true;
         }
      }
   }

   @Override
   public String name() {
      return "DeepFilterNet3";
   }

   @Override
   public boolean process(short[] frame) {
      if (frame.length != result.length || state == 0) return false;
      try {
         for (int offset = 0; offset < frame.length; offset += BLOCK) {
            for (int i = 0; i < BLOCK; i++) input[i] = frame[offset + i] / 32768F;
            Loader.api.df_process_frame(state, input, output);
            for (int i = 0; i < BLOCK; i++) {
               if (!Float.isFinite(output[i])) return false;
               result[offset + i] = (short)Math.clamp(Math.round(output[i] * 32768F), -32768, 32767);
            }
         }
         System.arraycopy(result, 0, frame, 0, result.length);
         return true;
      } catch (RuntimeException | LinkageError failed) {
         unavailable = true;
         return false;
      }
   }

   @Override
   public void close() {
      if (state != 0) Loader.api.df_free(state);
      state = 0;
      java.util.Arrays.fill(input, 0);
      java.util.Arrays.fill(output, 0);
      java.util.Arrays.fill(result, (short)0);
   }
}
