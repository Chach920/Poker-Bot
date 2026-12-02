import java.util.ArrayList;
import java.util.List;
import java.util.Random;

class GameEngine {
    static final int STARTING_CHIPS = 2000;
    static final int SMALL_BLIND = 10;
    static final int BIG_BLIND = 20;
    static final int MIN_BET = BIG_BLIND;

    enum Street { PREFLOP, FLOP, TURN, RIVER, SHOWDOWN, HAND_OVER }
    enum Seat { HUMAN, BOT }

    int humanChips = STARTING_CHIPS;
    int botChips = STARTING_CHIPS;
    int pot = 0;
    boolean buttonIsHuman = true;

    List<Card> deck = new ArrayList<>();
    List<Card> humanHole = new ArrayList<>();
    List<Card> botHole = new ArrayList<>();
    List<Card> board = new ArrayList<>();

    Street street = Street.PREFLOP;
    int humanContrib = 0;
    int botContrib = 0;
    int currentBet = 0;
    int lastRaiseSize = BIG_BLIND;
    boolean humanActed = false;
    boolean botActed = false;
    Seat toAct = Seat.HUMAN;
    boolean handInProgress = false;
    boolean humanFolded = false;
    boolean botFolded = false;
    boolean humanAllIn = false;
    boolean botAllIn = false;
    boolean showdown = false;
    String winner = null;
    String winningHandDescription = null;
    List<String> log = new ArrayList<>();
    List<String> botNotes = new ArrayList<>();
    Random rng = new Random();
    OpponentModel humanModel = new OpponentModel();

    private boolean botRaisedThisStreet = false;
    private boolean humanRaisedThisStreet = false;
    private boolean humanCheckedThisStreet = false;
    private boolean humanAggressiveThisHand = false;
    private double humanLargestBetFraction = 0;

    void newGame() {
        humanChips = STARTING_CHIPS;
        botChips = STARTING_CHIPS;
        buttonIsHuman = true;
        humanModel = new OpponentModel();
        log.clear();
        log.add("New game. Both players start with " + STARTING_CHIPS + " chips.");
        startHand();
    }

    boolean canStartHand() {
        return humanChips > 0 && botChips > 0;
    }

    void startHand() {
        if (!canStartHand()) {
            handInProgress = false;
            street = Street.HAND_OVER;
            winner = humanChips > 0 ? "human" : (botChips > 0 ? "bot" : "draw");
            log.add("Game over - a player is out of chips.");
            return;
        }

        deck = Deck.shuffled(rng);
        humanHole = new ArrayList<>();
        botHole = new ArrayList<>();
        board = new ArrayList<>();
        humanHole.add(deck.remove(0));
        botHole.add(deck.remove(0));
        humanHole.add(deck.remove(0));
        botHole.add(deck.remove(0));

        street = Street.PREFLOP;
        humanContrib = 0;
        botContrib = 0;
        currentBet = 0;
        lastRaiseSize = BIG_BLIND;
        humanActed = false;
        botActed = false;
        humanFolded = false;
        botFolded = false;
        humanAllIn = false;
        botAllIn = false;
        showdown = false;
        pot = 0;
        winner = null;
        winningHandDescription = null;
        handInProgress = true;
        botRaisedThisStreet = false;
        humanRaisedThisStreet = false;
        humanCheckedThisStreet = false;
        humanAggressiveThisHand = false;
        humanLargestBetFraction = 0;
        botNotes.clear();
        humanModel.recordHandStart();

        int sbAmount = Math.min(SMALL_BLIND, buttonIsHuman ? humanChips : botChips);
        int bbAmount = Math.min(BIG_BLIND, buttonIsHuman ? botChips : humanChips);
        if (buttonIsHuman) {
            postBlind(Seat.HUMAN, sbAmount);
            postBlind(Seat.BOT, bbAmount);
        } else {
            postBlind(Seat.BOT, sbAmount);
            postBlind(Seat.HUMAN, bbAmount);
        }
        currentBet = Math.max(humanContrib, botContrib);

        toAct = buttonIsHuman ? Seat.HUMAN : Seat.BOT;
        log.add((buttonIsHuman ? "Human" : "Bot") + " is on the button.");
        log.add("New hand dealt. Blinds posted (" + SMALL_BLIND + "/" + BIG_BLIND + ").");
        settleAllIn();
    }

