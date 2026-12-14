package dev.phonemod.phone.apps;

import dev.phonemod.phone.Ids;
import dev.phonemod.phone.Phone;
import dev.phonemod.phone.data.EmeraldWallet;
import dev.phonemod.phone.ui.G;
import dev.phonemod.phone.ui.Theme;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.resources.Identifier;

public final class RainbetApp extends BaseApp {
   private enum Game { BLACKJACK, ROULETTE, POKER }
   private enum Round { READY, PLAYING, RESULT }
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
      String label() {
         String face = switch (rank) {
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            case 14 -> "A";
            default -> Integer.toString(rank);
         };
         return face + " " + "SHDC".charAt(suit);
      }
   }

   private Game game = Game.BLACKJACK;
   private Round round = Round.READY;
   private int wager = 10;
   private String rouletteSide = "RED";
   private List<Card> deck = List.of();
   private final List<Card> player = new ArrayList<>();
   private final List<Card> dealer = new ArrayList<>();
   private final boolean[] held = new boolean[5];
   private String result = "";
   private long winReturn;

   public RainbetApp() {
      super("rainbet", "Rainbet");
   }

   @Override
   public Identifier icon() {
      return Ids.of("textures/app/clock.png");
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
   public boolean supportsTablet() {
      return true;
   }

   @Override
   protected void draw(G g, int mx, int my, float pt) {
      this.background(g);
      this.largeTitle(g, "Rainbet", null, null);
      g.text("DEMO CREDITS ONLY · NO CASH VALUE", 12, 43, Theme.sub(), 0.52F);
      g.right(EmeraldWallet.credits() + " CR", G.W - 12, 43, Theme.GREEN, 0.65F);

      int tabWidth = (G.W - 28) / 3;
      this.tab(g, "Blackjack", Game.BLACKJACK, 10, 58, tabWidth);
      this.tab(g, "Roulette", Game.ROULETTE, 14 + tabWidth, 58, tabWidth);
      this.tab(g, "Poker", Game.POKER, 18 + tabWidth * 2, 58, tabWidth);

      g.round(10, 88, G.W - 20, 33, 10, Theme.bg2());
      g.text("BET", 18, 101, Theme.sub(), 0.58F);
      this.button(g, "−", 48, 94, 24, 22, Theme.field(), Theme.text(), () -> adjustWager(-10));
      g.center(wager + " CR", G.W / 2.0F, 101, Theme.text(), 0.72F);
      this.button(g, "+", G.W - 72, 94, 24, 22, Theme.field(), Theme.text(), () -> adjustWager(10));

      if (EmeraldWallet.credits() < 10 && round != Round.PLAYING) {
         g.text("Out of credits?", 12, 136, Theme.sub(), 0.62F);
         this.button(g, "GET PRACTICE CREDITS IN EMERALD", 10, 151, G.W - 20, 26, Theme.field(),
            Theme.text(), () -> Phone.get().open(Phone.get().app("emerald")));
      } else {
         this.drawGame(g);
      }
   }

   private void tab(G g, String label, Game choice, int x, int y, int width) {
      int color = game == choice ? Theme.GREEN : Theme.field();
      this.button(g, label, x, y, width, 22, color, game == choice ? -1 : Theme.text(), () -> selectGame(choice));
   }

   private void drawGame(G g) {
      if (game == Game.BLACKJACK) drawBlackjack(g);
      else if (game == Game.ROULETTE) drawRoulette(g);
      else drawPoker(g);
   }

   private void drawBlackjack(G g) {
      g.text("BLACKJACK", 12, 137, Theme.sub(), 0.58F);
      g.text(round == Round.READY ? "Deal to start a hand" : "Dealer: " + cards(dealer), 12, 157, Theme.text(), 0.68F);
      g.text(round == Round.READY ? "" : "You: " + cards(player), 12, 179, Theme.text(), 0.68F);
      if (round != Round.READY) g.text("Your total: " + blackjackScore(player), 12, 198, Theme.sub(), 0.6F);
      drawResult(g, 222);
      if (round == Round.PLAYING) {
         this.button(g, "HIT", 12, 316, (G.W - 30) / 2, 30, Theme.field(), Theme.text(), this::hit);
         this.button(g, "STAND", 18 + (G.W - 30) / 2, 316, (G.W - 30) / 2, 30, Theme.GREEN, -1, this::stand);
      } else {
         drawDealButton(g, "DEAL", this::dealBlackjack);
      }
   }

   private void drawRoulette(G g) {
      g.text("EUROPEAN ROULETTE", 12, 137, Theme.sub(), 0.58F);
      g.text("Choose a color · 2× return on a win", 12, 156, Theme.text(), 0.6F);
      this.button(g, "RED", 12, 177, (G.W - 30) / 2, 28, 0xFFB63B42, -1, () -> rouletteSide = "RED");
      this.button(g, "BLACK", 18 + (G.W - 30) / 2, 177, (G.W - 30) / 2, 28, 0xFF27272A, -1,
         () -> rouletteSide = "BLACK");
      g.text("Selected: " + rouletteSide, 12, 217, Theme.text(), 0.65F);
      drawResult(g, 238);
      drawDealButton(g, "SPIN", this::spinRoulette);
   }

   private void drawPoker(G g) {
      g.text("FIVE-CARD DRAW", 12, 137, Theme.sub(), 0.58F);
      g.text(round == Round.READY ? "Deal, hold cards, then draw" : "Tap cards to hold", 12, 156, Theme.text(), 0.6F);
      for (int i = 0; i < player.size(); i++) {
         int x = 10 + i * (G.W - 20) / 5;
         int width = (G.W - 28) / 5;
         g.round(x, 179, width, 42, 6, held[i] ? Theme.GREEN : Theme.bg2());
         g.center(player.get(i).label(), x + width / 2.0F, 192, Theme.text(), 0.65F);
         if (round == Round.PLAYING) {
            g.center(held[i] ? "HOLD" : "DRAW", x + width / 2.0F, 207, held[i] ? -1 : Theme.sub(), 0.42F);
            int card = i;
            this.hit(x, 179, width, 42, () -> held[card] = !held[card]);
         }
      }
      drawResult(g, 237);
      if (round == Round.PLAYING) {
         this.button(g, "DRAW", 12, 316, G.W - 24, 30, Theme.GREEN, -1, this::drawPoker);
      } else {
         drawDealButton(g, "DEAL", this::dealPoker);
      }
   }

   private void drawResult(G g, int y) {
      if (!result.isEmpty()) g.text(g.ellipsize(result, G.W - 24, 0.65F), 12, y, Theme.text(), 0.65F);
      if (winReturn > 0) g.text("Return: " + winReturn + " CR", 12, y + 18, Theme.GREEN, 0.62F);
   }

   private void drawDealButton(G g, String label, Runnable action) {
      this.button(g, label + " · " + wager + " CR", 12, 316, G.W - 24, 30, Theme.GREEN, -1, action);
   }

   private void selectGame(Game choice) {
      if (round == Round.PLAYING) return;
      game = choice;
      round = Round.READY;
      result = "";
      winReturn = 0;
      player.clear();
      dealer.clear();
      for (int i = 0; i < held.length; i++) held[i] = false;
   }

   private void adjustWager(int amount) {
      wager = Math.clamp(wager + amount, 10, (int)Math.min(Integer.MAX_VALUE, Math.max(10, EmeraldWallet.credits())));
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
      int number = ThreadLocalRandom.current().nextInt(37);
      String color = rouletteColor(number);
      settle(rouletteWins(number, rouletteSide) ? (long)wager * 2 : 0,
         number + " " + color + (rouletteWins(number, rouletteSide) ? " — you win" : " — bet lost"));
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
