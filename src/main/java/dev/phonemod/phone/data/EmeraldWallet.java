package dev.phonemod.phone.data;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class EmeraldWallet {
   private static final long MAX_CREDITS = 1_000_000_000L;
   private static final long PRACTICE_TOP_UP = 500L;
   private static final Path FILE = Json.dir().resolve("emerald-wallet.json");
   private static final State STATE = load();

   private EmeraldWallet() {
   }

   public static long credits() {
      return STATE.credits;
   }

   public static List<String> activity() {
      return List.copyOf(STATE.activity);
   }

   public static boolean change(long delta, String description) {
      if (delta < 0) {
         if (delta == Long.MIN_VALUE) return false;
         long debit = -delta;
         if (STATE.credits < debit) return false;
      }
      long next = delta < 0 ? STATE.credits + delta
         : delta > MAX_CREDITS - STATE.credits ? MAX_CREDITS : STATE.credits + delta;
      if (next == STATE.credits) return false;
      STATE.credits = next;
      STATE.activity.add(0, description);
      if (STATE.activity.size() > 20) STATE.activity.remove(STATE.activity.size() - 1);
      Json.writeAsync(FILE, STATE);
      return true;
   }

   public static boolean addPracticeCredits() {
      return change(PRACTICE_TOP_UP, "Added 500 practice credits");
   }

   private static State load() {
      State state = Json.read(FILE, State.class, null);
      if (state == null) {
         state = new State();
         Json.writeAsync(FILE, state);
      }
      state.credits = Math.clamp(state.credits, 0L, MAX_CREDITS);
      if (state.activity == null) state.activity = new ArrayList<>();
      return state;
   }

   private static final class State {
      private long credits = 1_000L;
      private List<String> activity = new ArrayList<>();
   }
}
