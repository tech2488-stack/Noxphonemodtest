package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.data.PhoneData;
import dev.phonemod.phone.net.Net;
import dev.phonemod.phone.net.RelayClient;
import dev.phonemod.phone.ui.G;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.Identifier;

public final class EmeraldApp extends BaseApp {
   private static final int GREEN = 0xFF087C51;
   private static final int DEEP_GREEN = 0xFF07533C;
   private static final int INK = 0xFF13231B;
   private static final int MUTED = 0xFF718077;
   private static final int PAPER = 0xFFF5F8F5;
   private static final int LINE = 0xFFE2E9E3;
   private static final Identifier EMERALD_ITEM = Identifier.withDefaultNamespace("textures/item/emerald.png");

   private Page page = Page.HOME;
   private String recipientId;
   private String amountText = "0";
   private String notice = "";
   private long noticeAt;
   private long balanceFrom;
   private long balanceAnimationAt;

   private enum Page { HOME, CONTACTS, AMOUNT }

   public EmeraldApp() {
      super("emerald", "Emerald");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/emerald.png");
   }

   @Override
   public String description() {
      return "Send and receive fictional Emeralds with online Phone contacts. Emeralds have no cash value.";
   }

   @Override
   public String developer() {
      return "NoxPhone+";
   }

   @Override
   public String category() {
      return "Finance";
   }

   @Override
   public int splashColor() {
      return PAPER;
   }

   @Override
   public boolean lightStatusBar() {
      return false;
   }

   @Override
   public boolean animates() {
      return System.currentTimeMillis() - balanceAnimationAt < 800L
         || System.currentTimeMillis() - noticeAt < 2200L
         || moving(System.nanoTime());
   }

   @Override
   protected int pageDepth() {
      return page == Page.HOME ? 0 : page == Page.CONTACTS ? 1 : 2;
   }

   @Override
   protected Object pageKey() {
      return page == Page.AMOUNT ? page + ":" + recipientId : page;
   }

   @Override
   public boolean back() {
      if (page == Page.AMOUNT) {
         page = Page.CONTACTS;
         amountText = "0";
         return true;
      }
      if (page == Page.CONTACTS) {
         page = Page.HOME;
         return true;
      }
      return false;
   }

   @Override
   public void onOpen() {
      balanceFrom = 0;
      balanceAnimationAt = System.currentTimeMillis();
      Sounds.play(Sounds.OPEN, 1.15F, 0.3F);
   }

   @Override
   public boolean charTyped(char c) {
      if (page == Page.AMOUNT && c >= '0' && c <= '9') {
         appendDigit(c);
         return true;
      }
      return false;
   }

