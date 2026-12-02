import java.util.Random;

public class BotTest {
    static void check(String label, boolean pass) { TestSupport.check(label, pass); }

    static long key(String... names) {
        int[] c = TestSupport.cards(names);
        return HandEvaluator.evaluate(c, c.length);
    }

    public static void main(String[] args) {
        evaluatorTests();
        equityTests();
        rangeAndBluffTests();
        opponentModelTests();
        decisionTests();
        System.exit(TestSupport.finish("BOT") == 0 ? 0 : 1);
    }

    static void evaluatorTests() {
        long highCard = key("AS", "9D", "7C", "5H", "3D");
        long pair = key("2S", "2D", "7C", "5H", "3D");
        long twoPair = key("2S", "2D", "7C", "7H", "3D");
        long trips = key("2S", "2D", "2C", "7H", "3D");
        long wheel = key("AS", "2D", "3C", "4H", "5D");
        long broadway = key("AS", "KD", "QC", "JH", "10D");
        long flush = key("2S", "9S", "7S", "5S", "3S");
        long fullHouse = key("2S", "2D", "2C", "7H", "7D");
        long quads = key("2S", "2D", "2C", "2H", "7D");
        long straightFlush = key("5S", "6S", "7S", "8S", "9S");
        long[] ladder = {highCard, pair, twoPair, trips, wheel, flush, fullHouse, quads, straightFlush};
        boolean ascending = true;
        for (int i = 1; i < ladder.length; i++) ascending &= ladder[i] > ladder[i - 1];
        check("hand categories rank in the correct order", ascending);
        check("broadway beats the wheel", broadway > wheel);
        check("wheel is a straight", HandEvaluator.category(wheel) == HandEvaluator.STRAIGHT);
        check("higher kicker wins between equal pairs",
            key("2S", "2D", "AC", "5H", "3D") > key("2C", "2H", "KC", "5D", "3S"));
        check("seven cards: best five are used (quads over full house)",
            HandEvaluator.category(key("2S", "2D", "2C", "2H", "7D", "7C", "7H")) == HandEvaluator.QUADS);
        check("seven cards: two trips make a full house",
            HandEvaluator.category(key("2S", "2D", "2C", "9H", "9D", "9C", "KH")) == HandEvaluator.FULL_HOUSE);
        check("seven cards: three pairs use the highest two with best kicker",
            key("AS", "AD", "KC", "KH", "QD", "QC", "2H") > key("AS", "AD", "KC", "KH", "JD", "3C", "2H"));
        check("seven cards: straight flush beats a higher flush",
            HandEvaluator.category(key("5S", "6S", "7S", "8S", "9S", "AS", "KS")) == HandEvaluator.STRAIGHT_FLUSH);
        check("identical hands tie exactly", key("AS", "KD", "QC", "JH", "9D") == key("AC", "KH", "QD", "JS", "9C"));
    }

    static void equityTests() {
        Random rng = TestSupport.seeded(7);
        ComboTable aa = EquityEngine.analyze(TestSupport.cards("AC", "AD"), new int[0], rng);
        double aaEq = TestSupport.averageEquity(aa);
        System.out.printf("AA vs random: %.1f (reference 85.2)%n", aaEq * 100);
        check("AA equity within 2 points of 85.2", Math.abs(aaEq * 100 - 85.2) < 2);
        double trash = TestSupport.averageEquity(EquityEngine.analyze(TestSupport.cards("7C", "2D"), new int[0], rng));
        System.out.printf("72o vs random: %.1f (reference 34.6)%n", trash * 100);
        check("72o equity within 2 points of 34.6", Math.abs(trash * 100 - 34.6) < 2);
        check("combo table has 1225 opponent hands preflop", aa.size == 1225);

        ComboTable river = EquityEngine.analyze(TestSupport.cards("KC", "4C"),
            TestSupport.cards("2C", "5C", "9C", "JD", "3H"), rng);
        check("river table has 990 combos", river.size == 990);
        check("made flush on the river has over 90% equity", TestSupport.averageEquity(river) > 0.90);

        ComboTable riverAgain = EquityEngine.analyze(TestSupport.cards("KC", "4C"),
            TestSupport.cards("2C", "5C", "9C", "JD", "3H"), TestSupport.seeded(99));
        check("river equity is exact and independent of the random seed",
            TestSupport.averageEquity(river) == TestSupport.averageEquity(riverAgain));

        ComboTable turn = EquityEngine.analyze(TestSupport.cards("9H", "8H"),
            TestSupport.cards("7H", "6C", "2H", "KD"), rng);
        ComboTable turnDry = EquityEngine.analyze(TestSupport.cards("9H", "8D"),
            TestSupport.cards("2S", "6C", "JH", "KD"), rng);
        check("open-ended straight + flush draw has far more equity than a dry nothing hand",
            TestSupport.averageEquity(turn) > TestSupport.averageEquity(turnDry) + 0.15);

        boolean percentilesInRange = true;
        for (int j = 0; j < river.size; j++) {
            percentilesInRange &= river.percentile[j] >= 0 && river.percentile[j] <= 1;
        }
        check("percentiles are within [0, 1]", percentilesInRange);
    }

