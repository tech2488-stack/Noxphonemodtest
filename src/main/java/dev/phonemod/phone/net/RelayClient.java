package dev.phonemod.phone.net;

import com.google.gson.JsonObject;
import dev.phonemod.phone.data.Settings;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Objects;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

public final class RelayClient {
   private static final RelayClient INSTANCE = new RelayClient(() -> Settings.get().relayAllowed());
   private final BooleanSupplier networkAllowed;
   private volatile RelayClient.State state = RelayClient.State.NO_ADDRESS;
   private volatile String stateText = "No relay server set";
   private volatile Socket socket;
   private volatile long connectionGeneration;
   private volatile boolean secureGroupCapability;
   public boolean secureGroups() { return connected() && secureGroupCapability; }
   // The relay offers Instacraft reports (g_report) only when its welcome says plusReports.
   private volatile boolean reportCapability;
   public boolean reportsSupported() { return connected() && reportCapability; }
   private volatile CallUdp udp;
   private final java.util.Set<String> blockedCalls = java.util.concurrent.ConcurrentHashMap.newKeySet();

   public boolean mediaAllowed(String id) {
      return id != null && !blockedCalls.contains(id);
   }

   void groupJoined(Frames.Frame frame) {
      String id = frame.str("callId");
      if (id == null || id.isBlank() || id.length() > 128) return;
      if (blockedCalls.size() >= 64) {
         reconnect();
         return;
      }
      blockedCalls.add(id);
   }

   public boolean udpReady() {
      CallUdp link = udp;
      return connected() && link != null && link.ready();
   }
   private volatile DataOutputStream out;
   private volatile long sessionId;
   private volatile long pingAt;
   private volatile long lastPong;
   private volatile int roundTrip = -1;

   public int roundTripMs() {
      return connected() && System.nanoTime() - lastPong < 35_000_000_000L ? roundTrip : -1;
   }
   private Thread thread;
   private boolean wake;
   private Consumer<Frames.Frame> listener = f -> {};
   private volatile String myUuid;
   private volatile String myName;
   private volatile String status;
   private final LinkedBlockingDeque<RelayClient.Out> voice = new LinkedBlockingDeque<>();
   private final LinkedBlockingDeque<RelayClient.Out> urgent = new LinkedBlockingDeque<>(256);
   private final LinkedBlockingDeque<RelayClient.Out> bulk = new LinkedBlockingDeque<>(2048);
   private long bulkBytes;
   private final LinkedBlockingDeque<RelayClient.Out> video = new LinkedBlockingDeque<>();
   private final Object outSignal = new Object();
   private volatile RelayClient.MediaSink mediaSink;

   public static RelayClient get() {
      return INSTANCE;
   }

   RelayClient(BooleanSupplier networkAllowed) { this.networkAllowed = networkAllowed; }

   public void setListener(Consumer<Frames.Frame> l) {
      ListenerFix.set(this, l);
   }

   public RelayClient.State state() {
      return networkAllowed.getAsBoolean() ? this.state : State.OFFLINE;
   }

   public String stateText() {
      return Settings.get().relayRestartRequired ? "Restart to switch relay" : Settings.get().offlineMode ? "Local only" : this.stateText;
   }

   public boolean connected() {
      return this.state == RelayClient.State.CONNECTED && this.out != null && networkAllowed.getAsBoolean();
   }

   public boolean activeSession(long id) { return connected() && sessionId == id; }

   public long sessionId() {
      return this.sessionId;
   }

   public String myUuid() {
      return this.myUuid;
   }

   public synchronized void start() {
      if (this.thread == null) {
         this.thread = new Thread(this::loop, "phone-relay");
         this.thread.setDaemon(true);
         this.thread.start();
      }
   }

   public void reconnect() {
      synchronized (this) {
         this.connectionGeneration++;
         this.secureGroupCapability = false;
         this.reportCapability = false;
         this.wake = true;
         this.out = null;
         this.clearQueues();
         CallUdp link = this.udp;
         this.udp = null;
         if (link != null) link.close();
         Socket s = this.socket;
         if (s != null) {
            try { s.close(); } catch (IOException ignored) {}
         }
         this.notifyAll();
      }
      synchronized (this.outSignal) { this.outSignal.notifyAll(); }
   }

