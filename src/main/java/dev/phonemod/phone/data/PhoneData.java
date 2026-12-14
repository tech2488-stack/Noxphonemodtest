package dev.phonemod.phone.data;

import com.google.gson.reflect.TypeToken;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;

public final class PhoneData {
   private static PhoneData instance;
   private static String loadedFor;
   public final LinkedHashMap<String, PhoneData.Person> contacts = new LinkedHashMap<>();
   public final LinkedHashMap<String, PhoneData.Person> requests = new LinkedHashMap<>();
   public final LinkedHashMap<String, PhoneData.Person> outgoing = new LinkedHashMap<>();
   public final Map<String, PhoneData.Thread> threads = new HashMap<>();
   public final List<PhoneData.CallEntry> calls = new ArrayList<>();
   private final Path file;

   private PhoneData(Path file) {
      this.file = file;
      PhoneData.Saved s = Json.read(file, (new TypeToken<PhoneData.Saved>() {}).getType(), new PhoneData.Saved());
      if (s.contacts != null) {
         for (PhoneData.Person p : s.contacts) {
            this.contacts.put(p.uuid, p);
         }
      }

      if (s.requests != null) {
         for (PhoneData.Person p : s.requests) {
            this.requests.put(p.uuid, p);
         }
      }

      if (s.outgoing != null) {
         for (PhoneData.Person p : s.outgoing) {
            this.outgoing.put(p.uuid, p);
         }
      }

      if (s.threads != null) {
         this.threads.putAll(s.threads);
      }

      if (s.calls != null) {
         this.calls.addAll(s.calls);
      }
   }

   public static PhoneData get() {
      String me = Minecraft.getInstance().getUser().getProfileId().toString();
      String account = Settings.get().relayFile(me, ".json");
      if (instance == null || !account.equals(loadedFor)) {
         instance = new PhoneData(Json.dir("accounts").resolve(account));
         loadedFor = account;
      }

      return instance;
   }

   public void save() {
      PhoneData.Saved s = new PhoneData.Saved();
      s.contacts = new ArrayList<>(this.contacts.values());
      s.requests = new ArrayList<>(this.requests.values());
      s.outgoing = new ArrayList<>(this.outgoing.values());
      s.threads = new HashMap<>(this.threads);
      s.calls = new ArrayList<>(this.calls);
      Json.writeAsync(this.file, s);
   }

   public PhoneData.Thread thread(String uuid, String name) {
      PhoneData.Thread t = this.threads.computeIfAbsent(uuid, k -> {
         PhoneData.Thread n = new PhoneData.Thread();
         n.uuid = k;
         return n;
      });
      if (name != null) {
         t.name = name;
      }

      if (t.name == null) {
         t.name = this.nameOf(uuid);
      }

      return t;
   }

   public String nameOf(String uuid) {
      PhoneData.Person p = this.contacts.get(uuid);
      if (p != null) {
         return p.name;
      } else {
         PhoneData.Thread t = this.threads.get(uuid);
         return t != null && t.name != null ? t.name : "Unknown";
      }
   }

   public List<PhoneData.Thread> sortedThreads() {
      List<PhoneData.Thread> l = new ArrayList<>();

      for (PhoneData.Thread t : this.threads.values()) {
         if (!t.messages.isEmpty() || t.draft != null && !t.draft.isBlank()) {
            l.add(t);
         }
      }

      sortThreads(l);
      return l;
   }

   static void sortThreads(List<PhoneData.Thread> threads) {
      threads.sort((a, b) -> {
         if (a.pinned != b.pinned) {
            return a.pinned ? -1 : 1;
         }

         return Long.compare(b.last() == null ? 0L : b.last().ts, a.last() == null ? 0L : a.last().ts);
      });
   }

   public int totalUnread() {
      int n = 0;

      for (PhoneData.Thread t : this.threads.values()) {
         n += t.unread;
      }

      return n;
   }

   public List<PhoneData.Person> sortedContacts() {
      List<PhoneData.Person> l = new ArrayList<>(this.contacts.values());
      l.sort((a, b) -> {
         if (a.online != b.online) {
            return a.online ? -1 : 1;
         } else {
            return a.name.compareToIgnoreCase(b.name);
         }
      });
      return l;
   }

   public void logCall(PhoneData.CallEntry e) {
      this.calls.add(0, e);

      while (this.calls.size() > 100) {
         this.calls.remove(this.calls.size() - 1);
      }

      this.save();
   }

   public static final class CallEntry {
      public String uuid;
      public String name;
      public long ts;
      public boolean incoming;
      public boolean video;
      public boolean missed;
      public int seconds;
   }

   public static final class Message {
      public String id;
      public boolean mine;
      public String text = "";
      public long ts;
      public String image;
      public String voice;
      public int voiceMs;
      public int state = 1;
      public String error;
      public String from;
      public String fromName;
      public String video;
      public long videoMs;
      public String replyTo;
      public String emeraldTransferId;
      public long emeraldTransferAmount;
      public Map<String, String> reactions;
   }

   public static final class Person {
      public String uuid;
      public String name;
      public transient boolean online;
      public transient String status;
      public transient long av;

      public Person() {
      }

      public Person(String uuid, String name) {
         this.uuid = uuid;
         this.name = name;
      }

      public UUID id() {
         return UUID.fromString(this.uuid);
      }
   }

   private static final class Saved {
      List<PhoneData.Person> contacts = new ArrayList<>();
      List<PhoneData.Person> requests = new ArrayList<>();
      List<PhoneData.Person> outgoing = new ArrayList<>();
      Map<String, PhoneData.Thread> threads = new HashMap<>();
      List<PhoneData.CallEntry> calls = new ArrayList<>();
   }

   public static final class Thread {
      public String uuid;
      public String name;
      public List<PhoneData.Message> messages = new ArrayList<>();
      public int unread;
      public long readUpTo;
      public long readAt;
      public String draft = "";
      public transient long typingUntil;
      public List<String> members;
      public boolean pinned;

      public boolean group() {
         return this.members != null;
      }

      public PhoneData.Message last() {
         return this.messages.isEmpty() ? null : this.messages.get(this.messages.size() - 1);
      }
   }
}
