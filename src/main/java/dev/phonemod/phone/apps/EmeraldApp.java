package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.api.App;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.Theme;
import java.util.List;
import net.minecraft.resources.Identifier;

public final class EmeraldApp extends BaseApp {
   public EmeraldApp() {
      super("emerald", "Emerald");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/stats.png");
   }

   @Override
   public String description() {
      return "A local demo wallet for non-redeemable practice credits. No real money, deposits or withdrawals.";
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
   protected void draw(G g, int mx, int my, float pt) {
      this.background(g);
      this.largeTitle(g, "Emerald", null, null);
      g.text("PRACTICE WALLET", 12, 53, Theme.sub(), 0.58F);
      g.text(g.ellipsize(EmeraldWallet.credits() + " credits", G.W - 24, 1.8F), 12, 70, Theme.text(), 1.8F);
      g.text("No cash value · local to this game", 12, 99, Theme.sub(), 0.58F);
      this.button(g, "ADD 500 PRACTICE CREDITS", 12, 120, G.W - 24, 30, Theme.field(), Theme.text(),
         EmeraldWallet::addPracticeCredits);
      this.button(g, "OPEN RAINBET", 12, 158, G.W - 24, 30, Theme.GREEN, -1,
         () -> Phone.get().open(Phone.get().app("rainbet")));
      g.text("RECENT ACTIVITY", 12, 208, Theme.sub(), 0.58F);
      List<String> entries = EmeraldWallet.activity();
      this.viewTop = 225;
      this.viewBottom = G.H - 10;
      int y = this.viewTop - (int)this.scroll;
      g.clip(0, this.viewTop, G.W, this.viewBottom - this.viewTop);
      if (entries.isEmpty()) {
         g.text("Your wallet activity will appear here.", 12, y, Theme.sub(), 0.6F);
      } else {
         for (String entry : entries) {
            g.round(10, y, G.W - 20, 28, 8, Theme.bg2());
            g.text(g.ellipsize(entry, G.W - 38, 0.58F), 18, y + 10, Theme.text(), 0.58F);
            y += 34;
         }
      }
      this.contentHeight = entries.size() * 34 + 8;
      g.unclip();
   }
}
