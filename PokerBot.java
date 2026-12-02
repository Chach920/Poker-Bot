import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

final class PokerBot {
    private static final double[] SIZE_FRACTIONS = {0.33, 0.5, 0.75, 1.0, 1.5};
    private static final double CALL_SHARPNESS = 12.0;
    private static final double HUMAN_FEAR = 0.15;
    private static final double PRIOR_FOLD_RATE = 0.35;
    private static final double FOLD_RATE_GAIN = 0.5;
    private static final double MAX_VALUE_SHOVE_FOLD_CHANCE = 0.75;
    private static final double COMMITTED_STACK_TO_POT = 3.0;
    private static final double MAX_CALL_CENTER = 0.95;
    private static final double RAISE_MARGIN = 0.03;
    private static final double ALL_IN_FRACTION = 0.8;
    private static final double VALUE_SHOVE_CALLED_EQUITY = 0.70;
    private static final double VALUE_SHOVE_RANGE_EQUITY = 0.60;
    private static final double OBVIOUS_BLUFF_FOLD_CHANCE = 0.85;
    private static final double OBVIOUS_BLUFF_MAX_EQUITY = 0.45;
    private static final double WETNESS_SCALE = 0.30;

    private PokerBot() {}

    private static final class RaiseEval {
        int total;
        double ev;
        double foldChance;
        double equityWhenCalled;
        double futureCost;
        boolean allIn;
        boolean valueShove;
        boolean obviousBluff;
    }

    static BotDecision decide(Observation obs, OpponentModel model, Random rng) {
        ComboTable table = EquityEngine.analyze(obs.hole, obs.board, rng);
        BluffDetector.Assessment read = BluffDetector.assess(obs, model, table);

        double totalWeight = 0;
        double equityRange = 0;
        double equityRandom = 0;
        double ourHigh = 0;
        double oppHighWeighted = 0;
        double oppHighUniform = 0;
        for (int j = 0; j < table.size; j++) {
            double w = table.weight[j];
            totalWeight += w;
            equityRange += w * table.equity[j];
            oppHighWeighted += w * table.oppHigh[j];
            equityRandom += table.equity[j];
            ourHigh += table.ourHigh[j];
            oppHighUniform += table.oppHigh[j];
        }
        equityRange /= totalWeight;
        oppHighWeighted /= totalWeight;
        equityRandom /= table.size;
        ourHigh /= table.size;
        oppHighUniform /= table.size;
        double wetness = Math.min(1.0, oppHighUniform / WETNESS_SCALE);

        int call = obs.callAmount();
        int own = obs.ownContrib;
        int opp = obs.oppContrib;
        int excessOpponentChips = Math.max(0, (opp - own) - obs.ownChips);
        double potAfterCall = obs.pot - excessOpponentChips + call;
        double stackAfterCall = Math.min(obs.ownChips - call, obs.oppChips);
        double futureCall = Math.min(1.0, 2 * equityRange)
            * BetPredictor.futureInvestment(obs, model, wetness, potAfterCall, stackAfterCall);
        double evCall = equityRange * (potAfterCall + 2 * futureCall) - (call + futureCall);

        RaiseEval bestRaise = null;
        if (obs.oppChips > 0 && obs.ownChips > call) {
            for (int total : candidateTotals(obs, potAfterCall)) {
                RaiseEval eval = evaluateRaise(obs, model, table, read, equityRange, wetness, potAfterCall, total);
                if (eval.allIn && !(eval.valueShove || eval.obviousBluff)) continue;
                if (bestRaise == null || eval.ev > bestRaise.ev) bestRaise = eval;
            }
        }

        double baseline = call > 0 ? Math.max(evCall, 0) : evCall;
        BotDecision.Kind kind;
        if (bestRaise != null && bestRaise.ev > baseline + RAISE_MARGIN * potAfterCall) {
            kind = BotDecision.Kind.RAISE;
        } else if (call > 0 && evCall < 0) {
            kind = BotDecision.Kind.FOLD;
        } else {
            kind = BotDecision.Kind.CHECK_CALL;
        }

        StringBuilder text = new StringBuilder();
        text.append(String.format("Equity vs likely range %.1f%% (vs random hand %.1f%%). ",
            equityRange * 100, equityRandom * 100));
        text.append(String.format("Chance I reach a straight or better %.1f%%, opponent %.1f%%. ",
            ourHigh * 100, oppHighWeighted * 100));
        if (read.shover) {
            text.append("Opponent looks like an all-in bot, so I treat their range as random. ");
        } else if (obs.opponentAggressive) {
            text.append(String.format("Opponent bet %.2fx pot%s; bluff or weak-bet likelihood %.0f%%. ",
                read.betFraction, read.overbet ? " (overbet)" : "", read.bluffProbability * 100));
        }
        text.append(String.format("Predicted extra cost to showdown %.0f. EV fold 0, EV %s %.1f",
            futureCall, call > 0 ? "call" : "check", evCall));
        if (bestRaise != null) {
            text.append(String.format(", EV raise to %d %.1f (fold chance %.0f%%)",
                bestRaise.total, bestRaise.ev, bestRaise.foldChance * 100));
        }
        text.append(". Decision: ").append(kind == BotDecision.Kind.RAISE
            ? "raise to " + bestRaise.total
            : kind == BotDecision.Kind.FOLD ? "fold" : (call > 0 ? "call" : "check")).append(".");

        boolean raising = kind == BotDecision.Kind.RAISE;
        return new BotDecision(kind, raising ? bestRaise.total : 0,
            raising && bestRaise.allIn, raising && bestRaise.valueShove, raising && bestRaise.obviousBluff,
            equityRange, read.bluffProbability, raising ? bestRaise.foldChance : 0, text.toString());
    }

