package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.ui.G;
import java.util.List;
import net.minecraft.resources.Identifier;

public final class EmeraldApp extends BaseApp {
   private static final int GREEN = 0xFF087C51;
   private static final int DEEP_GREEN = 0xFF07533C;
   private static final int INK = 0xFF13231B;
   private static final int MUTED = 0xFF718077;
   private static final int PAPER = 0xFFF5F8F5;
   private static final int LINE = 0xFFE2E9E3;

   public EmeraldApp() {
      super("emerald", "Emerald");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/emerald.png");
   }

   @Override
   public String description() {
      return "Your local practice-credit wallet. Credits are fictional, have no cash value and cannot be redeemed.";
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
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, PAPER);
      g.text("EMERALD", 14, 23, INK, 0.9F);
      g.text("YOUR WALLET", 14, 39, MUTED, 0.56F);
      g.circle(G.W - 25, 29, 13, 0xFFE2F1E8);
      g.center("E", G.W - 25, 24, GREEN, 0.95F);

      int cardX = 10, cardY = 58, cardW = G.W - 20, cardH = 112;
      g.round(cardX, cardY, cardW, cardH, 14, DEEP_GREEN);
      g.circle(G.W - 30, cardY + 27, 38, 0x18000000);
      g.circle(G.W - 4, cardY + 89, 49, 0x16000000);
      g.text("AVAILABLE PRACTICE CREDITS", 22, cardY + 17, 0xFFCEE8D7, 0.55F);
      g.text(g.ellipsize(EmeraldWallet.credits() + " CR", cardW - 26, 2.0F), 20, cardY + 38, -1, 2.0F);
      g.hline(20, cardY + 78, cardW - 20, 0x556FC19A);
      g.text("Fictional credits · stored on this device", 22, cardY + 88, 0xFFCEE8D7, 0.52F);

      int gap = 8;
      int actionW = (G.W - 20 - gap) / 2;
      action(g, 10, 182, actionW, "＋", "ADD 500", "Practice credits", GREEN,
         EmeraldWallet::addPracticeCredits);
      action(g, 10 + actionW + gap, 182, actionW, "R", "PLAY", "Rainbet games", 0xFF233F32,
         () -> Phone.get().open(Phone.get().app("rainbet")));

      g.text("ACTIVITY", 14, 246, INK, 0.76F);
      g.right(EmeraldWallet.activity().size() + " recent", G.W - 14, 248, MUTED, 0.52F);
      g.hline(12, 263, G.W - 24, LINE);
      List<String> entries = EmeraldWallet.activity();
      this.viewTop = 269;
      this.viewBottom = G.H - 12;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      if (entries.isEmpty()) {
         g.center("Your wallet activity will show here.", G.W / 2.0F, y + 23, MUTED, 0.58F);
      } else {
         for (String entry : entries) {
            if (y + 44 > this.viewTop && y < this.viewBottom) {
               g.circle(28, y + 20, 13, 0xFFE7F2EA);
               String normalized = entry.toLowerCase(java.util.Locale.ROOT);
               boolean incoming = normalized.startsWith("added") || normalized.contains("you win")
                  || normalized.contains("returned");
               g.center(incoming ? "+" : "−", 28, y + 16, incoming ? GREEN : MUTED, 0.8F);
               g.text(g.ellipsize(entry, G.W - 58, 0.59F), 49, y + 12, INK, 0.59F);
               g.text(incoming ? "CREDITED" : "GAME PLAY", 49, y + 25, MUTED, 0.47F);
               g.hline(49, y + 43, G.W - 61, LINE);
            }
            y += 46;
         }
      }
      this.contentHeight = Math.max(0, entries.size() * 46 + 6);
      g.unclip();
      g.round(10, G.H - 25, G.W - 20, 16, 8, 0xFFE8EFE9);
      g.center("DEMO CREDITS ONLY  ·  NO CASH VALUE", G.W / 2.0F, G.H - 20, MUTED, 0.46F);
   }

   private void action(G g, int x, int y, int width, String icon, String title, String subtitle, int color, Runnable run) {
      g.round(x, y, width, 54, 11, color);
      g.circle(x + 19, y + 18, 11, 0x22FFFFFF);
      g.center(icon, x + 19, y + 13, -1, 0.82F);
      g.text(title, x + 36, y + 12, -1, 0.7F);
      g.text(subtitle, x + 12, y + 35, 0xFFDFEAE2, 0.51F);
      this.hit(x, y, width, 54, run);
   }
}
