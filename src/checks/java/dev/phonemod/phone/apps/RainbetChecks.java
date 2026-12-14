package dev.phonemod.phone.apps;

import java.util.List;

public final class RainbetChecks {
   private static RainbetApp.Card card(int rank, int suit) {
      return new RainbetApp.Card(rank, suit);
   }

   public static void run() {
      RainbetApp app = new RainbetApp();
      app.selectGame(RainbetApp.Game.ROULETTE);
      assert app.game == RainbetApp.Game.ROULETTE;
      app.round = RainbetApp.Round.PLAYING;
      app.selectGame(RainbetApp.Game.POKER);
      assert app.game == RainbetApp.Game.POKER && app.round == RainbetApp.Round.READY;
      assert app.result.equals("Previous hand forfeited · wager lost");

      assert RainbetApp.blackjackScore(List.of(card(14, 0), card(7, 1))) == 18;
      assert RainbetApp.blackjackScore(List.of(card(14, 0), card(14, 1), card(9, 2))) == 21;
      assert RainbetApp.blackjackScore(List.of(card(10, 0), card(8, 1), card(7, 2))) == 25;

      assert RainbetApp.rouletteColor(0).equals("GREEN");
      assert RainbetApp.rouletteColor(1).equals("RED");
      assert RainbetApp.rouletteColor(2).equals("BLACK");
      assert RainbetApp.rouletteWins(3, "RED");
      assert !RainbetApp.rouletteWins(0, "GREEN");

      assert RainbetApp.pokerHand(List.of(card(11, 0), card(11, 1), card(2, 0), card(5, 1), card(8, 2)))
         == RainbetApp.PokerHand.PAIR;
      assert RainbetApp.pokerHand(List.of(card(2, 0), card(3, 1), card(4, 2), card(5, 3), card(14, 0)))
         == RainbetApp.PokerHand.STRAIGHT;
      assert RainbetApp.pokerHand(List.of(card(2, 0), card(3, 1), card(3, 2), card(5, 3), card(6, 0)))
         == RainbetApp.PokerHand.NOTHING;
      assert RainbetApp.pokerHand(List.of(card(10, 0), card(11, 0), card(12, 0), card(13, 0), card(14, 0)))
         == RainbetApp.PokerHand.ROYAL_FLUSH;
      assert RainbetApp.pokerHand(List.of(card(8, 0), card(8, 1), card(8, 2), card(3, 0), card(3, 1)))
         == RainbetApp.PokerHand.FULL_HOUSE;
      System.out.println("PASS Rainbet blackjack scoring, roulette colors and poker hands");
   }
}
