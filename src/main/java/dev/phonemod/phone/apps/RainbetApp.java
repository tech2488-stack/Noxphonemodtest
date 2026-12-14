package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.Sounds;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.ui.G;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.resources.Identifier;

public final class RainbetApp extends BaseApp {
   private static final int FELT = 0xFF0D1814;
   private static final int PANEL = 0xFF17251F;
   private static final int GOLD = 0xFFD8B66A;
   private static final int MINT = 0xFF61D59A;
   private static final int MUTED = 0xFFA8B5AD;
   private static final int CARD = 0xFFF5F2E9;
   private static final Identifier EMERALD_ITEM = Identifier.withDefaultNamespace("textures/item/emerald.png");

   enum Game { BLACKJACK, ROULETTE, POKER }
   enum Round { READY, PLAYING, RESULT }
   enum PokerHand {
      NOTHING("No pair", 0), PAIR("Pair (Jacks or better)", 2), TWO_PAIR("Two pair", 3),
      THREE_KIND("Three of a kind", 4), STRAIGHT("Straight", 5), FLUSH("Flush", 7),
      FULL_HOUSE("Full house", 10), FOUR_KIND("Four of a kind", 26),
      STRAIGHT_FLUSH("Straight flush", 51), ROYAL_FLUSH("Royal flush", 251);

      final String label;
      final int multiplier;

      PokerHand(String label, int multiplier) {
         this.label = label;
         this.multiplier = multiplier;
      }
   }

   record Card(int rank, int suit) {
      String rankLabel() {
         return switch (rank) {
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            case 14 -> "A";
            default -> Integer.toString(rank);
         };
      }

      String suitLabel() {
         return String.valueOf("SHCD".charAt(suit));
      }

      String label() {
         return rankLabel() + suitLabel();
      }
   }

   Game game = Game.BLACKJACK;
   Round round = Round.READY;
   private int wager = 10;
   private String rouletteSide = "RED";
   private List<Card> deck = List.of();
   private final List<Card> player = new ArrayList<>();
   private final List<Card> dealer = new ArrayList<>();
   private final boolean[] held = new boolean[5];
   String result = "";
   private long winReturn;
   private int rouletteNumber = -1;
   private long rouletteSpinStartedAt;
   private long rouletteSpinningUntil;
   private long resultAt;
   private long cardsDealtAt;
   private boolean rouletteResultSoundPlayed;

   public RainbetApp() {
      super("rainbet", "Rainbet");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/rainbet.png");
   }

   @Override
   public String description() {
      return "Blackjack, roulette and five-card draw using fictional Emeralds. No cash value or redemption.";
   }

   @Override
   public String developer() {
      return "NoxPhone+";
   }

   @Override
   public String category() {
      return "Games";
   }

   @Override
   public int splashColor() {
      return FELT;
   }

   @Override
   public boolean supportsTablet() {
      return true;
   }

   @Override
   public boolean lightStatusBar() {
      return true;
   }

   @Override
   public void onOpen() {
      Sounds.play(Sounds.OPEN, 1.05F, 0.3F);
   }

   @Override
   public boolean animates() {
      long now = System.currentTimeMillis();
      return now < rouletteSpinningUntil || resultAt > 0 && now < resultAt + 700L
         || cardsDealtAt > 0 && now < cardsDealtAt + 650L || moving(System.nanoTime());
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, FELT);
      g.text("RAINBET", 12, 21, -1, 1.05F);
      g.text("THE PRACTICE TABLE", 12, 38, MUTED, 0.49F);
      g.round(G.W - 96, 14, 84, 25, 12, PANEL);
      g.image(EMERALD_ITEM, G.W - 90, 19, 14, 14, 16, 16);
      g.text(g.ellipsize(String.format(java.util.Locale.ROOT, "%,d", EmeraldWallet.credits()), 53, 0.52F),
         G.W - 70, 22, MINT, 0.52F);
      this.hit(G.W - 99, 10, 87, 33, () -> Phone.get().open(Phone.get().app("emerald")));
      g.text("GAME EMERALDS ONLY · NO CASH VALUE", 12, 49, GOLD, 0.43F);
      int tabWidth = (G.W - 28) / 3;
      this.tab(g, "BLACKJACK", Game.BLACKJACK, 10, 59, tabWidth);
      this.tab(g, "ROULETTE", Game.ROULETTE, 14 + tabWidth, 59, tabWidth);
      this.tab(g, "POKER", Game.POKER, 18 + tabWidth * 2, 59, tabWidth);