    static void rangeAndBluffTests() {
        OpponentModel model = new OpponentModel();
        String[] board = {"KC", "7D", "2S"};
        Observation smallBet = TestSupport.observation(new String[]{"AH", "QD"}, board, 130, 1900, 1900, 0, 30, true);
        Observation overBet = TestSupport.observation(new String[]{"AH", "QD"}, board, 400, 1900, 1900, 0, 300, true);
        Observation noBet = TestSupport.observation(new String[]{"AH", "QD"}, board, 100, 1900, 1900, 0, 0, false);

        BluffDetector.Assessment smallRead = BluffDetector.assess(smallBet,
            model, EquityEngine.analyze(smallBet.hole, smallBet.board, TestSupport.seeded(1)));
        BluffDetector.Assessment overRead = BluffDetector.assess(overBet,
            model, EquityEngine.analyze(overBet.hole, overBet.board, TestSupport.seeded(1)));
        check("overbet is flagged", overRead.overbet && !smallRead.overbet);
        check("overbet on a dry board looks more bluffy than a small bet",
            overRead.bluffProbability > smallRead.bluffProbability);

        Observation wetBet = TestSupport.observation(new String[]{"AH", "QD"},
            new String[]{"9C", "10C", "JC"}, 400, 1900, 1900, 0, 300, true);
        BluffDetector.Assessment wetRead = BluffDetector.assess(wetBet,
            model, EquityEngine.analyze(wetBet.hole, wetBet.board, TestSupport.seeded(1)));
        check("same overbet on a wet board is less likely a bluff than on a dry board",
            wetRead.bluffProbability < overRead.bluffProbability);

        ComboTable t = EquityEngine.analyze(noBet.hole, noBet.board, TestSupport.seeded(1));
        BluffDetector.assess(noBet, model, t);
        boolean uniform = true;
        for (int j = 0; j < t.size; j++) uniform &= t.weight[j] == 1.0;
        check("no betting information leaves the range unweighted", uniform);

        OpponentModel liar = new OpponentModel();
        for (int i = 0; i < 10; i++) {
            liar.recordShowdown(true, 1.5, HandEvaluator.HIGH_CARD);
        }
        check("observed showdown bluffs raise the modeled bluff rate", liar.bluffRate() > model.bluffRate() + 0.2);
    }

    static void opponentModelTests() {
        OpponentModel m = new OpponentModel();
        check("new opponent is not an all-in bot", !m.isShoverBot());
        m.recordAggressive(5, true);
        m.recordAggressive(5, true);
        check("two shoves are not enough evidence", !m.isShoverBot());
        m.recordAggressive(5, true);
        check("three straight all-ins flag an all-in bot", m.isShoverBot());
        for (int i = 0; i < 4; i++) m.recordPassive();
        check("flag clears once the opponent stops shoving", !m.isShoverBot());

        OpponentModel folder = new OpponentModel();
        for (int i = 0; i < 12; i++) folder.recordFacingBet(true);
        check("fold-to-bet rate rises with observed folds", folder.foldRate() > 0.7);
    }

