package dev.phonemod.phone.net;

import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.util.Locale;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Explicit transport selection; parsing never performs a DNS lookup. */
public record RelayEndpoint(String host, int port, boolean tls) {
   public static RelayEndpoint parse(String input) {
      if (input == null || input.isBlank() || input.length() > 512 || input.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c)))
         throw new IllegalArgumentException("Invalid relay address");
      URI uri = URI.create(input.contains("://") ? input : "tcp://" + input);
      String scheme = uri.getScheme();
      if ((!"tcp".equalsIgnoreCase(scheme) && !"tls".equalsIgnoreCase(scheme)) || uri.getHost() == null
          || uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
          || !uri.getRawPath().isEmpty() || uri.getRawAuthority().endsWith(":"))
         throw new IllegalArgumentException("Use host:port or tls://host:port");
      int port = uri.getPort() == -1 ? 25590 : uri.getPort();
      if (port < 1 || port > 65535) throw new IllegalArgumentException("Invalid relay port");
      String host = uri.getHost().toLowerCase(Locale.ROOT);
      if (host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length()-1);
      if (host.contains("%")) throw new IllegalArgumentException("Scoped relay address is unsupported");
      boolean tls = "tls".equalsIgnoreCase(scheme);
      if (uri.getPort() == -1) {
         // the default relay's host without a port is the default relay: "nox.ender.best" means tls://nox.ender.best:25600
         RelayEndpoint preset = preset(host);
         if (preset != null && (!input.contains("://") || preset.tls == tls)) return preset;
      }
      return new RelayEndpoint(host, port, tls);
   }

   /** The default relay (Settings.defaultRelay) when it is on this host and names its port and transport; else null. */
   private static RelayEndpoint preset(String host) {
      String address = dev.phonemod.phone.data.Settings.defaultRelay();
      if (address.isEmpty() || !address.contains("://")) return null;
      try {
         URI uri = URI.create(address);
         String scheme = uri.getScheme();
         if (uri.getPort() < 1 || uri.getPort() > 65535 || uri.getHost() == null || !uri.getHost().equalsIgnoreCase(host)
             || (!"tcp".equalsIgnoreCase(scheme) && !"tls".equalsIgnoreCase(scheme))) return null;
         return new RelayEndpoint(host, uri.getPort(), "tls".equalsIgnoreCase(scheme));
      } catch (IllegalArgumentException invalid) {
         return null;
      }
   }

   /**
    * True when the address names no transport (no tls:// or tcp://). Such a relay is tried over verified TLS first and
    * uses the legacy transport only when it does not speak TLS, so "relay.example.net" reaches a TLS relay too.
    */
   public static boolean automatic(String input) {
      return input != null && !input.contains("://");
   }

   /** The same relay over TLS. */
   public RelayEndpoint secure() {
      return new RelayEndpoint(host, port, true);
   }

   /**
    * True when a TLS handshake failed because the relay does not speak TLS: it closed, reset, timed out or answered
    * with something else. False when its certificate or host name was rejected; that never falls back.
    */
   public static boolean notTls(Throwable failure) {
      for (Throwable t = failure; t != null; t = t.getCause()) {
         if (t instanceof java.security.cert.CertificateException || t instanceof java.security.cert.CertPathValidatorException
             || t instanceof java.security.cert.CertPathBuilderException) return false;
      }
      return failure instanceof javax.net.ssl.SSLException || failure instanceof java.io.EOFException
         || failure instanceof java.net.SocketException || failure instanceof java.net.SocketTimeoutException;
   }

   /** True when both addresses name the same relay: scheme, host and port ("host" and "tcp://host:25590" match). */
   public static boolean same(String a, String b) {
      return canonical(a).equals(canonical(b));
   }

   public static String scope(String address, String legacy) {
      String key = canonical(address);
      if (key.equals(canonical(legacy))) return "";
      try {
         byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
         return java.util.HexFormat.of().formatHex(digest, 0, 16);
      } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
   }

   private static String canonical(String address) {
      if (address == null || address.isBlank()) return "local";
      try {
         RelayEndpoint endpoint = parse(address.trim());
         return (endpoint.tls ? "tls://" : "tcp://") + endpoint.host + ":" + endpoint.port;
      } catch (IllegalArgumentException invalid) { return "invalid:" + address; }
   }

   Socket transport(Socket socket) throws IOException {
      return tls ? transport(socket, (SSLSocketFactory) SSLSocketFactory.getDefault()) : socket;
   }

   Socket transport(Socket socket, SSLSocketFactory factory) throws IOException {
      if (!tls) return socket;
      SSLSocket secure = (SSLSocket) factory.createSocket(socket, host, port, true);
      try {
         var parameters = secure.getSSLParameters();
         parameters.setEndpointIdentificationAlgorithm("HTTPS");
         parameters.setProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
         secure.setSSLParameters(parameters);
         secure.startHandshake();
         return secure;
      } catch (IOException | RuntimeException e) {
         try { secure.close(); } catch (IOException ignored) {}
         throw e;
      }
   }
}