    private void postBlind(Seat seat, int amount) {
        applyChips(seat, amount);
        if (chipsOf(seat) == 0) setAllIn(seat, true);
    }

    int chipsOf(Seat seat) { return seat == Seat.HUMAN ? humanChips : botChips; }
    int contribOf(Seat seat) { return seat == Seat.HUMAN ? humanContrib : botContrib; }
    boolean foldedOf(Seat seat) { return seat == Seat.HUMAN ? humanFolded : botFolded; }
    boolean allInOf(Seat seat) { return seat == Seat.HUMAN ? humanAllIn : botAllIn; }
    Seat other(Seat seat) { return seat == Seat.HUMAN ? Seat.BOT : Seat.HUMAN; }

    boolean humanCanRaise() {
        return handInProgress && toAct == Seat.HUMAN && !botAllIn
            && humanContrib + humanChips > currentBet;
    }

    static class ActionResult {
        boolean legal;
        String error;
        ActionResult(boolean legal, String error) { this.legal = legal; this.error = error; }
        static ActionResult ok() { return new ActionResult(true, null); }
        static ActionResult bad(String msg) { return new ActionResult(false, msg); }
    }

    ActionResult applyAction(Seat seat, String action, Integer raiseTo) {
        if (!handInProgress) return ActionResult.bad("No hand in progress.");
        if (toAct != seat) return ActionResult.bad("It is not your turn.");
        if (foldedOf(seat)) return ActionResult.bad("You already folded.");

        int callAmount = currentBet - contribOf(seat);

        switch (action) {
            case "fold": {
                if (callAmount <= 0) {
                    doCheckOrCall(seat);
                    if (seat == Seat.HUMAN) {
                        humanModel.recordPassive();
                        humanCheckedThisStreet = true;
                    }
                    log.add(displayName(seat) + " checked (nothing to fold to).");
                    break;
                }
                if (seat == Seat.HUMAN) {
                    humanModel.recordFold();
                    if (botRaisedThisStreet) humanModel.recordFacingBet(true);
                }
                setFolded(seat, true);
                log.add(displayName(seat) + " folded.");
                endHandByFold(other(seat));
                return ActionResult.ok();
            }
            case "check": {
                if (callAmount < 0) return ActionResult.bad("Invalid state.");
                doCheckOrCall(seat);
                if (seat == Seat.HUMAN) {
                    humanModel.recordPassive();
                    if (callAmount == 0) humanCheckedThisStreet = true;
                    if (callAmount > 0 && botRaisedThisStreet) humanModel.recordFacingBet(false);
                }
                if (callAmount == 0) {
                    log.add(displayName(seat) + " checked.");
                } else {
                    log.add(displayName(seat) + " called " + Math.min(callAmount, contribOf(seat)) + ".");
                }
                break;
            }
            case "raise": {
                if (raiseTo == null) return ActionResult.bad("Raise requires an amount.");
                if (allInOf(other(seat))) return ActionResult.bad("Opponent is all-in; you can only call or fold.");
                int stack = chipsOf(seat);
                int maxPossibleTotal = contribOf(seat) + stack;
                if (maxPossibleTotal <= currentBet) return ActionResult.bad("You cannot raise; call instead.");
                int minLegalTotal = currentBet + Math.max(lastRaiseSize, MIN_BET);
                if (currentBet == 0 && raiseTo < MIN_BET && raiseTo < maxPossibleTotal) {
                    return ActionResult.bad("Minimum bet is " + MIN_BET + ".");
                }
                if (currentBet > 0 && raiseTo < Math.min(minLegalTotal, maxPossibleTotal)) {
                    return ActionResult.bad("Minimum raise is to " + minLegalTotal + ".");
                }
                if (raiseTo <= currentBet) return ActionResult.bad("Raise must exceed the current bet of " + currentBet + ".");
                if (raiseTo > maxPossibleTotal) raiseTo = maxPossibleTotal;

                int betBefore = currentBet;
                int potBefore = pot;
                int added = raiseTo - contribOf(seat);
                applyChips(seat, added);
                int raiseSize = raiseTo - betBefore;
                currentBet = raiseTo;
                lastRaiseSize = Math.max(raiseSize, MIN_BET);
                setActed(seat, true);
                setActed(other(seat), false);
                if (chipsOf(seat) == 0) setAllIn(seat, true);

                if (seat == Seat.BOT) botRaisedThisStreet = true;
                if (seat == Seat.HUMAN) {
                    if (callAmount > 0 && botRaisedThisStreet) humanModel.recordFacingBet(false);
                    double fraction = raiseSize / (double) Math.max(1, potBefore + Math.max(0, callAmount));
                    humanModel.recordAggressive(fraction, humanAllIn);
                    humanRaisedThisStreet = true;
                    humanAggressiveThisHand = true;
                    humanLargestBetFraction = Math.max(humanLargestBetFraction, fraction);
                }
                log.add(displayName(seat) + (betBefore == 0 ? " bet " : " raised to ") + currentBet
                    + (chipsOf(seat) == 0 ? " (all-in)." : "."));
                break;
            }
            default:
                return ActionResult.bad("Unknown action: " + action);
        }

        advanceAfterAction(seat);
        return ActionResult.ok();
    }