      g.round(10, 94, G.W - 20, 35, 10, PANEL);
      g.text("WAGER", 18, 108, MUTED, 0.52F);
      this.smallButton(g, "−", G.W / 2 - 42, 99, 24, 25, this::decreaseWager);
      g.image(EMERALD_ITEM, G.W / 2.0F - 14, 107, 12, 12, 16, 16);
      g.text(Integer.toString(wager), G.W / 2.0F + 1, 108, -1, 0.56F);
      this.smallButton(g, "+", G.W / 2 + 20, 99, 24, 25, this::increaseWager);
      this.drawGame(g);
   }

   private void tab(G g, String label, Game choice, int x, int y, int width) {
      boolean selected = game == choice;
      g.round(x, y, width, 27, 8, selected ? 0xFF315D45 : PANEL);
      g.center(label, x + width / 2.0F, y + 10, selected ? MINT : MUTED, 0.48F);
      if (selected) g.round(x + 7, y + 24, width - 14, 2, 1, MINT);
      this.hit(x, y, width, 27, () -> selectGame(choice));
   }

   private void drawGame(G g) {
      if (game == Game.BLACKJACK) drawBlackjack(g);
      else if (game == Game.ROULETTE) drawRoulette(g);
      else drawPoker(g);
   }

   private void drawBlackjack(G g) {
      g.text("BLACKJACK", 14, 148, GOLD, 0.64F);
      String dealerTotal = round == Round.READY ? "—" : round == Round.PLAYING ? "?" : Integer.toString(blackjackScore(dealer));
      g.right("Dealer " + dealerTotal, G.W - 14, 149, MUTED, 0.54F);
      drawCards(g, dealer, 171, round == Round.PLAYING ? 1 : -1);
      g.hline(14, 221, G.W - 28, 0xFF2C3B32);
      g.text("YOUR HAND", 14, 234, MUTED, 0.49F);
      g.right(round == Round.READY ? "—" : "TOTAL  " + blackjackScore(player), G.W - 14, 233, MINT, 0.59F);
      drawCards(g, player, 251, -1);
      drawResult(g, 302);
      if (round == Round.PLAYING) {
         this.actionButton(g, "HIT", 12, 333, (G.W - 30) / 2, 31, PANEL, -1, this::hit);
         this.actionButton(g, "STAND", 18 + (G.W - 30) / 2, 333, (G.W - 30) / 2, 31, 0xFF28734D, -1, this::stand);
      } else {
         this.wagerButton(g, "DEAL HAND  ·  " + wager + " EMERALDS", this::dealBlackjack);
      }
   }

   private void drawRoulette(G g) {
      g.text("EUROPEAN ROULETTE", 14, 148, GOLD, 0.64F);
      g.text("Pick a color. A win returns 2× your wager.", 14, 163, MUTED, 0.49F);
      int chipW = (G.W - 36) / 2;
      this.actionButton(g, "RED", 12, 184, chipW, 29, 0xFF963A43, -1, () -> rouletteSide = "RED");
      this.actionButton(g, "BLACK", 24 + chipW, 184, chipW, 29, 0xFF252A27, -1, () -> rouletteSide = "BLACK");
      boolean spinning = System.currentTimeMillis() < rouletteSpinningUntil;
      int shownNumber = rouletteNumber;
      if (spinning) {
         long frame = (System.currentTimeMillis() - rouletteSpinStartedAt) / 65L;
         shownNumber = (int)Math.floorMod(frame * 11L + rouletteSpinStartedAt, 37L);
      }
      g.circle(G.W / 2, 247, 31, 0xFF9A7940);
      g.circle(G.W / 2, 247, 25, 0xFF143D2D);
      g.circle(G.W / 2, 247, 8, 0xFF0B2118);
      g.center(shownNumber < 0 ? rouletteSide : Integer.toString(shownNumber), G.W / 2.0F, 242,
         shownNumber < 0 ? GOLD : rouletteColor(shownNumber).equals("RED") ? 0xFFFF7777 :
            rouletteColor(shownNumber).equals("BLACK") ? -1 : MINT, 0.67F);
      g.center(spinning ? "THE WHEEL IS SPINNING" : rouletteNumber < 0 ? "READY TO SPIN" : rouletteColor(rouletteNumber), G.W / 2.0F, 282,
         MUTED, 0.47F);
      if (!spinning) {
         if (rouletteNumber >= 0 && !rouletteResultSoundPlayed) {
            rouletteResultSoundPlayed = true;
            Sounds.play(winReturn > 0 ? Sounds.SPARKLE : Sounds.CLOSE, winReturn > 0 ? 1.15F : 0.95F, 0.7F);
         }
         drawResult(g, 305);
      } else {
         g.center("Good luck!", G.W / 2.0F, 308, GOLD, 0.5F);
      }
      if (spinning) {
         g.round(12, 333, G.W - 24, 31, 9, PANEL);
         g.center("SPINNING…", G.W / 2.0F, 345, MUTED, 0.62F);
      } else {
         this.wagerButton(g, "SPIN  ·  " + wager + " EMERALDS", this::spinRoulette);
      }
   }

   private void drawPoker(G g) {
      g.text("FIVE-CARD DRAW", 14, 148, GOLD, 0.64F);
      g.text(round == Round.PLAYING ? "Tap cards to hold, then draw." : "Build a hand. Jacks or better pays.", 14, 164, MUTED, 0.49F);
      for (int i = 0; i < player.size(); i++) {
         int width = Math.min(34, (G.W - 30) / 5);
         int gap = 4;
         int total = width * 5 + gap * 4;
         int x = (G.W - total) / 2 + i * (width + gap);
         long cardAge = System.currentTimeMillis() - cardsDealtAt - i * 55L;
         float progress = cardsDealtAt == 0 ? 1.0F : Math.clamp(cardAge / 180.0F, 0.0F, 1.0F);
         int cardY = 188 + Math.round((1.0F - progress) * 14.0F);
         g.round(x, cardY, width, 58, 6, held[i] ? 0xFF538B62 : CARD);
         g.text(player.get(i).rankLabel(), x + 5, cardY + 6, player.get(i).suit == 1 || player.get(i).suit == 3 ? 0xFFB33D42 : 0xFF202824, 0.78F);
         g.center(player.get(i).suitLabel(), x + width / 2.0F, cardY + 32,
            player.get(i).suit == 1 || player.get(i).suit == 3 ? 0xFFB33D42 : 0xFF202824, 0.55F);
         if (round == Round.PLAYING) {
            g.center(held[i] ? "HELD" : "HOLD", x + width / 2.0F, cardY + 48, held[i] ? -1 : 0xFF58635B, 0.38F);
            int card = i;
            this.hit(x, cardY, width, 58, () -> {
               held[card] = !held[card];
               Sounds.play(Sounds.TOGGLE, held[card] ? 1.15F : 0.95F, 0.45F);
            });
         }
      }
      g.text("PAIR 2×   TWO PAIR 3×   THREE 4×", 14, 263, MUTED, 0.44F);
      drawResult(g, 290);
      if (round == Round.PLAYING) {
         this.actionButton(g, "DRAW HAND", 12, 333, G.W - 24, 31, 0xFF28734D, -1, this::drawPoker);
      } else {
         this.wagerButton(g, "DEAL  ·  " + wager + " EMERALDS", this::dealPoker);
      }
   }

   private void drawResult(G g, int y) {
      if (!result.isEmpty()) {
         long age = System.currentTimeMillis() - resultAt;
         if (winReturn > 0 && age < 700L) {
            int radius = 4 + (int)(age / 45L);
            int alpha = Math.max(0, 100 - (int)(age / 7L));
            g.circle(G.W - 23, y + 3, radius, alpha << 24 | MINT & 0xFFFFFF);
         }
         g.text(g.ellipsize(result, G.W - 28, 0.55F), 14, y, winReturn > 0 ? MINT : GOLD, 0.55F);
      }
      if (winReturn > 0) g.right("RETURN  " + winReturn + " EMERALDS", G.W - 14, y + 13, MINT, 0.43F);
   }

   private void drawCards(G g, List<Card> cards, int y, int hidden) {
      if (cards.isEmpty()) {
         g.round(14, y, 44, 44, 6, 0xFF23332A);
         g.center("—", 36, y + 18, MUTED, 0.8F);
         return;
      }
      int gap = 4;
      int width = Math.min(34, (G.W - 28 - (cards.size() - 1) * gap) / cards.size());
      int total = cards.size() * width + (cards.size() - 1) * gap;
      int x0 = (G.W - total) / 2;
      for (int i = 0; i < cards.size(); i++) {
         Card card = cards.get(i);
         int x = x0 + i * (width + gap);
         if (i == hidden) {
            g.round(x, y, width, 44, 6, 0xFF315D45);
            g.center("?", x + width / 2.0F, y + 16, MINT, 1.0F);
         } else {
            g.round(x, y, width, 44, 6, CARD);
            boolean red = card.suit == 1 || card.suit == 3;
            g.text(card.rankLabel(), x + 4, y + 5, red ? 0xFFB33D42 : 0xFF202824, 0.7F);
            g.center(card.suitLabel(), x + width / 2.0F, y + 25,
               red ? 0xFFB33D42 : 0xFF202824, 0.48F);
         }
      }
   }

   private void smallButton(G g, String label, int x, int y, int w, int h, Runnable action) {
      g.round(x, y, w, h, 7, 0xFF26362D);
      g.center(label, x + w / 2.0F, y + 8, -1, 0.85F);
      this.hit(x, y, w, h, () -> {
         Sounds.play(Sounds.TAP, 1.05F, 0.4F);
         action.run();
      });
   }

   private void actionButton(G g, String label, int x, int y, int w, int h, int bg, int fg, Runnable action) {
      g.round(x, y, w, h, 9, bg);
      g.center(label, x + w / 2.0F, y + (h - 7) / 2.0F, fg, 0.62F);
      this.hit(x, y, w, h, () -> {
         Sounds.play(Sounds.TAP, 1.0F, 0.5F);
         action.run();
      });
   }

   private void wagerButton(G g, String label, Runnable action) {
      boolean enough = EmeraldWallet.credits() >= wager;
      this.actionButton(g, enough ? label : "ADD EMERALDS IN WALLET", 12, 333, G.W - 24, 31,
         enough ? 0xFF28734D : 0xFF6D5830, -1,
         enough ? action : () -> Phone.get().open(Phone.get().app("emerald")));
   }

   void selectGame(Game choice) {
      if (game == choice) return;
      boolean abandoned = round == Round.PLAYING;
      game = choice;
      round = Round.READY;
      result = abandoned ? "Previous hand forfeited · wager lost" : "";
      winReturn = 0;
      player.clear();
      dealer.clear();
      for (int i = 0; i < held.length; i++) held[i] = false;
      rouletteNumber = -1;
      rouletteSpinningUntil = 0;
      Sounds.play(Sounds.TAP, 1.0F, 0.45F);
   }

   private void decreaseWager() {
      wager = Math.max(10, wager - 10);
   }

   private void increaseWager() {
      long balance = EmeraldWallet.credits();
      if (balance >= wager + 10L) wager = Math.min(wager + 10, (int)Math.min(Integer.MAX_VALUE, balance));
   }

   private boolean startBet(String name) {
      if (!EmeraldWallet.change(-wager, "Rainbet " + name + " bet · " + wager + " Emeralds")) {
         result = "Not enough Emeralds. Add more in Emerald.";
         return false;
      }
      winReturn = 0;
      result = "";
      return true;
   }

   private void settle(long payout, String message) {
      if (payout > 0) EmeraldWallet.change(payout, "Rainbet " + message + " · +" + payout + " Emeralds");
      winReturn = payout;
      result = message;
      round = Round.RESULT;
      resultAt = System.currentTimeMillis();
      if (game != Game.ROULETTE) {
         Sounds.play(payout > 0 ? Sounds.SPARKLE : Sounds.CLOSE, payout > 0 ? 1.12F : 0.95F, 0.65F);
      }
   }

   private void dealBlackjack() {
      if (!startBet("blackjack")) return;
      deck = newDeck();
      player.clear();
      dealer.clear();
      player.add(drawCard());
      dealer.add(drawCard());
      player.add(drawCard());
      dealer.add(drawCard());
      round = Round.PLAYING;
      if (blackjackScore(player) == 21) stand();
   }

   private void hit() {
      if (round != Round.PLAYING) return;
      player.add(drawCard());
      if (blackjackScore(player) > 21) settle(0, "Bust — bet lost");
   }

   private void stand() {
      if (round != Round.PLAYING) return;
      while (blackjackScore(dealer) < 17) dealer.add(drawCard());
      int yours = blackjackScore(player);
      int theirs = blackjackScore(dealer);
      if (theirs > 21 || yours > theirs) settle((long)wager * 2, "You win");
      else if (yours == theirs) settle(wager, "Push — bet returned");
      else settle(0, "Dealer wins");
   }

   private void spinRoulette() {
      if (!startBet("roulette")) return;
      rouletteNumber = ThreadLocalRandom.current().nextInt(37);
      rouletteSpinStartedAt = System.currentTimeMillis();
      rouletteSpinningUntil = rouletteSpinStartedAt + 1300L;
      rouletteResultSoundPlayed = false;
      Sounds.play(Sounds.COIN, 0.85F, 0.7F);
      String color = rouletteColor(rouletteNumber);
      settle(rouletteWins(rouletteNumber, rouletteSide) ? (long)wager * 2 : 0,
         rouletteNumber + " " + color + (rouletteWins(rouletteNumber, rouletteSide) ? " — you win" : " — bet lost"));
   }

   private void dealPoker() {
      if (!startBet("poker")) return;
      deck = newDeck();
      player.clear();
      for (int i = 0; i < 5; i++) player.add(drawCard());
      for (int i = 0; i < held.length; i++) held[i] = false;
      cardsDealtAt = System.currentTimeMillis();
      Sounds.play(Sounds.SEND, 1.12F, 0.55F);
      round = Round.PLAYING;
   }

   private void drawPoker() {
      if (round != Round.PLAYING) return;
      for (int i = 0; i < player.size(); i++) {
         if (!held[i]) player.set(i, drawCard());
      }
      cardsDealtAt = System.currentTimeMillis();
      Sounds.play(Sounds.SEND, 1.18F, 0.55F);
      PokerHand hand = pokerHand(player);
      long payout = (long)wager * hand.multiplier;
      settle(payout, hand.label + (payout == 0 ? " — bet lost" : " — you win"));
   }

   static int blackjackScore(List<Card> cards) {
      int score = 0;
      int aces = 0;
      for (Card card : cards) {
         if (card.rank == 14) {
            score += 11;
            aces++;
         } else {
            score += Math.min(card.rank, 10);
         }
      }
      while (score > 21 && aces-- > 0) score -= 10;
      return score;
   }

   static String rouletteColor(int number) {
      if (number == 0) return "GREEN";
      return (number >= 1 && number <= 10 || number >= 19 && number <= 28)
         ? (number % 2 == 1 ? "RED" : "BLACK")
         : (number % 2 == 0 ? "RED" : "BLACK");
   }

   static boolean rouletteWins(int number, String side) {
      return number > 0 && rouletteColor(number).equals(side);
   }

   static PokerHand pokerHand(List<Card> cards) {
      if (cards.size() != 5) throw new IllegalArgumentException("Poker hands must contain five cards");
      int[] counts = new int[15];
      boolean flush = true;
      boolean distinctRanks = true;
      int suit = cards.get(0).suit;
      int min = 15, max = 1;
      for (Card card : cards) {
         counts[card.rank]++;
         distinctRanks &= counts[card.rank] == 1;
         flush &= card.suit == suit;
         min = Math.min(min, card.rank);
         max = Math.max(max, card.rank);
      }
      boolean straight = distinctRanks && max - min == 4;
      if (!straight && counts[14] == 1 && counts[2] == 1 && counts[3] == 1 && counts[4] == 1 && counts[5] == 1) {
         straight = true;
      }
      if (flush && straight) return max == 14 && min == 10 ? PokerHand.ROYAL_FLUSH : PokerHand.STRAIGHT_FLUSH;

      int pairs = 0, three = 0, four = 0, pairRank = 0;
      for (int rank = 2; rank <= 14; rank++) {
         if (counts[rank] == 4) four++;
         else if (counts[rank] == 3) three++;
         else if (counts[rank] == 2) {
            pairs++;
            pairRank = rank;
         }
      }
      if (four > 0) return PokerHand.FOUR_KIND;
      if (three > 0 && pairs > 0) return PokerHand.FULL_HOUSE;
      if (flush) return PokerHand.FLUSH;
      if (straight) return PokerHand.STRAIGHT;
      if (three > 0) return PokerHand.THREE_KIND;
      if (pairs == 2) return PokerHand.TWO_PAIR;
      if (pairs == 1 && pairRank >= 11) return PokerHand.PAIR;
      return PokerHand.NOTHING;
   }

   private static List<Card> newDeck() {
      List<Card> cards = new ArrayList<>(52);
      for (int suit = 0; suit < 4; suit++) {
         for (int rank = 2; rank <= 14; rank++) cards.add(new Card(rank, suit));
      }
      Collections.shuffle(cards);
      return cards;
   }

   private Card drawCard() {
      return deck.remove(deck.size() - 1);
   }

   private static String cards(List<Card> cards) {
      return cards.stream().map(Card::label).reduce((a, b) -> a + "  " + b).orElse("—");
   }
}
