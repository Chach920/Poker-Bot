import java.util.Random;

public class EngineTest {
    static void check(String label, boolean pass) { TestSupport.check(label, pass); }

    public static void main(String[] args) {
        randomPlayThroughTest(120);
        shortStackCallRefundTest();
        shortStackBotCallsHumanShoveTest();
        humanShortAllInTest();
        blindAllInTest();
        minRaiseEnforcementTest();
        raiseIntoAllInRejectedTest();
        checkVsCallLabelingTest();
        blindAlternationTest();
        hiddenCardsTest();
        System.exit(TestSupport.finish("ENGINE") == 0 ? 0 : 1);
    }

    static int total(GameEngine g) {
        return g.humanChips + g.botChips + g.pot;
    }

    static void randomPlayThroughTest(int hands) {
        GameEngine g = new GameEngine();
        g.rng = new Random(5);
        g.newGame();
        g.maybeRunBotTurns();
        Random rng = new Random(42);
        int handsPlayed = 1;
        int guard = 0;
        boolean conserved = true;
        boolean sane = true;

        while (handsPlayed < hands && guard++ < hands * 60) {
            conserved &= total(g) == GameEngine.STARTING_CHIPS * 2;
            sane &= g.humanChips >= 0 && g.botChips >= 0 && g.pot >= 0;
            if (!g.handInProgress) {
                if (!g.canStartHand()) {
                    g.newGame();
                    g.maybeRunBotTurns();
                    handsPlayed++;
                    continue;
                }
                g.startHand();
                g.maybeRunBotTurns();
                handsPlayed++;
                continue;
            }
            if (g.toAct != GameEngine.Seat.HUMAN) {
                check("it is always the human's turn when control returns", false);
                break;
            }
            int r = rng.nextInt(10);
            GameEngine.ActionResult result;
            if (r < 4) {
                result = g.applyAction(GameEngine.Seat.HUMAN, "check", null);
            } else if (r < 7 && g.humanCanRaise()) {
                int target = g.currentBet + Math.max(g.lastRaiseSize, GameEngine.MIN_BET) + 10 * rng.nextInt(30);
                target = Math.min(target, g.humanContrib + g.humanChips);
                result = g.applyAction(GameEngine.Seat.HUMAN, "raise", target);
            } else if (r < 8 && g.humanCanRaise()) {
                result = g.applyAction(GameEngine.Seat.HUMAN, "raise", g.humanContrib + g.humanChips);
            } else {
                result = g.applyAction(GameEngine.Seat.HUMAN, "fold", null);
            }
            if (!result.legal) {
                check("random action was legal: " + result.error, false);
                result = g.applyAction(GameEngine.Seat.HUMAN, "check", null);
            }
            g.maybeRunBotTurns();
        }
        check("chip conservation held after every action across " + handsPlayed + " hands", conserved);
        check("chip counts and pot never negative", sane);
        check("no stuck hands: loop finished within its guard", guard < hands * 60);
    }

    static GameEngine fresh(int humanChips, int botChips, boolean humanButton) {
        GameEngine g = new GameEngine();
        g.rng = new Random(17);
        g.humanChips = humanChips;
        g.botChips = botChips;
        g.buttonIsHuman = humanButton;
        g.startHand();
        return g;
    }

    static void shortStackCallRefundTest() {
        GameEngine g = fresh(300, 2000, true);
        GameEngine.ActionResult r = g.applyAction(GameEngine.Seat.HUMAN, "raise", 300);
        check("human can shove a short stack", r.legal && g.humanChips == 0);
        g.applyAction(GameEngine.Seat.BOT, "check", null);
        check("hand ends once the short shove is called", !g.handInProgress);
        check("chips conserved after short shove", total(g) == 2300);
        check("bot never loses more than the 300 the human could cover", g.botChips >= 1700);
    }