   public void setStatus(String s) {
      if (!Objects.equals(s, this.status)) {
         this.status = s;
         JsonObject o = new JsonObject();
         o.addProperty("t", "status");
         if (s != null) {
            o.addProperty("status", s);
         }

         this.send(o, null, s == null ? null : () -> Settings.get().shareServer && s.equals(this.status));
      }
   }

   public boolean send(JsonObject json, byte[] data) {
      return this.send(json, data, null);
   }

   public synchronized boolean sendForSession(long session, JsonObject json, byte[] data) {
      return activeSession(session) && send(json, data, () -> activeSession(session));
   }

   public synchronized boolean send(JsonObject json, byte[] data, BooleanSupplier allowed) {
      if (data != null && data.length >= Frames.MAX_FRAME || allowed != null && !allowed.getAsBoolean()) return false;
      if (connected()) {
         String t = json.has("t") ? json.get("t").getAsString() : "";
         if (t.equals("a") || t.equals("pg_audio")) {
            if (allowed == null || data == null || data.length == 0 || data.length > 1275) return false;
            this.voice.offer(new RelayClient.Out(json, data, allowed));

            while (this.voice.size() > 25) {
               this.voice.pollFirst();
            }
         } else if (t.equals("v") || t.equals("pg_screen")) {
            if (allowed == null) return false;
            this.video.offer(new RelayClient.Out(json, data, allowed));

            while (this.video.size() > 1) {
               this.video.pollFirst();
            }
         } else if (t.equals("pscreen")) {
            if (allowed == null || data == null) return false;
            this.bulk.removeIf(o -> {
               if (!"pscreen".equals(o.json.get("t").getAsString())) return false;
               this.bulkBytes -= o.data.length;
               return true;
            });
            if (!this.enqueueBulk(new Out(json, data, allowed))) return false;
         } else if (data != null && (t.equals("up") || data.length > 16384)) {
            if (!this.enqueueBulk(new Out(json, data, allowed))) return false;
         } else {
            if (!this.urgent.offer(new Out(json, data, allowed))) return false;
         }

         synchronized (this.outSignal) {
            this.outSignal.notifyAll();
            return true;
         }
      } else {
         return false;
      }
   }

   private boolean enqueueBulk(Out packet) {
      if (this.bulkBytes + packet.data.length > 64L * 1024 * 1024 || !this.bulk.offer(packet)) return false;
      this.bulkBytes += packet.data.length;
      return true;
   }

   private synchronized Out pollBulk() {
      Out packet = this.bulk.poll();
      if (packet != null) this.bulkBytes -= packet.data.length;
      return packet;
   }

   private synchronized void clearQueues() {
      this.voice.clear();
      this.video.clear();
      this.urgent.clear();
      this.bulk.clear();
      this.bulkBytes = 0;
   }

   private void writerLoop(Socket s, DataOutputStream o) {
      try {
         while (networkAllowed.getAsBoolean() && this.socket == s && this.out == o && !s.isClosed()) {
            RelayClient.Out next = this.voice.poll();
            if (next == null) {
               next = this.urgent.poll();
            }

            if (next == null) {
               next = this.video.poll();
            }

            if (next == null) {
               next = this.pollBulk();
            }

            if (next == null) {
               synchronized (this.outSignal) {
                  if (this.out == o && !s.isClosed() && this.voice.isEmpty() && this.urgent.isEmpty() && this.video.isEmpty() && this.bulk.isEmpty()) {
                     this.outSignal.wait();
                  }
               }
            } else if (networkAllowed.getAsBoolean() && this.socket == s && this.out == o && !s.isClosed() && next.valid()) {
               if ("ping".equals(next.json.get("t").getAsString())) this.pingAt = System.nanoTime();
               CallUdp link = udp;
               String type = next.json.get("t").getAsString();
               if (type.startsWith("pg_") && !secureGroups()) continue;
               if ("a".equals(type) || "v".equals(type)) {
                  if (!next.json.has("callId") || !mediaAllowed(next.json.get("callId").getAsString())) continue;
                  if (link != null && link.send(next.json(), next.data())) continue;
               }
               Frames.write(o, next.json(), next.data());
            }
         }
      } catch (Exception var8) {
         try {
            s.close();
         } catch (IOException var6) {
         }
      }
   }

