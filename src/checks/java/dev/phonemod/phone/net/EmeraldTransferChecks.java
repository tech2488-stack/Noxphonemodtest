package dev.phonemod.phone.net;

public final class EmeraldTransferChecks {
   private static final String PREFIX = "\u2063phone-emerald-payment-v1:";
   private static final String ID = "00000000-0000-0000-0000-000000000001";

   public static void run() {
      Net.EmeraldPayment one = Net.parseEmeraldPayment(PREFIX + ID + ":1");
      assert one != null && one.id().equals(ID) && one.amount() == 1;

      Net.EmeraldPayment max = Net.parseEmeraldPayment(PREFIX + ID + ":1000000");
      assert max != null && max.amount() == 1_000_000;

      assert Net.parseEmeraldPayment(null) == null;
      assert Net.parseEmeraldPayment("ordinary message") == null;
      assert Net.parseEmeraldPayment(PREFIX + "not-a-uuid:1") == null;
      assert Net.parseEmeraldPayment(PREFIX + ID + ":0") == null;
      assert Net.parseEmeraldPayment(PREFIX + ID + ":-1") == null;
      assert Net.parseEmeraldPayment(PREFIX + ID + ":1000001") == null;
      assert Net.parseEmeraldPayment(PREFIX + ID + ":1:2") == null;
      System.out.println("PASS Emerald transfer payload validation");
   }
}