    private void doCheckOrCall(Seat seat) {
        int callAmount = currentBet - contribOf(seat);
        if (callAmount > 0) {
            int actual = Math.min(callAmount, chipsOf(seat));
            applyChips(seat, actual);
            if (chipsOf(seat) == 0) setAllIn(seat, true);
        }
        setActed(seat, true);
    }

    private void applyChips(Seat seat, int amount) {
        if (seat == Seat.HUMAN) {
            humanChips -= amount;
            humanContrib += amount;
        } else {
            botChips -= amount;
            botContrib += amount;
        }
        pot += amount;
    }

    private void refund(Seat seat, int amount) {
        if (amount <= 0) return;
        if (seat == Seat.HUMAN) {
            humanChips += amount;
            humanContrib -= amount;
        } else {
            botChips += amount;
            botContrib -= amount;
        }
        pot -= amount;
        log.add(displayName(seat) + " gets " + amount + " uncalled chips back.");
    }

    private void setActed(Seat seat, boolean val) {
        if (seat == Seat.HUMAN) humanActed = val; else botActed = val;
    }

    private void setFolded(Seat seat, boolean val) {
        if (seat == Seat.HUMAN) humanFolded = val; else botFolded = val;
    }

    private void setAllIn(Seat seat, boolean val) {
        if (seat == Seat.HUMAN) humanAllIn = val; else botAllIn = val;
    }

    private String displayName(Seat seat) { return seat == Seat.HUMAN ? "Human" : "Bot"; }

    private boolean settleAllIn() {
        if (!handInProgress || (!humanAllIn && !botAllIn)) return false;
        if (humanContrib == botContrib) {
            runOutRemainingStreets();
            return true;
        }
        Seat greater = humanContrib > botContrib ? Seat.HUMAN : Seat.BOT;
        Seat lesser = other(greater);
        if (allInOf(lesser)) {
            refund(greater, contribOf(greater) - contribOf(lesser));
            runOutRemainingStreets();
            return true;
        }
        return false;
    }

    private void advanceAfterAction(Seat seat) {
        if (!handInProgress) return;
        if (settleAllIn()) return;
        if (humanContrib == botContrib && humanActed && botActed) {
            advanceStreet();
            return;
        }
        toAct = other(seat);
    }

    private void runOutRemainingStreets() {
        while (street == Street.PREFLOP || street == Street.FLOP || street == Street.TURN) {
            dealNextStreetCards();
        }
        resolveShowdown();
    }

    private void advanceStreet() {
        if (street == Street.RIVER) {
            resolveShowdown();
            return;
        }
        dealNextStreetCards();
        humanContrib = 0;
        botContrib = 0;
        currentBet = 0;
        lastRaiseSize = BIG_BLIND;
        humanActed = false;
        botActed = false;
        botRaisedThisStreet = false;
        humanRaisedThisStreet = false;
        humanCheckedThisStreet = false;
        toAct = buttonIsHuman ? Seat.BOT : Seat.HUMAN;
    }