   public static JsonObject msg(String type) {
      JsonObject o = new JsonObject();
      o.addProperty("t", type);
      return o;
   }

   private void setState(RelayClient.State s, String text) {
      this.state = s;
      this.stateText = text;
   }

   private synchronized void sleep(long ms) {
      long end = System.nanoTime() + ms * 1_000_000L;
      try {
         while (!wake) {
            long remaining = end - System.nanoTime();
            if (remaining <= 0) break;
            java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(this, remaining);
         }
      } catch (InterruptedException ignored) {
      }
      wake = false;
   }

   private synchronized void waitOffline() {
      try { while (!networkAllowed.getAsBoolean() && !wake) wait(); }
      catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
      wake = false;
   }

   private void loop() {
      long backoff = 2000L;

      while (true) {
         if (!networkAllowed.getAsBoolean()) {
            this.setState(State.OFFLINE, "Phone networking disabled");
            this.waitOffline();
            backoff = 2000L;
            continue;
         }
         long generation = connectionGeneration;
         String addr = Settings.get().relay == null ? "" : Settings.get().relay.trim();
         if (addr.isEmpty()) {
            this.setState(RelayClient.State.NO_ADDRESS, "No relay server set");
            this.sleep(3000L);
         } else {
            this.setState(RelayClient.State.CONNECTING, "Connecting...");
            long before = this.sessionId;

            try {
               this.session(addr, generation);
               backoff = 2000L;
            } catch (RelayClient.RejectedException var18) {
               this.setState(RelayClient.State.REJECTED, var18.getMessage());
            } catch (javax.net.ssl.SSLException secureFailure) {
               this.setState(State.REJECTED, "TLS verification failed; no insecure fallback");
            } catch (IllegalArgumentException badAddress) {
               this.setState(State.REJECTED, "Invalid relay address");
            } catch (Exception var19) {
               if (this.state != RelayClient.State.REJECTED) {
                  this.setState(RelayClient.State.OFFLINE, "Can't reach " + addr);
               }
            } finally {
               this.out = null;
               this.reportCapability = false;
               CallUdp link = udp;
               udp = null;
               if (link != null) link.close();
               this.clearQueues();
               synchronized (this.outSignal) {
                  this.outSignal.notifyAll();
               }
               Socket s = this.socket;
               this.socket = null;
               if (s != null) {
                  try {
                     s.close();
                  } catch (IOException var17) {
                  }
               }
            }

            if (this.sessionId != before) {
               backoff = 2000L;
               Minecraft.getInstance().execute(() -> this.listener.accept(new Frames.Frame(msg("disconnected"), new byte[0])));
               if (this.state == RelayClient.State.CONNECTED) {
                  this.setState(RelayClient.State.OFFLINE, "Reconnecting...");
               }
            }

            this.sleep(this.state == RelayClient.State.REJECTED ? 30000L : backoff);
            backoff = Math.min(backoff * 2L, 30000L);
         }
      }
   }

   private void requireSession(Socket socket, long generation) throws IOException {
      if (!networkAllowed.getAsBoolean() || generation != connectionGeneration || socket.isClosed())
         throw new IOException("Relay connection revoked");
   }

   /** Automatic relay addresses whose relay answered the legacy handshake after refusing TLS; not offered TLS again. */
   private static final java.util.Set<String> LEGACY_RELAYS = java.util.concurrent.ConcurrentHashMap.newKeySet();