    static void decisionTests() {
        OpponentModel model = new OpponentModel();
        Random rng = TestSupport.seeded(3);

        BotDecision aa = PokerBot.decide(TestSupport.observation(new String[]{"AC", "AD"}, new String[0],
            30, 1990, 1980, 10, 20, false), model, rng);
        check("AA preflop raises", aa.kind == BotDecision.Kind.RAISE);
        check("AA preflop does not shove 100 big blinds", !aa.allIn);

        BotDecision trash = PokerBot.decide(TestSupport.observation(new String[]{"7C", "2D"}, new String[0],
            140, 1940, 1900, 20, 120, true), model, rng);
        check("72o facing a pot-sized preflop raise folds", trash.kind == BotDecision.Kind.FOLD);

        BotDecision air = PokerBot.decide(TestSupport.observation(new String[]{"2D", "4H"},
            new String[]{"9C", "10C", "JC"}, 120, 1900, 1800, 0, 100, true), model, rng);
        check("air on a wet flop facing a big bet folds", air.kind == BotDecision.Kind.FOLD);

        Observation nuts = TestSupport.observation(new String[]{"KC", "4C"},
            new String[]{"2C", "5C", "9C", "JD", "3H"}, 200, 1800, 1800, 0, 0, false);
        BotDecision nutBet = PokerBot.decide(nuts, model, rng);
        check("made flush bets for value", nutBet.kind == BotDecision.Kind.RAISE);
        check("value bet is at least a third of the pot", nutBet.raiseTo >= 66);

        Observation river = TestSupport.observation(new String[]{"KD", "9H"},
            new String[]{"2C", "7D", "KC", "4S", "JH"}, 100, 1900, 1800, 0, 0, false);
        BotDecision weakRaise = PokerBot.decide(river, model, rng);
        check("top pair does not shove 19 pots on the river", !weakRaise.allIn);

        Observation shove = TestSupport.observation(new String[]{"KD", "9H"}, new String[0],
            2020, 0, 0, 20, 20, false);
        shove.ownChips = 1980;
        shove.oppChips = 0;
        shove.ownContrib = 20;
        shove.oppContrib = 2000;
        shove.pot = 2020;
        shove.opponentAggressive = true;
        BotDecision normalRead = PokerBot.decide(shove, new OpponentModel(), rng);
        OpponentModel shoverModel = new OpponentModel();
        for (int i = 0; i < 4; i++) shoverModel.recordAggressive(30, true);
        BotDecision shoverRead = PokerBot.decide(shove, shoverModel, rng);
        System.out.println("K9o facing a shove, normal read: " + normalRead.kind + "; vs known all-in bot: " + shoverRead.kind);
        check("K9o folds to a shove from a normal opponent", normalRead.kind == BotDecision.Kind.FOLD);
        check("K9o calls a shove from a known all-in bot", shoverRead.kind == BotDecision.Kind.CHECK_CALL);

        int shoves = 0;
        int illegalShoves = 0;
        String[] ranks = {"A", "K", "Q", "9", "5", "3"};
        String[] suits = {"C", "D", "H", "S"};
        Random pick = TestSupport.seeded(11);
        for (int trial = 0; trial < 60; trial++) {
            java.util.List<String> deck = new java.util.ArrayList<>();
            for (String r : ranks) for (String s : suits) deck.add(r + s);
            java.util.Collections.shuffle(deck, pick);
            int boardSize = new int[]{0, 3, 4, 5}[pick.nextInt(4)];
            String[] hole = {deck.get(0), deck.get(1)};
            String[] board = deck.subList(2, 2 + boardSize).toArray(new String[0]);
            boolean facing = pick.nextBoolean();
            int pot = 60 + pick.nextInt(300);
            Observation o = TestSupport.observation(hole, board, pot + (facing ? 80 : 0), 1800, 1800,
                0, facing ? 80 : 0, facing);
            BotDecision d = PokerBot.decide(o, new OpponentModel(), pick);
            if (d.allIn) {
                shoves++;
                if (!(d.valueShove || d.obviousBluff)) illegalShoves++;
            }
        }
        System.out.println("Random spots: " + shoves + " shoves, " + illegalShoves + " not justified");
        check("every all-in is a value shove or an obvious bluff", illegalShoves == 0);
    }
}
