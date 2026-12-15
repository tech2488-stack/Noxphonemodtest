package dev.phonemod.phone.net;

public final class RelayEndpointChecks {
   public static void main(String[] args) { run(); }
   public static void run() {
      var legacy = RelayEndpoint.parse("Play.Example.net:25590");
      assert legacy.host().equals("play.example.net") && legacy.port() == 25590 && !legacy.tls();
      assert RelayEndpoint.parse("tls://relay.example.net:443").tls();
      assert RelayEndpoint.parse("[::1]:25590").host().equals("::1");
      assert RelayEndpoint.parse("tcp://localhost").port() == 25590;
      for (String invalid : new String[]{"", "https://example.net", "tls://", "tls://user@host", "host/path", "host?x", "host#x", "host:0", "host:65536", "host:", "host:abc", "a b", "::1", "host\n", "tls://host/"}) {
         try { RelayEndpoint.parse(invalid); throw new AssertionError("Accepted " + invalid); }
         catch (IllegalArgumentException expected) {}
      }
      assert RelayEndpoint.scope("HOST:25590", "tcp://host").isEmpty();
      String separate = RelayEndpoint.scope("tls://host", "host");
      assert separate.matches("[0-9a-f]{32}") && !separate.equals(RelayEndpoint.scope("other", "host"));
      assert RelayEndpoint.scope("tls://HOST:25590", "host").equals(separate);
      System.out.println("PASS explicit TLS/legacy relay addresses, IPv6 and malformed address rejection");

      // the default relay's host without a port is the default relay; an explicit port, another transport or relay is not
      var preset = new RelayEndpoint("nox.ender.best", 25600, true);
      assert RelayEndpoint.parse(dev.phonemod.phone.data.Settings.defaultRelay()).equals(preset);
      assert RelayEndpoint.parse("nox.ender.best").equals(preset) && RelayEndpoint.parse("NOX.Ender.best").equals(preset);
      assert RelayEndpoint.parse("tls://nox.ender.best").equals(preset);
      assert RelayEndpoint.parse("tcp://nox.ender.best").equals(new RelayEndpoint("nox.ender.best", 25590, false));
      assert RelayEndpoint.parse("nox.ender.best:25590").equals(new RelayEndpoint("nox.ender.best", 25590, false));
      assert RelayEndpoint.parse("relay.ender.best").port() == 25590 && RelayEndpoint.parse("relay.example.net").port() == 25590;
      assert RelayEndpoint.same("nox.ender.best", "tls://nox.ender.best:25600") && RelayEndpoint.scope("nox.ender.best", "tls://nox.ender.best:25600").isEmpty();
      System.out.println("PASS the default relay's host alone reaches the default relay; other relays keep port 25590");

      // an address without a transport tries verified TLS first; only a relay that does not speak TLS falls back
      assert RelayEndpoint.automatic("relay.example.net") && RelayEndpoint.automatic("relay.example.net:25036");
      assert !RelayEndpoint.automatic("tls://relay.example.net") && !RelayEndpoint.automatic("tcp://relay.example.net");
      var secure = RelayEndpoint.parse("Relay.Example.net:25036").secure();
      assert secure.tls() && secure.host().equals("relay.example.net") && secure.port() == 25036;
      assert RelayEndpoint.notTls(new javax.net.ssl.SSLException("Unsupported or unrecognized SSL message"));
      assert RelayEndpoint.notTls(new javax.net.ssl.SSLHandshakeException("Remote host terminated the handshake"));
      assert RelayEndpoint.notTls(new java.io.EOFException()) && RelayEndpoint.notTls(new java.net.SocketTimeoutException());
      var wrongHost = new javax.net.ssl.SSLHandshakeException("No subject alternative DNS name matching");
      wrongHost.initCause(new java.security.cert.CertificateException("No subject alternative DNS name matching"));
      var untrusted = new javax.net.ssl.SSLHandshakeException("PKIX path building failed");
      untrusted.initCause(new java.security.cert.CertificateException(new java.security.cert.CertPathBuilderException("unable to find valid certification path")));
      assert !RelayEndpoint.notTls(wrongHost) && !RelayEndpoint.notTls(untrusted);
      assert !RelayEndpoint.notTls(new java.io.IOException("Relay connection revoked"));
      // a real TLS client against a legacy relay that answers with a frame, and one that hangs up
      for (boolean answers : new boolean[]{true, false}) {
         assert legacyRefusesTls(answers) : "legacy relay not recognised as non-TLS (answers=" + answers + ")";
      }
      System.out.println("PASS automatic relay transport: TLS first, legacy only for relays without TLS, no fallback on certificate failures");
   }

   /** A TLS handshake against a loopback relay that does not speak TLS fails in a way {@link RelayEndpoint#notTls} accepts. */
   private static boolean legacyRefusesTls(boolean answers) {
      try (var server = new java.net.ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())) {
         server.setSoTimeout(3000);
         Thread relay = Thread.startVirtualThread(() -> {
            try (var peer = server.accept()) {
               peer.setSoTimeout(3000);
               peer.getInputStream().read(new byte[512]);
               if (answers) peer.getOutputStream().write("{\"t\":\"challenge\"}\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException ignored) { }
         });
         try (var raw = new java.net.Socket(server.getInetAddress(), server.getLocalPort())) {
            raw.setSoTimeout(3000);
            try (var ignored = new RelayEndpoint("localhost", server.getLocalPort(), true).transport(raw)) {
               return false;
            } catch (java.io.IOException failed) {
               return RelayEndpoint.notTls(failed);
            }
         } finally {
            relay.join(4000);
         }
      } catch (java.io.IOException | InterruptedException setup) {
         throw new AssertionError(setup);
      }
   }
}
