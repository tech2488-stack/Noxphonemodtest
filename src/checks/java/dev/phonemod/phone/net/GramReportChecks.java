package dev.phonemod.phone.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;

public final class GramReportChecks {
   public static void main(String[] args) { run(); }
   public static void run() {
      List<String> ids = GramClient.REPORT_REASONS.stream().map(GramClient.ReportReason::id).toList();
      List<String> labels = GramClient.REPORT_REASONS.stream().map(GramClient.ReportReason::label).toList();
      assert ids.equals(List.of("spam", "nudity", "hate", "harassment", "violence", "self_harm", "scam", "other"));
      assert labels.equals(List.of("Spam", "Nudity or sexual content", "Hate speech or symbols", "Bullying or harassment",
         "Violence or threats", "Suicide or self-harm", "Scam or fraud", "Something else"));

      JsonObject post = GramClient.reportRequest("p1", null, "spam", null);
      assert post.toString().equals("{\"t\":\"g_report\",\"id\":\"p1\",\"reason\":\"spam\"}") : post;
      JsonObject comment = GramClient.reportRequest("p1", "c1", "self_harm", "  look at this  ");
      assert comment.toString().equals("{\"t\":\"g_report\",\"id\":\"p1\",\"cid\":\"c1\",\"reason\":\"self_harm\",\"note\":\"look at this\"}") : comment;
      assert GramClient.reportRequest("p1", null, "nonsense", " ").get("reason").getAsString().equals("other");
      assert !GramClient.reportRequest("p1", null, "scam", "   ").has("note");
      assert GramClient.reportRequest("p1", null, "scam", "x".repeat(300)).get("note").getAsString().length() == 200;
      String emoji = "x".repeat(199) + "\ud83d\ude00";
      assert GramClient.reportRequest("p1", null, "scam", emoji).get("note").getAsString().equals("x".repeat(199));
      assert GramClient.reportRequest(null, null, "spam", null) == null;
      assert GramClient.reportRequest(" ", null, "spam", null) == null;
      assert GramClient.reportRequest("p1", "", "spam", null) == null;
      assert GramClient.reportRequest("x".repeat(129), null, "spam", null) == null;

      assert GramClient.reportResult(json("{\"t\":\"g_report_ok\",\"id\":\"p1\",\"status\":\"received\"}")).contains("A moderator will review this post");
      assert GramClient.reportResult(json("{\"t\":\"g_report_ok\",\"id\":\"p1\",\"cid\":\"c1\",\"status\":\"already\"}")).equals("You've already reported this comment.");

      String id = "report-check-post";
      GramClient.handle(json("{\"t\":\"g_post\",\"post\":{\"id\":\"" + id + "\",\"by\":\"a\",\"name\":\"A\",\"ts\":1,\"story\":false,"
         + "\"likes\":0,\"liked\":false,\"comments\":1,\"allComments\":[{\"by\":\"b\",\"name\":\"B\",\"text\":\"hi\",\"ts\":1,\"id\":\"c9\"}]}}"), null, "g_post");
      try {
         assert "c9".equals(GramClient.posts.get(id).all.get(0)[3]);
      } finally {
         GramClient.posts.remove(id);
      }

      assert !new RelayClient(() -> true).reportsSupported();
      System.out.println("PASS Instacraft report reasons, g_report requests, g_report_ok results, comment ids and plusReports default");
   }

   private static JsonObject json(String s) {
      return JsonParser.parseString(s).getAsJsonObject();
   }
}
