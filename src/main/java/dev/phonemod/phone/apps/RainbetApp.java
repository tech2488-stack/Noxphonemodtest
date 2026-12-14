package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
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

   public RainbetApp() {
      super("rainbet", "Rainbet");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/rainbet.png");
   }

   @Override
   public String description() {
      return "Local casino games using Emerald practice credits only. Credits have no cash value and cannot be redeemed.";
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
   protected void draw(G g, int mx, int my, float pt) {
      g.fill(0, 0, G.W, G.H, FELT);
      g.text("RAINBET", 12, 21, -1, 1.05F);
      g.text("THE PRACTICE TABLE", 12, 38, MUTED, 0.49F);
      g.round(G.W - 79, 14, 67, 25, 12, PANEL);
      g.text(EmeraldWallet.credits() + " CR", G.W - 70, 23, MINT, 0.62F);
      this.hit(G.W - 82, 10, 72, 33, () -> Phone.get().open(Phone.get().app("emerald")));
      g.text("PRACTICE CREDITS ONLY · NO CASH VALUE", 12, 49, GOLD, 0.46F);
      int tabWidth = (G.W - 28) / 3;
      this.tab(g, "BLACKJACK", Game.BLACKJACK, 10, 59, tabWidth);
      this.tab(g, "ROULETTE", Game.ROULETTE, 14 + tabWidth, 59, tabWidth);
      this.tab(g, "POKER", Game.POKER, 18 + tabWidth * 2, 59, tabWidth);

      g.round(10, 94, G.W - 20, 35, 10, PANEL);
      g.text("WAGER", 18, 108, MUTED, 0.52F);
      this.smallButton(g, "−", 56, 99, 24, 25, this::decreaseWager);
      g.center(wager + " CR", G.W / 2.0F, 107, -1, 0.68F);
      this.smallButton(g, "+", G.W - 80, 99, 24, 25, this::increaseWager);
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
         this.wagerButton(g, "DEAL HAND  ·  " + wager + " CR", this::dealBlackjack);
      }
   }

   private void drawRoulette(G g) {
      g.text("EUROPEAN ROULETTE", 14, 148, GOLD, 0.64F);
      g.text("Pick a color. A win returns 2× your wager.", 14, 163, MUTED, 0.49F);
      int chipW = (G.W - 36) / 2;
      this.actionButton(g, "RED", 12, 184, chipW, 29, 0xFF963A43, -1, () -> rouletteSide = "RED");
      this.actionButton(g, "BLACK", 24 + chipW, 184, chipW, 29, 0xFF252A27, -1, () -> rouletteSide = "BLACK");
      g.circle(G.W / 2, 247, 31, 0xFF9A7940);
      g.circle(G.W / 2, 247, 25, 0xFF143D2D);
      g.circle(G.W / 2, 247, 8, 0xFF0B2118);
      g.center(rouletteNumber < 0 ? rouletteSide : Integer.toString(rouletteNumber), G.W / 2.0F, 242,
         rouletteNumber < 0 ? GOLD : rouletteColor(rouletteNumber).equals("RED") ? 0xFFFF7777 :
            rouletteColor(rouletteNumber).equals("BLACK") ? -1 : MINT, 0.67F);
      g.center(rouletteNumber < 0 ? "READY TO SPIN" : rouletteColor(rouletteNumber), G.W / 2.0F, 282,
         MUTED, 0.47F);
      drawResult(g, 305);
      this.wagerButton(g, "SPIN  ·  " + wager + " CR", this::spinRoulette);
   }

   private void drawPoker(G g) {
      g.text("FIVE-CARD DRAW", 14, 148, GOLD, 0.64F);
      g.text(round == Round.PLAYING ? "Tap cards to hold, then draw." : "Build a hand. Jacks or better pays.", 14, 164, MUTED, 0.49F);
      for (int i = 0; i < player.size(); i++) {
         int width = Math.min(34, (G.W - 30) / 5);
         int gap = 4;
         int total = width * 5 + gap * 4;
         int x = (G.W - total) / 2 + i * (width + gap);
         g.round(x, 188, width, 58, 6, held[i] ? 0xFF538B62 : CARD);
         g.text(player.get(i).rankLabel(), x + 5, 194, player.get(i).suit == 1 || player.get(i).suit == 3 ? 0xFFB33D42 : 0xFF202824, 0.78F);
         g.center(player.get(i).suitLabel(), x + width / 2.0F, 220,
            player.get(i).suit == 1 || player.get(i).suit == 3 ? 0xFFB33D42 : 0xFF202824, 0.55F);
         if (round == Round.PLAYING) {
            g.center(held[i] ? "HELD" : "HOLD", x + width / 2.0F, 236, held[i] ? -1 : 0xFF58635B, 0.38F);
            int card = i;
            this.hit(x, 185, width, 63, () -> held[card] = !held[card]);
         }
      }
      g.text("PAIR 2×   TWO PAIR 3×   THREE 4×", 14, 263, MUTED, 0.44F);
      drawResult(g, 290);
      if (round == Round.PLAYING) {
         this.actionButton(g, "DRAW HAND", 12, 333, G.W - 24, 31, 0xFF28734D, -1, this::drawPoker);
      } else {
         this.wagerButton(g, "DEAL  ·  " + wager + " CR", this::dealPoker);
      }
   }

   private void drawResult(G g, int y) {
      if (!result.isEmpty()) {
         g.text(g.ellipsize(result, G.W - 28, 0.55F), 14, y, winReturn > 0 ? MINT : GOLD, 0.55F);
      }
      if (winReturn > 0) g.right("RETURN  " + winReturn + " CR", G.W - 14, y + 13, MINT, 0.5F);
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
      this.hit(x, y, w, h, action);
   }

   private void actionButton(G g, String label, int x, int y, int w, int h, int bg, int fg, Runnable action) {
      g.round(x, y, w, h, 9, bg);
      g.center(label, x + w / 2.0F, y + (h - 7) / 2.0F, fg, 0.62F);
      this.hit(x, y, w, h, action);
   }

   private void wagerButton(G g, String label, Runnable action) {
      boolean enough = EmeraldWallet.credits() >= wager;
      this.actionButton(g, enough ? label : "ADD CREDITS IN EMERALD", 12, 333, G.W - 24, 31,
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
   }

   private void decreaseWager() {
      wager = Math.max(10, wager - 10);
   }

   private void increaseWager() {
      long balance = EmeraldWallet.credits();
      if (balance >= wager + 10L) wager = Math.min(wager + 10, (int)Math.min(Integer.MAX_VALUE, balance));
   }

   private boolean startBet(String name) {
      if (!EmeraldWallet.change(-wager, "Rainbet " + name + " bet · " + wager + " CR")) {
         result = "Not enough credits. Top up in Emerald.";
         return false;
      }
      winReturn = 0;
      result = "";
      return true;
   }

   private void settle(long payout, String message) {
      if (payout > 0) EmeraldWallet.change(payout, "Rainbet " + message + " · +" + payout + " CR");
      winReturn = payout;
      result = message;
      round = Round.RESULT;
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
      round = Round.PLAYING;
   }

   private void drawPoker() {
      if (round != Round.PLAYING) return;
      for (int i = 0; i < player.size(); i++) {
         if (!held[i]) player.set(i, drawCard());
      }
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