   private void session(String addr, long generation) throws Exception {
      RelayEndpoint parsed = RelayEndpoint.parse(addr);
      String key = parsed.host() + ":" + parsed.port();
      // An address without tls:// or tcp:// tries verified TLS first, so "relay.example.net" reaches a TLS relay too. It
      // uses the legacy transport only when the relay does not speak TLS, never after a certificate failure. A host that
      // names the default relay is already TLS and never falls back.
      boolean automatic = RelayEndpoint.automatic(addr.trim()) && !parsed.tls() && !LEGACY_RELAYS.contains(key);
      RelayEndpoint endpoint = automatic ? parsed.secure() : parsed;
      Socket s = this.open(endpoint, generation);
      if (s == null) return;
      Socket secured;
      String legacyKey = null;
      try {
         secured = endpoint.transport(s);
      } catch (IOException failed) {
         if (!automatic || !RelayEndpoint.notTls(failed)) throw failed;
         try { s.close(); } catch (IOException ignored) {}
         endpoint = parsed;
         s = this.open(endpoint, generation);
         if (s == null) return;
         secured = s;
         legacyKey = key;
      }
      this.session(endpoint, s, secured, legacyKey, generation);
   }

   /** Connects a new relay socket for this connection generation; null when the connection was revoked meanwhile. */
   private Socket open(RelayEndpoint endpoint, long generation) throws IOException {
      Socket s = new Socket();
      synchronized (this) {
         if (!networkAllowed.getAsBoolean() || generation != connectionGeneration) {
            s.close();
            return null;
         }
         this.socket = s;
      }
      requireSession(s, generation);
      s.connect(new InetSocketAddress(endpoint.host(), endpoint.port()), 8000);
      s.setTcpNoDelay(true);
      s.setSoTimeout(10000);
      requireSession(s, generation);
      return s;
   }