    static void shortStackBotCallsHumanShoveTest() {
        GameEngine g = fresh(2000, 300, true);
        GameEngine.ActionResult r = g.applyAction(GameEngine.Seat.HUMAN, "raise", 2000);
        check("human can shove over a short bot stack", r.legal);
        g.applyAction(GameEngine.Seat.BOT, "check", null);
        check("hand resolves after the short call", !g.handInProgress && g.street == GameEngine.Street.HAND_OVER);
        check("uncalled chips are returned (human keeps at least 1700)", g.humanChips >= 1700);
        check("chips conserved after short call", total(g) == 2300);
        check("pot is empty after the hand", g.pot == 0);
    }

    static void humanShortAllInTest() {
        GameEngine g = fresh(500, 2000, false);
        g.maybeRunBotTurns();
        int guard = 0;
        while (g.handInProgress && guard++ < 10) {
            if (g.toAct == GameEngine.Seat.HUMAN) {
                g.applyAction(GameEngine.Seat.HUMAN, g.humanCanRaise() ? "raise" : "check", g.humanContrib + g.humanChips);
            }
            g.maybeRunBotTurns();
        }
        check("hand with a short stack terminates", !g.handInProgress);
        check("chips conserved with a short stack", total(g) == 2500);
    }

    static void blindAllInTest() {
        GameEngine g = fresh(5, 2000, true);
        check("hand with a blind that covers a tiny stack resolves without hanging", !g.handInProgress || g.toAct != null);
        check("chips conserved when the blind is all-in", total(g) == 2005);
        GameEngine h = fresh(2000, 15, true);
        h.applyAction(GameEngine.Seat.HUMAN, "check", null);
        check("chips conserved when the big blind is short", total(h) == 2015);
    }

    static void minRaiseEnforcementTest() {
        GameEngine g = fresh(2000, 2000, true);
        GameEngine.ActionResult r = g.applyAction(g.toAct, "raise", g.currentBet + 1);
        check("raise below minimum legal size is rejected", !r.legal);
        check("minimum bet is the big blind", GameEngine.MIN_BET == GameEngine.BIG_BLIND);
    }

    static void raiseIntoAllInRejectedTest() {
        GameEngine g = fresh(2000, 2000, true);
        g.applyAction(GameEngine.Seat.HUMAN, "raise", 2000);
        GameEngine.ActionResult r = g.applyAction(GameEngine.Seat.BOT, "raise", 2000);
        check("raising over an opponent's all-in is rejected", !r.legal);
        check("the bot can still call the all-in", g.applyAction(GameEngine.Seat.BOT, "check", null).legal);
    }

    static void checkVsCallLabelingTest() {
        GameEngine g = fresh(2000, 2000, true);
        int callAmountBefore = g.currentBet - g.contribOf(g.toAct);
        check("preflop first actor faces a call (blinds unequal)", callAmountBefore > 0);
        GameEngine.ActionResult r = g.applyAction(g.toAct, "check", null);
        check("'check' action auto-calls when a bet is outstanding", r.legal);
    }

    static void blindAlternationTest() {
        GameEngine g = new GameEngine();
        g.rng = new Random(23);
        g.newGame();
        g.maybeRunBotTurns();
        boolean firstButton = g.buttonIsHuman;
        int guard = 0;
        while (g.handInProgress && guard++ < 50) {
            if (g.toAct == GameEngine.Seat.HUMAN) g.applyAction(GameEngine.Seat.HUMAN, "check", null);
            g.maybeRunBotTurns();
        }
        if (g.canStartHand()) {
            g.startHand();
            check("button alternates between hands", g.buttonIsHuman != firstButton);
        }
    }

    static void hiddenCardsTest() {
        GameEngine g = fresh(2000, 2000, true);
        check("bot hole cards are hidden while a hand is live", !JsonUtil.stateToJson(g).contains("\"botHole\":[\""));
        g.applyAction(GameEngine.Seat.HUMAN, "fold", null);
        check("bot hole cards stay hidden when the human folds", JsonUtil.stateToJson(g).contains("\"botHole\":[]"));
    }
}