    private void dealNextStreetCards() {
        switch (street) {
            case PREFLOP:
                board.add(deck.remove(0));
                board.add(deck.remove(0));
                board.add(deck.remove(0));
                street = Street.FLOP;
                log.add("Flop: " + cardListToString(board));
                break;
            case FLOP:
                board.add(deck.remove(0));
                street = Street.TURN;
                log.add("Turn: " + cardListToString(board));
                break;
            case TURN:
                board.add(deck.remove(0));
                street = Street.RIVER;
                log.add("River: " + cardListToString(board));
                break;
            default:
                break;
        }
    }

    private String cardListToString(List<Card> cards) {
        StringBuilder sb = new StringBuilder();
        for (Card c : cards) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(c.toString());
        }
        return sb.toString();
    }

    private void endHandByFold(Seat winnerSeat) {
        handInProgress = false;
        street = Street.HAND_OVER;
        if (winnerSeat == Seat.HUMAN) {
            humanChips += pot;
            winner = "human";
        } else {
            botChips += pot;
            winner = "bot";
        }
        winningHandDescription = "Opponent folded";
        log.add(displayName(winnerSeat) + " wins the pot of " + pot + " (opponent folded).");
        pot = 0;
        buttonIsHuman = !buttonIsHuman;
    }

    private void resolveShowdown() {
        street = Street.SHOWDOWN;
        showdown = true;
        List<Card> humanBest = new ArrayList<>(humanHole);
        humanBest.addAll(board);
        List<Card> botBest = new ArrayList<>(botHole);
        botBest.addAll(board);

        long humanKey = HandEvaluator.evaluate(humanBest);
        long botKey = HandEvaluator.evaluate(botBest);
        String humanDesc = HandEvaluator.describe(humanKey);
        String botDesc = HandEvaluator.describe(botKey);
        humanModel.recordShowdown(humanAggressiveThisHand, humanLargestBetFraction,
            HandEvaluator.category(humanKey));

        if (humanKey > botKey) {
            humanChips += pot;
            winner = "human";
            winningHandDescription = humanDesc;
            log.add("Showdown: Human wins with " + humanDesc + " (bot had " + botDesc + ").");
        } else if (humanKey < botKey) {
            botChips += pot;
            winner = "bot";
            winningHandDescription = botDesc;
            log.add("Showdown: Bot wins with " + botDesc + " (human had " + humanDesc + ").");
        } else {
            int half = pot / 2;
            humanChips += half;
            botChips += pot - half;
            winner = "split";
            winningHandDescription = humanDesc;
            log.add("Showdown: split pot, both have " + humanDesc + ".");
        }
        pot = 0;
        handInProgress = false;
        street = Street.HAND_OVER;
        buttonIsHuman = !buttonIsHuman;
    }

    void maybeRunBotTurns() {
        int guard = 0;
        while (handInProgress && toAct == Seat.BOT && guard++ < 20) {
            runOneBotAction();
        }
    }

    Observation botObservation() {
        Observation obs = new Observation();
        obs.hole = Deck.indices(botHole);
        obs.board = Deck.indices(board);
        obs.pot = pot;
        obs.ownChips = botChips;
        obs.oppChips = humanChips;
        obs.ownContrib = botContrib;
        obs.oppContrib = humanContrib;
        obs.minRaiseTo = currentBet == 0
            ? MIN_BET
            : currentBet + Math.max(lastRaiseSize, MIN_BET);
        obs.opponentAggressive = humanRaisedThisStreet;
        obs.opponentChecked = humanCheckedThisStreet;
        return obs;
    }

    private void runOneBotAction() {
        Observation obs = botObservation();
        BotDecision decision = PokerBot.decide(obs, humanModel, rng);
        botNotes.add(streetName() + ": " + decision.analysis);

        boolean facingBet = currentBet > botContrib;
        if (decision.kind == BotDecision.Kind.RAISE) {
            ActionResult result = applyAction(Seat.BOT, "raise", decision.raiseTo);
            if (!result.legal) applyAction(Seat.BOT, "check", null);
        } else if (decision.kind == BotDecision.Kind.FOLD && facingBet) {
            applyAction(Seat.BOT, "fold", null);
        } else {
            applyAction(Seat.BOT, "check", null);
        }
    }

    private String streetName() {
        switch (street) {
            case PREFLOP: return "Preflop";
            case FLOP: return "Flop";
            case TURN: return "Turn";
            default: return "River";
        }
    }
}