   /** @param legacyKey set when an automatic address fell back to the legacy transport; remembered once the relay answers */
   private void session(RelayEndpoint endpoint, Socket s, Socket secured, String legacyKey, long generation) throws Exception {
      try (Socket transport = secured) {
         requireSession(s, generation);
         s.setSoTimeout(60000);
         transport.setSoTimeout(60000);
         DataInputStream in = new DataInputStream(new BufferedInputStream(transport.getInputStream()));
         DataOutputStream o = new DataOutputStream(new BufferedOutputStream(transport.getOutputStream()));
         User user = Minecraft.getInstance().getUser();
         JsonObject hello = msg("hello");
         hello.addProperty("name", user.getName());
         hello.addProperty("uuid", user.getProfileId().toString());
         hello.addProperty("protocol", 1);
         if (endpoint.tls()) hello.addProperty("plusGroupCalls", true);
         if (Settings.get().shareServer && this.status != null) {
            hello.addProperty("status", this.status);
         }

         requireSession(s, generation);
         Frames.write(o, hello, null);
         Frames.Frame ch = Frames.read(in);
         if (!ch.type().equals("challenge")) {
            throw new IOException("unexpected " + ch.type());
         } else {
            if (legacyKey != null) LEGACY_RELAYS.add(legacyKey);
            requireSession(s, generation);
            if (endpoint.tls() && !ch.bool("onlineMode"))
               throw new RejectedException("TLS relay must verify Minecraft identities");
            if (ch.bool("onlineMode")) {
               try {
                  Minecraft.getInstance().services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), ch.str("serverId"));
               } catch (Exception var16) {
                  throw new RelayClient.RejectedException("Mojang sign-in failed. Restart Minecraft.");
               }
            }

            requireSession(s, generation);
            Frames.write(o, msg("login"), null);
            Frames.Frame first = Frames.read(in);
            if (first.type().equals("error")) {
               throw new RelayClient.RejectedException(first.str("text"));
            } else {
               if (first.type().equals("welcome")) {
                  synchronized (this) {
                     requireSession(s, generation);
                     this.myUuid = first.str("uuid");
                     this.myName = first.str("name");
                     this.clearQueues();
                     this.roundTrip = -1;
                     this.pingAt = this.lastPong = 0;
                     blockedCalls.clear();
                     this.secureGroupCapability = endpoint.tls() && ch.bool("onlineMode") && first.bool("plusGroupCalls");
                     this.reportCapability = first.bool("plusReports");
                     this.sessionId++;
                     this.out = o;
                     this.setState(RelayClient.State.CONNECTED, endpoint.tls() ? "Connected · TLS" : "Connected · unencrypted");
                  }
                  Thread writer = new Thread(() -> this.writerLoop(s, o), "phone-relay-writer");
                  writer.setDaemon(true);
                  writer.start();
                  this.dispatch(first, s);
                  boolean requestedUdp = !endpoint.tls() && Settings.get().callUdp && send(msg("udp_req"), null);
                  Thread pinger = new Thread(() -> {
                     while (this.socket == s && !s.isClosed()) {
                        try {
                           Thread.sleep(15000L);
                        } catch (InterruptedException var3x) {
                           return;
                        }

                        if (this.socket == s && !s.isClosed()) this.send(msg("ping"), null);
                     }
                  }, "phone-relay-ping");
                  pinger.setDaemon(true);
                  pinger.start();

                  while (true) {
                     Frames.Frame f = Frames.read(in);
                     requireSession(s, generation);
                     if ("udp".equals(f.type())) {
                        if (!requestedUdp || udp != null || !Settings.get().callUdp) continue;
                        requestedUdp = false;
                        try {
                           int udpPort = Integer.parseInt(f.str("port"));
                           long token = Long.parseLong(f.str("token"));
                           if (udpPort > 0 && udpPort <= 65535) synchronized (this) {
                              requireSession(s, generation);
                              udp = new CallUdp(s.getInetAddress(), udpPort, token, frame -> {
                                 MediaSink sink = mediaSink;
                                 if (networkAllowed.getAsBoolean() && sink != null && socket == s && !s.isClosed()) sink.accept(frame);
                              });
                           }
                        } catch (Exception ignored) {
                           System.err.println("[phone] UDP unavailable, keeping TCP");
                        }
                     } else if (f.type().equals("pong")) {
                        long sent = this.pingAt;
                        if (sent != 0) {
                           long now = System.nanoTime();
                           this.roundTrip = (int)((now - sent) / 1_000_000L);
                           this.lastPong = now;
                           this.pingAt = 0;
                        }
                     } else {
                        if (!f.type().equals("v") && !f.type().equals("a") && !f.type().equals("pg_audio") && !f.type().equals("pg_screen")) {
                           // Revoke queued media before the main thread processes the new participant.
                           if ("joined".equals(f.type()) || "adding".equals(f.type())) groupJoined(f);
                           this.dispatch(f, s);
                        } else {
                           RelayClient.MediaSink sink = this.mediaSink;
                           if (networkAllowed.getAsBoolean() && sink != null && !s.isClosed()) {
                              sink.accept(f);
                           }
                        }
                     }
                  }
               }

               throw new IOException("unexpected " + first.type());
            }
         }
      }
   }

   private void dispatch(Frames.Frame frame, Socket connection) {
      Minecraft.getInstance().execute(() -> {
         if (!networkAllowed.getAsBoolean() || connection != this.socket || connection.isClosed()) return;
         try {
            this.listener.accept(frame);
         } catch (RuntimeException malformed) {
            try {
               connection.close();
            } catch (IOException ignored) {
            }
         }
      });
   }

   public void setMediaSink(RelayClient.MediaSink s) {
      this.mediaSink = s;
   }

   public interface MediaSink {
      void accept(Frames.Frame var1);
   }

   record Out(JsonObject json, byte[] data, BooleanSupplier allowed, long created) {
      Out(JsonObject json, byte[] data, BooleanSupplier allowed) {
         this(json, data, allowed, System.nanoTime());
      }

      boolean valid() {
         String type = json.get("t").getAsString();
         if (("a".equals(type) || "v".equals(type)) && System.nanoTime() - created > 250_000_000L) return false;
         return allowed == null || allowed.getAsBoolean();
      }
   }

   private static final class RejectedException extends Exception {
      RejectedException(String m) {
         super(m);
      }
   }

   public static enum State {
      NO_ADDRESS,
      CONNECTING,
      CONNECTED,
      OFFLINE,
      REJECTED;
   }
}