    private static Set<Integer> candidateTotals(Observation obs, double potAfterCall) {
        int base = Math.max(obs.oppContrib, obs.ownContrib);
        int cap = obs.ownContrib + obs.ownChips;
        int floor = Math.min(obs.minRaiseTo, cap);
        Set<Integer> totals = new LinkedHashSet<>();
        for (double fraction : SIZE_FRACTIONS) {
            int raw = base + (int) Math.round(fraction * potAfterCall);
            int rounded = (int) (Math.round(raw / 10.0) * 10);
            totals.add(Math.max(floor, Math.min(cap, rounded)));
        }
        totals.add(floor);
        totals.add(cap);
        return totals;
    }

    private static RaiseEval evaluateRaise(Observation obs, OpponentModel model, ComboTable table,
                                           BluffDetector.Assessment read, double equityRange,
                                           double wetness, double potAfterCall, int total) {
        int base = Math.max(obs.oppContrib, obs.ownContrib);
        int opponentCapacity = obs.oppContrib + obs.oppChips;
        int effective = Math.min(total, opponentCapacity);
        double us = effective - obs.ownContrib;
        double opponentAdds = effective - obs.oppContrib;
        double rise = effective - base;

        double threshold = rise / (potAfterCall + rise);
        double observedFoldShift = FOLD_RATE_GAIN * (model.foldRate() - PRIOR_FOLD_RATE);
        double center = Math.max(0.05, Math.min(MAX_CALL_CENTER,
            threshold * (1 + HUMAN_FEAR * Math.min(1.0, rise / potAfterCall)) + observedFoldShift));

        double foldWeight = 0;
        double callWeight = 0;
        double callEquity = 0;
        for (int j = 0; j < table.size; j++) {
            double continueChance = read.shover
                ? 1.0
                : 1.0 / (1.0 + Math.exp(-CALL_SHARPNESS * (table.percentile[j] - center)));
            double w = table.weight[j];
            foldWeight += w * (1 - continueChance);
            callWeight += w * continueChance;
            callEquity += w * continueChance * table.equity[j];
        }
        double foldChance = foldWeight / (foldWeight + callWeight);
        double equityWhenCalled = callWeight > 1e-9 ? callEquity / callWeight : equityRange;

        double potAfter = obs.pot + us + opponentAdds;
        double stackLeft = Math.max(0, Math.min(obs.ownChips - us, obs.oppChips - opponentAdds));
        double future = Math.min(1.0, 2 * equityWhenCalled)
            * BetPredictor.futureInvestment(obs, model, wetness, potAfter, stackLeft);

        RaiseEval eval = new RaiseEval();
        eval.total = total;
        eval.foldChance = foldChance;
        eval.equityWhenCalled = equityWhenCalled;
        eval.futureCost = future;
        eval.ev = foldChance * obs.pot
            + (1 - foldChance) * (equityWhenCalled * (potAfter + 2 * future) - (us + future));
        eval.allIn = us >= ALL_IN_FRACTION * obs.ownChips;
        boolean committed = obs.ownChips <= COMMITTED_STACK_TO_POT * potAfterCall;
        eval.valueShove = equityWhenCalled >= VALUE_SHOVE_CALLED_EQUITY
            && equityRange >= VALUE_SHOVE_RANGE_EQUITY
            && (foldChance <= MAX_VALUE_SHOVE_FOLD_CHANCE || committed);
        eval.obviousBluff = !read.shover && foldChance >= OBVIOUS_BLUFF_FOLD_CHANCE
            && equityRange <= OBVIOUS_BLUFF_MAX_EQUITY;
        return eval;
    }
}
