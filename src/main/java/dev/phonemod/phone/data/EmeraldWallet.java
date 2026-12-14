package dev.phonemod.phone.data;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class EmeraldWallet {
   private static final long MAX_CREDITS = 1_000_000_000L;
   public static final long MAX_TRANSFER = 1_000_000L;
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
      return change(PRACTICE_TOP_UP, "Added 500 Emeralds");
   }

   private static State load() {
      State state = Json.read(FILE, State.class, null);
      if (state == null) {
         state = new State();
         Json.writeAsync(FILE, state);
      }
      state.credits = Math.clamp(state.credits, 0L, MAX_CREDITS);
      if (state.activity == null) state.activity = new ArrayList<>();
      if (state.receivedTransfers == null) state.receivedTransfers = new HashSet<>();
      if (state.refundedTransfers == null) state.refundedTransfers = new HashSet<>();
      return state;
   }

   public static boolean receiveTransfer(String id, long amount, String sender) {
      if (!validTransfer(id, amount) || STATE.receivedTransfers.contains(id)
         || STATE.credits > MAX_CREDITS - amount) return false;
      STATE.receivedTransfers.add(id);
      STATE.credits += amount;
      addActivity("Received " + amount + " Emeralds from " + sender);
      save();
      return true;
   }

   public static boolean refundTransfer(String id, long amount, String recipient) {
      if (!validTransfer(id, amount) || !STATE.refundedTransfers.add(id)) return false;
      STATE.credits = amount > MAX_CREDITS - STATE.credits ? MAX_CREDITS : STATE.credits + amount;
      addActivity("Returned " + amount + " Emeralds sent to " + recipient);
      save();
      return true;
   }

   private static boolean validTransfer(String id, long amount) {
      return id != null && id.length() <= 36 && amount > 0 && amount <= MAX_TRANSFER;
   }

   private static void addActivity(String description) {
      STATE.activity.add(0, description);
      if (STATE.activity.size() > 20) STATE.activity.remove(STATE.activity.size() - 1);
   }

   private static void save() {
      Json.writeAsync(FILE, STATE);
   }

   private static final class State {
      private long credits = 1_000L;
      private List<String> activity = new ArrayList<>();
      private Set<String> receivedTransfers = new HashSet<>();
      private Set<String> refundedTransfers = new HashSet<>();
   }
}
