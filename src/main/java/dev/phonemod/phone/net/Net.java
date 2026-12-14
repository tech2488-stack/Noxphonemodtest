package dev.phonemod.phone.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.apps.MessagesApp;
import dev.phonemod.phone.call.CallManager;
import dev.phonemod.phone.data.PhoneData;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.media.Avatars;
import dev.phonemod.phone.media.Images;
import dev.phonemod.phone.media.MediaLimits;
import dev.phonemod.phone.media.Photos;
import dev.phonemod.phone.media.Video;
import dev.phonemod.phone.media.VoiceNotes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;

public final class Net {
   private static final String EMERALD_MARKER = "\u2063phone-emerald-payment-v1:";
   public static String relayVersion;
   public static boolean welcomed;
   public static String addResult;
   public static boolean addResultOk;
   private static final Map<String, Long> typingSent = new HashMap<>();
   private static final Map<String, Long> readSent = new HashMap<>();
   public static final Map<String, String> memberNames = new HashMap<>();

   private Net() {
   }

   public static boolean relayAtLeast(String v) {
      if (relayVersion == null) {
         return false;
      } else {
         String[] a = relayVersion.split("\\.");
         String[] b = v.split("\\.");

         for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? parse(a[i]) : 0;
            int y = i < b.length ? parse(b[i]) : 0;
            if (x != y) {
               return x > y;
            }
         }

         return true;
      }
   }

   private static int parse(String s) {
      try {
         return Integer.parseInt(s.replaceAll("[^0-9]", ""));
      } catch (Exception var2) {
         return 0;
      }
   }

   public static void handle(Frames.Frame f) {
      PhoneData d = PhoneData.get();
      String var2 = f.type();
      switch (var2) {
         case "roles":
            Roles.handle(f);
            Phone.get().dirty();
            break;
         case "welcome":
            Roles.clear();
            relayVersion = f.str("relayVersion");
            welcomed = true;
            Set<String> before = new HashSet<>(d.contacts.keySet());
            d.contacts.clear();

            for (JsonElement e : f.json().getAsJsonArray("contacts")) {
               put(d.contacts, e.getAsJsonObject());
            }

            before.removeAll(d.contacts.keySet());
            if (!before.isEmpty()) {
               JsonObject r = RelayClient.msg("restore");
               JsonArray arr = new JsonArray();

               for (String u : before) {
                  arr.add(u);
               }

               r.add("uuids", arr);
               RelayClient.get().send(r, null);
            }

            d.requests.clear();

            for (JsonElement e : f.json().getAsJsonArray("requests")) {
               put(d.requests, e.getAsJsonObject());
            }

            d.outgoing.clear();

            for (JsonElement e : f.json().getAsJsonArray("outgoing")) {
               put(d.outgoing, e.getAsJsonObject());
            }

            d.save();
            break;
         case "disconnected": {
            Roles.clear();
            welcomed = false;
            readSent.clear();
            typingSent.clear();
            relayVersion = null;
            MediaClient.disconnect();
            GramClient.disconnect();
            SnapClient.disconnect();
            for (PhoneData.Person p : d.contacts.values()) {
               p.online = false;
            }

            CallManager.get().relayLost();
            break;
         }
         case "presence": {
            JsonObject o = f.json();
            PhoneData.Person p = d.contacts.get(o.get("uuid").getAsString());
            if (p != null) {
               p.online = o.get("online").getAsBoolean();
               p.status = o.has("status") ? o.get("status").getAsString() : null;
               p.name = o.get("name").getAsString();
            }

            Avatars.version(o.get("uuid").getAsString(), o.has("av") ? o.get("av").getAsLong() : 0L);
            break;
         }
         case "request": {
            PhoneData.Person p = person(f.json().getAsJsonObject("from"));
            d.requests.put(p.uuid, p);
            d.save();
            Phone.get().notify(p.name, "Wants to add you as a contact", p.id(), "contacts", () -> Phone.get().open("contacts"));
            break;
         }
         case "add_result":
            addResultOk = f.bool("ok");
            if (addResultOk) {
               PhoneData.Person px = person(f.json().getAsJsonObject("person"));
               d.outgoing.put(px.uuid, px);
               d.save();
               addResult = "Request sent to " + px.name;
            } else {
               addResult = f.str("text");
            }
            break;
         case "contact_added": {
            PhoneData.Person p = person(f.json().getAsJsonObject("person"));
            boolean wasOutgoing = d.outgoing.remove(p.uuid) != null;
            d.requests.remove(p.uuid);
            d.contacts.put(p.uuid, p);
            d.save();
            if (wasOutgoing) {
               Phone.get().notify(p.name, "Accepted your contact request", p.id(), "contacts", () -> Phone.get().open("contacts"));
            }

            addResult = null;
            break;
         }
         case "contact_removed":
            d.contacts.remove(f.str("uuid"));
            d.save();
            break;
         case "msg":
            incoming(f);
            break;
         case "sent":
            String id = f.str("id");
            if (id != null && !id.isBlank()) {
               for (PhoneData.Thread tx : d.threads.values()) {
                  if (acknowledge(tx, id, f.bool("ok"), f.str("text"))) {
                     d.save();
                     break;
                  }
               }
            }
            break;
         case "error":
            Phone.get().notify("Phone", f.str("text"), null, "settings", null);
            break;
         case "pg_offer":
         case "pg_ready":
         case "pg_end":
         case "pg_screen_offer":
         case "pg_screen_view":
         case "pg_screen_stop":
         case "ring":
         case "ringing":
         case "adding":
         case "joined":
         case "answered":
         case "call_fail":
         case "hangup":
            CallManager.get().handle(f);
            break;
         case "cstate":
            CallManager.get().handle(f);
            break;
         case "typing":
            PhoneData.Thread tx = d.threads.get(f.str("from"));
            if (tx == null) {
               tx = d.thread(f.str("from"), null);
            }

            tx.typingUntil = f.bool("on") ? System.currentTimeMillis() + 8000L : 0L;
            break;
         case "read":
            PhoneData.Thread t = d.threads.get(f.str("from"));
            if (t != null) {
               long ts = f.json().get("ts").getAsLong();
               if (ts > t.readUpTo) {
                  t.readUpTo = ts;
                  t.readAt = f.json().has("at") ? f.json().get("at").getAsLong() : System.currentTimeMillis();
                  d.save();
               }
            }
            break;
         case "avatar":
            Avatars.received(f.str("uuid"), f.json().get("av").getAsLong(), f.data());
            break;
         case "avatar_ok":
            Avatars.mineSaved(f.json().get("av").getAsLong());
            break;
         case "up_ok":
         case "media":
            MediaClient.handle(f.json(), f.data(), f.type());
            break;
         case "s_inbox":
         case "s_stories":
         case "s_new":
         case "s_opened":
         case "s_shot":
         case "s_sent":
            SnapClient.handle(f.json(), f.type());
            break;
         case "g_feed":
         case "g_stories":
         case "g_profile":
         case "g_post":
         case "g_posted":
         case "g_img":
         case "g_search":
         case "g_note":
            GramClient.handle(f.json(), f.data(), f.type());
      }
   }

   static boolean acknowledge(PhoneData.Thread thread, String id, boolean ok, String error) {
      for (int i = thread.messages.size() - 1; i >= 0; i--) {
         var message = thread.messages.get(i);
         if (message.mine && id.equals(message.id)) {
            if (message.state == 1) return false;
            message.state = ok ? 1 : 2;
            message.error = ok ? null : error;
            if (!ok && message.emeraldTransferId != null) {
               if (EmeraldWallet.refundTransfer(message.emeraldTransferId, message.emeraldTransferAmount, thread.name)) {
                  Phone.get().notify("Emerald payment", "Not delivered. Your Emeralds were returned.", null, "emerald",
                     () -> Phone.get().open("emerald"));
                  Sounds.play(Sounds.RECEIVE, 0.95F, 0.65F);
               }
            }
            return true;
         }
      }
      return false;
   }

   static void insertReceived(PhoneData.Thread thread, PhoneData.Message message) {
      int at = thread.messages.size();
      while (at > 0 && thread.messages.get(at - 1).ts > message.ts) at--;
      thread.messages.add(at, message);
   }

   static boolean duplicate(PhoneData.Thread thread, String id) {
      if (thread == null || id == null) return false;
      for (PhoneData.Message message : thread.messages) {
         if (id.equals(message.id)) return true;
      }
      return false;
   }

   private static void put(Map<String, PhoneData.Person> map, JsonObject o) {
      PhoneData.Person p = person(o);
      map.put(p.uuid, p);
   }

   private static PhoneData.Person person(JsonObject o) {
      PhoneData.Person p = new PhoneData.Person(o.get("uuid").getAsString(), o.get("name").getAsString());
      p.online = o.has("online") && o.get("online").getAsBoolean();
      p.status = o.has("status") ? o.get("status").getAsString() : null;
      p.av = o.has("av") ? o.get("av").getAsLong() : 0L;
      Avatars.version(p.uuid, p.av);
      return p;
   }

   static List<String> groupMembers(JsonObject json, String from, String self) {
      return groupMembers(json, from, self, null);
   }

   private static List<String> groupMembers(JsonObject json, String from, String self, List<String> existing) {
      if (!json.has("members") || !json.get("members").isJsonArray()) return null;
      JsonArray members = json.getAsJsonArray("members");
      if (members.size() > MessageGuard.MAX_MEMBERS) return null;
      List<String> roster = new ArrayList<>();
      for (JsonElement element : members) {
         if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) return null;
         roster.add(element.getAsString());
      }
      return MessageGuard.recipients(existing, roster, self, from);
   }

   private static void incoming(Frames.Frame f) {
      String from = f.str("from");
      String name = f.str("fromName");
      String group = f.str("group");
      if (!MessageGuard.uuid(from) || group != null && !MessageGuard.groupId(group)) return;
      if (f.json().has("voice") && f.data().length > MediaLimits.VOICE_BYTES) return;
      String threadId = group != null ? "g:" + group : from;
      PhoneData d0 = PhoneData.get();
      if (group != null) {
         PhoneData.Thread existing = d0.threads.get(threadId);
         List<String> mem = groupMembers(f.json(), from, me(), existing == null ? null : existing.members);
         if (mem == null) return;
         PhoneData.Thread gt = d0.thread(threadId, null);
         if (gt.members == null) {
            String gname = f.str("gname");
            if (gname != null && !gname.isBlank() && gname.length() <= 128) gt.name = gname;
            gt.members = mem;
         }
         if (gt.name == null || gt.name.equals("Unknown")) gt.name = "Group";
         memberNames.put(from, name);
      }

      if (f.str("react") != null) {
         PhoneData.Thread t = d0.thread(threadId, group != null ? null : name);
         String target = f.str("react");
         String emoji = f.str("emoji");

         for (PhoneData.Message old : t.messages) {
            if (old.id.equals(target)) {
               if (old.reactions == null) {
                  old.reactions = new HashMap<>();
               }

               if (emoji != null && !emoji.isEmpty()) {
                  old.reactions.put(from, emoji);
               } else {
                  old.reactions.remove(from);
               }

               d0.save();
               if (emoji != null && !emoji.isEmpty() && old.mine && (MessagesApp.INSTANCE == null || !MessagesApp.INSTANCE.isReading(threadId))) {
                  String what = old.voice != null
                     ? "a voice message"
                     : (old.image == null || old.text != null && !old.text.isEmpty() ? "“" + old.text + "”" : "a photo");
                  Phone.get()
                     .notify(
                        group != null ? t.name : name,
                        (group != null ? name + " " : "") + "reacted " + emoji + " to " + what,
                        UUID.fromString(from),
                        "messages",
                        () -> {
                           Phone.get().open("messages");
                           MessagesApp.INSTANCE.openThread(threadId);
                        }
                     );
               }
               break;
            }
         }
      } else {
         PhoneData.Thread t = d0.thread(threadId, group != null ? null : name);
         String incomingId = f.str("id");
         if (incomingId == null || incomingId.isBlank() || duplicate(t, incomingId)) {
            return;
         }
         PhoneData.Message m = new PhoneData.Message();
         m.replyTo = f.str("reply");
         if (group != null) {
            m.from = from;
            m.fromName = name;
         }

         m.id = f.str("id");
         m.mine = false;
         String incomingText = f.str("text");
         EmeraldPayment payment = group == null ? parseEmeraldPayment(incomingText) : null;
         if (incomingText != null && incomingText.startsWith(EMERALD_MARKER)) {
            if (payment == null || !d0.contacts.containsKey(from) || from.equalsIgnoreCase(me())) {
               m.text = "Invalid Emerald payment";
            } else if (EmeraldWallet.receiveTransfer(payment.id, payment.amount, name)) {
               m.text = "Received " + payment.amount + " Emeralds";
               Sounds.play(Sounds.COIN, 1.15F, 0.75F);
            } else {
               m.text = "Emerald payment already received";
            }
         } else {
            m.text = incomingText;
         }
         m.ts = f.json().get("ts").getAsLong();
         if (f.data().length > 0 && f.json().has("voice")) {
            String file = UUID.randomUUID() + ".ulaw";
            m.voice = file;
            m.voiceMs = VoiceNotes.durationMs(f.data());
            byte[] bytes = f.data();
            Images.WORKER.submit(() -> {
               try {
                  Files.write(Photos.mediaDir().resolve(file), bytes);
               } catch (Exception var3x) {
               }
            });
         } else if (f.data().length > 0) {
            if (f.str("video") != null) {
               m.video = f.str("video");
               m.videoMs = f.json().has("vms") ? f.json().get("vms").getAsLong() : 0L;
            }

            String file = UUID.randomUUID() + ".jpg";
            m.image = file;
            byte[] bytes = f.data();
            Images.WORKER.submit(() -> {
               try {
                  Files.write(Photos.mediaDir().resolve(file), bytes);
               } catch (Exception var3x) {
               }
            });
         }

         t.typingUntil = 0L;
         insertReceived(t, m);
         boolean reading = MessagesApp.INSTANCE != null && MessagesApp.INSTANCE.isReading(threadId);
         if (!reading) {
            t.unread++;
         }

         d0.save();
         if (!reading) {
            String body = m.voice != null ? "Voice message" : (m.image == null || m.text != null && !m.text.isEmpty() ? m.text : "Sent a photo");
            Phone.get().notify(group != null ? t.name : name, group != null ? name + ": " + body : body, UUID.fromString(from), "messages", () -> {
               Phone.get().open("messages");
               MessagesApp.INSTANCE.openThread(threadId);
            });
         } else {
            Sounds.notifySound(0.6F);
            if (group == null) {
               read(from, m.ts);
            }
         }
      }
   }

   public static void addContact(String name) {
      JsonObject o = RelayClient.msg("add");
      o.addProperty("name", name);
      if (!RelayClient.get().send(o, null)) {
         addResult = "Not connected to the relay";
         addResultOk = false;
      } else {
         addResult = "Looking up " + name + "...";
         addResultOk = true;
      }
   }

   public static void accept(String uuid) {
      JsonObject o = RelayClient.msg("accept");
      o.addProperty("uuid", uuid);
      RelayClient.get().send(o, null);
   }

   public static void decline(String uuid) {
      JsonObject o = RelayClient.msg("decline");
      o.addProperty("uuid", uuid);
      RelayClient.get().send(o, null);
      PhoneData.get().requests.remove(uuid);
      PhoneData.get().save();
   }

   public static void cancel(String uuid) {
      JsonObject o = RelayClient.msg("cancel");
      o.addProperty("uuid", uuid);
      RelayClient.get().send(o, null);
      PhoneData.get().outgoing.remove(uuid);
      PhoneData.get().save();
   }

   public static void remove(String uuid) {
      JsonObject o = RelayClient.msg("remove");
      o.addProperty("uuid", uuid);
      RelayClient.get().send(o, null);
      PhoneData.get().contacts.remove(uuid);
      PhoneData.get().save();
   }

   public static void typing(String to, boolean on) {
      if (to != null && !to.startsWith("g:")) {
         long now = System.currentTimeMillis();
         Long last = typingSent.get(to);
         if (!on || last == null || last <= 0L || now - last >= 4000L) {
            if (on || last != null && last != 0L) {
               typingSent.put(to, on ? now : 0L);
               JsonObject o = RelayClient.msg("typing");
               o.addProperty("to", to);
               o.addProperty("on", on);
               RelayClient.get().send(o, null);
            }
         }
      }
   }

   public static void read(String to, long ts) {
      if (to != null && !to.startsWith("g:") && RelayClient.get().connected()) {
         Long last = readSent.get(to);
         if (last == null || last < ts) {
            JsonObject o = RelayClient.msg("read");
            o.addProperty("to", to);
            o.addProperty("ts", ts);
            if (RelayClient.get().send(o, null)) readSent.put(to, ts);
         }
      }
   }

   public static void sendText(String to, String text) {
      typing(to, false);
      PhoneData.Message m = newMine(to);
      m.text = text;
      transmit(to, m, null);
   }

   public static boolean sendEmeraldPayment(String to, long amount) {
      PhoneData.Person recipient = PhoneData.get().contacts.get(to);
      if (!RelayClient.get().connected() || recipient == null || !recipient.online || to.equalsIgnoreCase(me())
         || amount <= 0 || amount > EmeraldWallet.MAX_TRANSFER) return false;

      String transferId = UUID.randomUUID().toString();
      if (!EmeraldWallet.change(-amount, "Sent " + amount + " Emeralds to " + recipient.name)) return false;
      PhoneData.Message message = newMine(to);
      message.text = "You sent " + amount + " Emeralds";
      message.emeraldTransferId = transferId;
      message.emeraldTransferAmount = amount;
      if (!transmit(to, message, null)) {
         EmeraldWallet.refundTransfer(transferId, amount, recipient.name);
         message.error = "Not delivered: no connection";
         PhoneData.get().save();
         return false;
      }
      Sounds.play(Sounds.SEND, 1.05F, 0.8F);
      return true;
   }

   public static void sendPhoto(String to, Path photo) {
      long session = RelayClient.get().sessionId();
      PhoneData owner = PhoneData.get();
      Images.WORKER.submit(() -> {
         try {
            byte[] jpg = Images.jpeg(Images.fit(Images.decode(MediaLimits.file(photo, MediaLimits.IMAGE_BYTES)), 720), 0.82F);
            Minecraft.getInstance().execute(() -> {
               if (owner != PhoneData.get()) return;
               PhoneData.Message m = newMine(to);
               String file = m.id + ".jpg";
               m.image = file;
               Images.WORKER.submit(() -> {
                  try {
                     Files.write(Photos.mediaDir().resolve(file), jpg);
                  } catch (Exception var3x) {
                  }
               });
               if (RelayClient.get().activeSession(session)) transmit(to, m, jpg, session);
               else { m.state = 2; m.error = "Not delivered: connection changed"; owner.save(); }
            });
         } catch (Exception var3) {
            System.err.println("[phone] Could not send photo");
         }
      });
   }

   public static void sendVideo(String to, Path video) {
      long session = RelayClient.get().sessionId();
      PhoneData owner = PhoneData.get();
      Images.WORKER.submit(() -> {
         try {
            byte[] jpg = Images.jpeg(Images.fit(Images.decode(Video.poster(video)), 480), 0.82F);
            long ms = Video.readDuration(video);
            Minecraft.getInstance().execute(() -> {
               if (owner != PhoneData.get()) return;
               PhoneData.Message m = newMine(to);
               String file = m.id + ".jpg";
               m.image = file;
               m.videoMs = ms;
               m.state = 0;
               Images.WORKER.submit(() -> {
                  try {
                     Files.write(Photos.mediaDir().resolve(file), jpg);
                  } catch (Exception var3x) {
                  }
               });
               owner.save();
               if (!RelayClient.get().activeSession(session)) {
                  m.state = 2; m.error = "Not delivered: connection changed"; owner.save(); return;
               }
               MediaClient.upload(video, (id, err) -> {
                  if (id == null || !RelayClient.get().activeSession(session) || owner != PhoneData.get()) {
                     m.state = 2;
                     m.error = err == null ? "Not delivered" : err;
                     owner.save();
                  } else {
                     m.video = id;
                     transmit(to, m, jpg, session);
                  }
               });
            });
         } catch (Exception var5) {
            System.err.println("[phone] Could not send video");
         }
      });
   }

   private static PhoneData.Message newMine(String to) {
      PhoneData.Message m = new PhoneData.Message();
      m.id = UUID.randomUUID().toString();
      m.mine = true;
      m.ts = System.currentTimeMillis();
      m.state = 0;
      PhoneData.get().thread(to, null).messages.add(m);
      return m;
   }

   public static void sendVoice(String to, byte[] ulaw) {
      PhoneData.Message m = newMine(to);
      m.voice = m.id + ".ulaw";
      m.voiceMs = VoiceNotes.durationMs(ulaw);

      try {
         Files.write(Photos.mediaDir().resolve(m.voice), ulaw);
      } catch (Exception var4) {
      }

      transmit(to, m, ulaw);
      Sounds.play(Sounds.SEND);
   }

   private static boolean transmit(String to, PhoneData.Message m, byte[] image) {
      return transmit(to, m, image, RelayClient.get().sessionId());
   }

   private static boolean transmit(String to, PhoneData.Message m, byte[] image, long session) {
      JsonObject o = RelayClient.msg("msg");
      o.addProperty("id", m.id);
      String text = m.emeraldTransferId == null ? m.text == null ? "" : m.text
         : EMERALD_MARKER + m.emeraldTransferId + ":" + m.emeraldTransferAmount;
      o.addProperty("text", text);
      if (m.voice != null) {
         o.addProperty("voice", m.voiceMs);
      }

      if (m.replyTo != null) {
         o.addProperty("reply", m.replyTo);
      }

      if (m.video != null) {
         o.addProperty("video", m.video);
         o.addProperty("vms", m.videoMs);
      }

      boolean sent = sendTo(to, o, image, session);
      if (!sent) {
         m.state = 2;
         m.error = "Not delivered: no connection";
      }

      PhoneData.get().save();
      return sent;
   }

   static EmeraldPayment parseEmeraldPayment(String text) {
      if (text == null || !text.startsWith(EMERALD_MARKER)) return null;
      String[] parts = text.substring(EMERALD_MARKER.length()).split(":", -1);
      if (parts.length != 2 || !MessageGuard.uuid(parts[0])) return null;
      try {
         long amount = Long.parseLong(parts[1]);
         return amount > 0 && amount <= EmeraldWallet.MAX_TRANSFER ? new EmeraldPayment(parts[0], amount) : null;
      } catch (NumberFormatException invalid) {
         return null;
      }
   }

   record EmeraldPayment(String id, long amount) {}

   public static String me() {
      UUID u = Minecraft.getInstance().getUser().getProfileId();
      return u == null ? "" : u.toString();
   }

   private static boolean sendTo(String to, JsonObject o, byte[] data) {
      return sendTo(to, o, data, RelayClient.get().sessionId());
   }

   private static boolean sendTo(String to, JsonObject o, byte[] data, long session) {
      PhoneData.Thread t = PhoneData.get().threads.get(to);
      if (t != null && t.group()) {
         if (t.members.isEmpty() || t.members.size() > 31) return false;
         JsonArray mem = new JsonArray();
         mem.add(me());

         for (String u : t.members) {
            mem.add(u);
         }

         boolean ok = true;

         for (String u : t.members) {
            JsonObject c = o.deepCopy();
            c.addProperty("to", u);
            c.addProperty("group", to.substring(2));
            c.addProperty("gname", t.name == null ? "" : t.name);
            c.add("members", mem);
            ok &= RelayClient.get().sendForSession(session, c, data);
         }

         return ok;
      } else {
         o.addProperty("to", to);
         return RelayClient.get().sendForSession(session, o, data);
      }
   }

   public static void react(String thread, PhoneData.Message target, String emoji) {
      if (target.reactions == null) {
         target.reactions = new HashMap<>();
      }

      boolean off = emoji.equals(target.reactions.get("me"));
      if (off) {
         target.reactions.remove("me");
      } else {
         target.reactions.put("me", emoji);
      }

      JsonObject o = RelayClient.msg("msg");
      o.addProperty("id", UUID.randomUUID().toString());
      o.addProperty("text", "");
      o.addProperty("react", target.id);
      o.addProperty("emoji", off ? "" : emoji);
      sendTo(thread, o, null);
      PhoneData.get().save();
   }

   public static String newGroup(String name, List<String> members) {
      String id = "g:" + UUID.randomUUID().toString().substring(0, 13);
      PhoneData.Thread t = PhoneData.get().thread(id, name != null && !name.isBlank() ? name : null);
      t.members = new ArrayList<>(members);
      if (t.name == null || t.name.equals("Unknown")) {
         List<String> names = new ArrayList<>();

         for (String u : members) {
            names.add(PhoneData.get().nameOf(u));
         }

         t.name = String.join(", ", names);
      }

      PhoneData.get().save();
      return id;
   }

   public static void sendReply(String to, String text, String replyTo) {
      typing(to, false);
      PhoneData.Message m = newMine(to);
      m.text = text;
      m.replyTo = replyTo;
      transmit(to, m, null);
   }

   private static int pendingRetries;

   public static void resend(String to, PhoneData.Message m) {
      PhoneData owner = PhoneData.get();
      PhoneData.Thread thread = owner.threads.get(to);
      if (!m.mine || m.state != 2 || thread == null || !thread.messages.contains(m)) return;
      if (m.video == null && m.videoMs > 0) {
         m.error = "Select the video again";
         owner.save();
         return;
      }
      m.state = 0;
      m.error = null;
      if (m.image == null && m.voice == null) {
         transmit(to, m, null);
         return;
      }
      if (pendingRetries >= 3) {
         m.state = 2;
         m.error = "Retry queue busy";
         return;
      }
      long session = RelayClient.get().sessionId();
      List<String> members = thread.group() ? new ArrayList<>(thread.members) : null;
      pendingRetries++;
      Images.WORKER.submit(() -> {
         byte[] bytes = readRetry(Photos.mediaDir(), m);
         Minecraft.getInstance().execute(() -> {
            pendingRetries--;
            if (owner != PhoneData.get() || thread != owner.threads.get(to) || !thread.messages.contains(m) || m.state != 0) return;
            if (bytes == null || !RelayClient.get().activeSession(session) || !java.util.Objects.equals(members, thread.members)) {
               m.state = 2;
               m.error = bytes == null ? "Attachment unavailable" : "Chat changed. Check before retrying";
               owner.save();
            } else {
               transmit(to, m, bytes, session);
            }
         });
      });
   }

   static byte[] readRetry(Path dir, PhoneData.Message m) {
      String file = m.voice != null ? m.voice : m.image;
      if (file == null || !file.equals(m.id + (m.voice != null ? ".ulaw" : ".jpg"))) return null;
      try {
         if (!UUID.fromString(m.id).toString().equals(m.id)) return null;
         Path path = dir.resolve(file);
         if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return null;
         try (var in = Files.newInputStream(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(Frames.MAX_FRAME);
            return bytes.length == 0 || bytes.length >= Frames.MAX_FRAME ? null : bytes;
         }
      } catch (java.io.IOException | IllegalArgumentException | SecurityException failed) {
         return null;
      }
   }

   private static JsonArray none() {
      return new JsonArray();
   }
}