   @Override
   public boolean keyPressed(int key, int mods) {
      if (page == Page.AMOUNT && (key == 259 || key == 261)) {
         deleteDigit();
         return true;
      }
      return false;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, PAPER);
      if (page == Page.HOME) drawHome(g);
      else if (page == Page.CONTACTS) drawContacts(g);
      else drawAmount(g);
      g.round(10, G.H - 25, G.W - 20, 16, 8, 0xFFE8EFE9);
      g.center("GAME CURRENCY  ·  NO CASH VALUE", G.W / 2.0F, G.H - 20, MUTED, 0.46F);
   }

   private void drawHome(G g) {
      g.text("Emerald", 14, 24, INK, 1.0F);
      g.text("PAY FRIENDS. PLAY YOUR WAY.", 14, 42, MUTED, 0.49F);
      g.circle(G.W - 26, 29, 13, 0xFFE2F1E8);
      g.center("E", G.W - 26, 24, GREEN, 0.95F);

      int cardX = 10, cardY = 58, cardW = G.W - 20;
      g.round(cardX, cardY, cardW, 98, 14, DEEP_GREEN);
      g.circle(G.W - 30, cardY + 27, 38, 0x18000000);
      g.circle(G.W - 4, cardY + 84, 49, 0x16000000);
      g.text("YOUR BALANCE", 22, cardY + 16, 0xFFCEE8D7, 0.55F);
      g.image(EMERALD_ITEM, 20, cardY + 36, 22, 22, 16, 16);
      long balance = animatedBalance();
      g.text(g.ellipsize(String.format(Locale.ROOT, "%,d", balance), cardW - 62, 1.9F),
         47, cardY + 39, -1, 1.9F);
      g.text(balance == 1 ? "Emerald" : "Emeralds", 48, cardY + 66, 0xFFCEE8D7, 0.58F);
      String balanceCaption = !notice.isBlank() && System.currentTimeMillis() - noticeAt < 2200L
         ? notice : "Fictional currency · saved on this device";
      g.text(g.ellipsize(balanceCaption, cardW - 24, 0.48F), 22, cardY + 84, 0xFFCEE8D7, 0.48F);

      int gap = 8;
      int actionW = (G.W - 20 - gap) / 2;
      action(g, 10, 165, actionW, "＋", "ADD", "500 Emeralds", GREEN, this::addPracticeEmeralds);
      action(g, 10 + actionW + gap, 165, actionW, "↗", "SEND", "To a friend", 0xFF233F32, this::openContacts);
      g.round(10, 226, G.W - 20, 35, 10, 0xFFE8F1E9);
      g.image(Ids.of("textures/app/rainbet.png"), 18, 232, 24, 24, 128, 128);
      g.text("RAINBET", 49, 233, INK, 0.66F);
      g.text("Play with your Emeralds", 49, 245, MUTED, 0.5F);
      g.text("›", G.W - 27, 237, GREEN, 1.2F);
      this.hit(10, 226, G.W - 20, 35, () -> Phone.get().open(Phone.get().app("rainbet")));

      g.text("RECENT ACTIVITY", 14, 278, INK, 0.66F);
      g.right(EmeraldWallet.activity().size() + " items", G.W - 14, 280, MUTED, 0.49F);
      g.hline(12, 294, G.W - 24, LINE);
      List<String> entries = EmeraldWallet.activity();
      this.viewTop = 300;
      this.viewBottom = G.H - 29;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      if (entries.isEmpty()) {
         g.center("Your Emerald activity will appear here.", G.W / 2.0F, y + 20, MUTED, 0.54F);
      } else {
         for (String entry : entries) {
            if (y + 40 > this.viewTop && y < this.viewBottom) {
               String lower = entry.toLowerCase(Locale.ROOT);
               boolean incoming = lower.startsWith("added") || lower.startsWith("received")
                  || lower.startsWith("returned") || lower.contains("you win");
               g.circle(27, y + 17, 11, 0xFFE7F2EA);
               g.center(incoming ? "+" : "−", 27, y + 13, incoming ? GREEN : MUTED, 0.72F);
               g.text(g.ellipsize(entry, G.W - 52, 0.52F), 44, y + 8, INK, 0.52F);
               g.text(incoming ? "ADDED TO BALANCE" : "PAYMENT", 44, y + 21, MUTED, 0.42F);
               g.hline(44, y + 38, G.W - 56, LINE);
            }
            y += 41;
         }
      }
      this.contentHeight = Math.max(0, entries.size() * 41 + 4);
      g.unclip();
   }

   private void drawContacts(G g) {
      header(g, "Send Emeralds", "Choose a friend");
      g.round(12, 57, G.W - 24, 26, 9, 0xFFE8F1E9);
      g.text("Only online, accepted Phone contacts", 20, 66, GREEN, 0.54F);
      List<PhoneData.Person> online = onlineContacts();
      this.viewTop = 91;
      this.viewBottom = G.H - 30;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      if (online.isEmpty()) {
         g.center("No contacts online right now.", G.W / 2.0F, y + 28, MUTED, 0.64F);
         g.center("You and your friend need the mod", G.W / 2.0F, y + 42, MUTED, 0.52F);
         g.center("and the same relay connection.", G.W / 2.0F, y + 53, MUTED, 0.52F);
      } else {
         for (PhoneData.Person person : online) {
            int rowY = y;
            g.round(12, rowY + 2, G.W - 24, 44, 10, -1);
            String name = person.name == null || person.name.isBlank() ? "Player" : person.name;
            g.face(person.id(), name, 20, rowY + 10, 28);
            g.text(g.ellipsize(name, G.W - 90, 0.68F), 57, rowY + 13, INK, 0.68F);
            g.text("Online · Phone contact", 57, rowY + 27, MUTED, 0.48F);
            g.text("›", G.W - 28, rowY + 17, GREEN, 1.0F);
            this.hit(12, rowY + 2, G.W - 24, 44, () -> chooseRecipient(person.uuid));
            y += 50;
         }
      }
      this.contentHeight = online.size() * 50 + 10;
      g.unclip();
      if (!RelayClient.get().connected()) {
         g.text("Connect to your relay to send.", 14, G.H - 43, 0xFF9A5A27, 0.49F);
      } else {
         g.text("Your friend also needs Emerald send support.", 14, G.H - 43, MUTED, 0.46F);
      }
   }

   private void drawAmount(G g) {
      PhoneData.Person recipient = recipientId == null ? null : PhoneData.get().contacts.get(recipientId);
      if (recipient == null) {
         page = Page.CONTACTS;
         return;
      }
      header(g, "Send to " + recipient.name, "Review your payment");
      g.round(14, 58, G.W - 28, 38, 11, -1);
      String name = recipient.name == null || recipient.name.isBlank() ? "Player" : recipient.name;
      g.face(recipient.id(), name, 20, 63, 28);
      g.text(g.ellipsize(name, G.W - 70, 0.65F), 56, 70, INK, 0.65F);
      g.text("Emerald contact", 56, 81, MUTED, 0.46F);

      g.round(16, 110, G.W - 32, 43, 12, 0xFFE8F1E9);
      g.image(EMERALD_ITEM, 26, 120, 22, 22, 16, 16);
      g.text(g.ellipsize(String.format(Locale.ROOT, "%,d", amount()), G.W - 68, 1.55F),
         54, 121, INK, 1.55F);
      g.text(amount() == 1 ? "Emerald" : "Emeralds", G.W - 63, 139, MUTED, 0.47F);

      String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "DEL", "0", "CLR"};
      int gap = 5, width = (G.W - 32 - gap * 2) / 3;
      for (int i = 0; i < keys.length; i++) {
         int col = i % 3, row = i / 3;
         int x = 16 + col * (width + gap);
         int y = 161 + row * 31;
         String key = keys[i];
         g.round(x, y, width, 27, 8, -1);
         boolean utilityKey = key.equals("DEL") || key.equals("CLR");
         g.center(key, x + width / 2.0F, y + 9, utilityKey ? MUTED : INK, utilityKey ? 0.48F : 0.78F);
         this.hit(x, y, width, 27, () -> pressKey(key));
      }

      boolean canSend = RelayClient.get().connected() && recipient.online && amount() > 0
         && amount() <= EmeraldWallet.MAX_TRANSFER && amount() <= EmeraldWallet.credits();
      g.round(12, 294, G.W - 24, 33, 11, canSend ? GREEN : 0xFFA8B7AC);
      g.center(canSend ? "SEND EMERALDS" : amount() > EmeraldWallet.credits() ? "NOT ENOUGH EMERALDS" : "ENTER AN AMOUNT",
         G.W / 2.0F, 306, -1, 0.64F);
      this.hit(12, 294, G.W - 24, 33, () -> sendPayment(recipient));
      g.center("Up to " + String.format(Locale.ROOT, "%,d", EmeraldWallet.MAX_TRANSFER) + " Emeralds per send",
         G.W / 2.0F, 337, MUTED, 0.46F);
      if (!notice.isBlank() && System.currentTimeMillis() - noticeAt < 3000L) {
         g.center(g.ellipsize(notice, G.W - 24, 0.52F), G.W / 2.0F, 351, 0xFF9A5A27, 0.52F);
      }
   }

   private void header(G g, String title, String subtitle) {
      g.text("<", 10, 23, GREEN, 1.1F);
      g.text(g.ellipsize(title, G.W - 38, 0.82F), 30, 22, INK, 0.82F);
      g.text(g.ellipsize(subtitle, G.W - 28, 0.5F), 14, 41, MUTED, 0.5F);
      this.hit(0, 10, 28, 28, this::back);
   }

   private void action(G g, int x, int y, int width, String icon, String title, String subtitle, int color, Runnable run) {
      g.round(x, y, width, 49, 11, color);
      g.circle(x + 18, y + 17, 10, 0x22FFFFFF);
      g.center(icon, x + 18, y + 12, -1, 0.74F);
      g.text(title, x + 33, y + 10, -1, 0.64F);
      g.text(subtitle, x + 10, y + 31, 0xFFDFEAE2, 0.48F);
      this.hit(x, y, width, 49, run);
   }

   private long animatedBalance() {
      long balance = EmeraldWallet.credits();
      long elapsed = System.currentTimeMillis() - balanceAnimationAt;
      if (elapsed < 650L) return Math.round(balanceFrom + (balance - balanceFrom) * Math.max(0.0, elapsed / 650.0));
      balanceFrom = balance;
      return balance;
   }

   private List<PhoneData.Person> onlineContacts() {
      String self = Net.me();
      return PhoneData.get().sortedContacts().stream()
         .filter(person -> person.online && !person.uuid.equalsIgnoreCase(self))
         .toList();
   }

   private void openContacts() {
      page = Page.CONTACTS;
      scroll = scrollTarget = 0;
      notice = "";
      Sounds.play(Sounds.TAP, 1.05F, 0.45F);
   }

   private void chooseRecipient(String uuid) {
      this.recipientId = uuid;
      this.amountText = "0";
      this.notice = "";
      this.page = Page.AMOUNT;
      this.scroll = this.scrollTarget = 0;
      Sounds.play(Sounds.TAP, 1.1F, 0.5F);
   }

   private void addPracticeEmeralds() {
      long before = EmeraldWallet.credits();
      if (EmeraldWallet.addPracticeCredits()) {
         balanceFrom = before;
         balanceAnimationAt = System.currentTimeMillis();
         notice = "500 practice Emeralds added";
         noticeAt = System.currentTimeMillis();
         Sounds.play(Sounds.COIN, 1.08F, 0.7F);
      }
   }

   private void sendPayment(PhoneData.Person recipient) {
      if (!recipient.online || !RelayClient.get().connected()) {
         notice = "Friend must be online on your relay";
         noticeAt = System.currentTimeMillis();
         return;
      }
      long value = amount();
      if (value <= 0 || value > EmeraldWallet.MAX_TRANSFER || value > EmeraldWallet.credits()) return;
      long before = EmeraldWallet.credits();
      if (Net.sendEmeraldPayment(recipient.uuid, value)) {
         balanceFrom = before;
         balanceAnimationAt = System.currentTimeMillis();
         notice = "Sent " + String.format(Locale.ROOT, "%,d", value) + " Emeralds to "
            + (recipient.name == null ? "Player" : recipient.name);
         noticeAt = System.currentTimeMillis();
         page = Page.HOME;
         scroll = scrollTarget = 0;
         Sounds.play(Sounds.SPARKLE, 1.08F, 0.55F);
      } else {
         notice = value > EmeraldWallet.credits() ? "Not enough Emeralds" : "Payment could not be sent";
         noticeAt = System.currentTimeMillis();
      }
   }

   private void pressKey(String key) {
      if (key.equals("CLR")) amountText = "0";
      else if (key.equals("DEL")) deleteDigit();
      else appendDigit(key.charAt(0));
      Sounds.play(Sounds.TAP, 1.15F, 0.32F);
   }

   private void appendDigit(char digit) {
      if (amountText.length() >= 7) return;
      amountText = amountText.equals("0") ? String.valueOf(digit) : amountText + digit;
      if (amount() > EmeraldWallet.MAX_TRANSFER) amountText = Long.toString(EmeraldWallet.MAX_TRANSFER);
   }

   private void deleteDigit() {
      amountText = amountText.length() <= 1 ? "0" : amountText.substring(0, amountText.length() - 1);
   }

   private long amount() {
      try {
         return Long.parseLong(amountText);
      } catch (NumberFormatException invalid) {
         return 0;
      }
   }
}
