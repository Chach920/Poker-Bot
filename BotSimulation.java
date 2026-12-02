import java.util.Random;

public class BotSimulation {
    interface Strategy {
        void act(GameEngine g, Random rng);
    }

    public static void main(String[] args) {
        int matches = args.length > 0 ? Integer.parseInt(args[0]) : 8;
        int maxHands = args.length > 1 ? Integer.parseInt(args[1]) : 60;
        System.out.printf("Bot vs scripted opponents: %d matches each, up to %d hands, start %d chips%n",
            matches, maxHands, GameEngine.STARTING_CHIPS);
        run("always all-in", matches, maxHands, (g, r) -> shove(g));
        run("calling station (never raises or folds)", matches, maxHands, (g, r) -> g.applyAction(GameEngine.Seat.HUMAN, "check", null));
        run("random actions", matches, maxHands, BotSimulation::randomAction);
        run("pot-size overbettor (bluffs 50%)", matches, maxHands, BotSimulation::overbettor);
    }

    static void shove(GameEngine g) {
        if (g.humanCanRaise()) g.applyAction(GameEngine.Seat.HUMAN, "raise", g.humanContrib + g.humanChips);
        else g.applyAction(GameEngine.Seat.HUMAN, "check", null);
    }

    static void randomAction(GameEngine g, Random rng) {
        int r = rng.nextInt(10);
        if (r < 5) g.applyAction(GameEngine.Seat.HUMAN, "check", null);
        else if (r < 8 && g.humanCanRaise()) {
            int target = Math.min(g.humanContrib + g.humanChips,
                g.currentBet + Math.max(g.lastRaiseSize, GameEngine.MIN_BET) + 10 * rng.nextInt(20));
            g.applyAction(GameEngine.Seat.HUMAN, "raise", target);
        } else g.applyAction(GameEngine.Seat.HUMAN, "fold", null);
    }

    static void overbettor(GameEngine g, Random rng) {
        boolean facing = g.currentBet > g.humanContrib;
        if (g.humanCanRaise() && rng.nextInt(2) == 0) {
            int size = (int) (Math.max(g.pot, 40) * 1.5 / 10) * 10;
            int target = Math.min(g.humanContrib + g.humanChips, Math.max(g.currentBet + size, g.currentBet + 2 * GameEngine.MIN_BET));
            g.applyAction(GameEngine.Seat.HUMAN, "raise", target);
        } else if (facing && rng.nextInt(3) == 0) {
            g.applyAction(GameEngine.Seat.HUMAN, "fold", null);
        } else {
            g.applyAction(GameEngine.Seat.HUMAN, "check", null);
        }
    }

    static void run(String name, int matches, int maxHands, Strategy strategy) {
        long net = 0;
        int wins = 0;
        int handsTotal = 0;
        for (int m = 0; m < matches; m++) {
            GameEngine g = new GameEngine();
            g.rng = new Random(1000 + m);
            Random rng = new Random(2000 + m);
            g.newGame();
            g.maybeRunBotTurns();
            int hands = 1;
            int guard = 0;
            while (hands <= maxHands && guard++ < maxHands * 40) {
                if (!g.handInProgress) {
                    if (!g.canStartHand() || hands == maxHands) break;
                    g.startHand();
                    g.maybeRunBotTurns();
                    hands++;
                    continue;
                }
                strategy.act(g, rng);
                g.maybeRunBotTurns();
            }
            handsTotal += hands;
            int result = g.botChips + (g.handInProgress ? g.pot / 2 : 0) - GameEngine.STARTING_CHIPS;
            net += result;
            if (result > 0) wins++;
        }
        System.out.printf("%-42s bot net %+6d chips/match, won %d of %d matches, %d hands%n",
            name, net / matches, wins, matches, handsTotal);
    }
}
