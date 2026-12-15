package dev.phonemod.phone.voice;

import com.sun.jna.Native;
import com.sun.jna.Platform;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;

final class NeuralFilter implements SuppressionEngine {
   private static final int BLOCK = 480;
   // SHA-256 of the shipped, path-redacted DLL (see ARTIFACT-VERIFICATION.md), not the original build
   private static final String HASH = "ecd0514e44ca488181f8f0d3f60177d05f694a6005cbf7682f0742109dca495d";
   private static volatile boolean unavailable;
   private final float[] input = new float[BLOCK];
   private final float[] output = new float[BLOCK];
   private final short[] result = new short[2 * BLOCK];
   private long state;

   private static class Api {
      static {
         try {
            // Windows locks a loaded DLL. Reuse a verified copy across launches.
            var file = Path.of(System.getProperty("java.io.tmpdir"), "noxphone-" + HASH + ".dll");
            if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) {
               try (var in = Api.class.getResourceAsStream("/win32-x86-64/noxphone_nn.dll")) {
                  Files.copy(in, file);
               } catch (java.nio.file.FileAlreadyExistsException concurrentLaunch) {
                  // Verify the other client's copy below.
               }
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) != 2094592L) throw new SecurityException();
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = new DigestInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS), digest)) {
               in.transferTo(java.io.OutputStream.nullOutputStream());
            }
            if (!HASH.equals(HexFormat.of().formatHex(digest.digest()))) throw new SecurityException();
            Native.register(Api.class, file.toAbsolutePath().toString());
         } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
         }
      }

      static native int rnnoise_get_frame_size();
      static native long rnnoise_create(long model);
      static native float rnnoise_process_frame(long state, float[] output, float[] input);
      static native void rnnoise_destroy(long state);
   }

   static boolean supported() {
      return !unavailable && Platform.isWindows() && Platform.isIntel() && Platform.is64Bit();
   }

   static NeuralFilter open() {
      try {
         if (!supported()) return null;
         if (Api.rnnoise_get_frame_size() == BLOCK) {
            NeuralFilter filter = new NeuralFilter();
            filter.state = Api.rnnoise_create(0);
            if (filter.state != 0) return filter;
         }
      } catch (RuntimeException | LinkageError failed) {
         // Native loading can be blocked by the launcher or OS.
      }
      unavailable = true;
      return null;
   }

   private float probability;

   @Override
   public String name() {
      return "nnnoiseless";
   }

   @Override
   public float speechProbability() {
      return probability;
   }

   @Override
   public boolean process(short[] frame) {
      if (frame.length != result.length || state == 0) return false;
      float speech = 0;
      try {
         for (int offset = 0; offset < frame.length; offset += BLOCK) {
            for (int i = 0; i < BLOCK; i++) input[i] = frame[offset + i];
            float p = Api.rnnoise_process_frame(state, output, input);
            if (!Float.isFinite(p)) return false;
            speech = Math.max(speech, p);
            for (int i = 0; i < BLOCK; i++) {
               if (!Float.isFinite(output[i])) return false;
               result[offset + i] = (short)Math.clamp(Math.round(output[i]), -32768, 32767);
            }
         }
         System.arraycopy(result, 0, frame, 0, result.length);
         probability = speech;
         return true;
      } catch (RuntimeException | LinkageError failed) {
         unavailable = true;
         return false;
      }
   }

   @Override
   public void close() {
      if (state != 0) Api.rnnoise_destroy(state);
      state = 0;
      java.util.Arrays.fill(input, 0);
      java.util.Arrays.fill(output, 0);
      java.util.Arrays.fill(result, (short)0);
   }
}
