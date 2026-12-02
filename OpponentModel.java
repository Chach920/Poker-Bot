final class OpponentModel {
    private static final double PRIOR_AGGRESSION = 0.40;
    private static final double PRIOR_AGGRESSION_WEIGHT = 6;
    private static final double PRIOR_BET_FRACTION = 0.60;
    private static final double PRIOR_BET_FRACTION_WEIGHT = 3;
    private static final double PRIOR_BLUFF_RATE = 0.18;
    private static final double PRIOR_BLUFF_WEIGHT = 5;
    private static final double PRIOR_FOLD_RATE = 0.35;
    private static final double PRIOR_FOLD_WEIGHT = 4;
    private static final double SHOVE_SMOOTHING = 0.35;
    private static final int SHOVE_MIN_OBSERVATIONS = 3;
    private static final double SHOVE_THRESHOLD = 0.60;

    private int hands;
    private int actions;
    private int aggressiveActions;
    private int folds;
    private double betFractionSum;
    private int betFractionCount;
    private double shoveAverage;
    private int shoveObservations;
    private int betsFaced;
    private int foldsToBets;
    private int aggressiveShowdowns;
    private int bluffShowdowns;

    void recordHandStart() {
        hands++;
    }

    void recordAggressive(double betFraction, boolean allIn) {
        actions++;
        aggressiveActions++;
        betFractionSum += Math.min(3.0, Math.max(0, betFraction));
        betFractionCount++;
        updateShove(allIn ? 1.0 : 0.0);
    }

    void recordPassive() {
        actions++;
        updateShove(0.0);
    }

    void recordFold() {
        actions++;
        folds++;
        updateShove(0.0);
    }

    void recordFacingBet(boolean folded) {
        betsFaced++;
        if (folded) foldsToBets++;
    }

    void recordShowdown(boolean wasAggressive, double largestBetFraction, int handCategory) {
        if (!wasAggressive) return;
        aggressiveShowdowns++;
        boolean weakHand = handCategory == HandEvaluator.HIGH_CARD
            || (handCategory == HandEvaluator.ONE_PAIR && largestBetFraction >= 1.0);
        if (weakHand) bluffShowdowns++;
    }

    private void updateShove(double value) {
        shoveAverage = shoveObservations == 0
            ? value
            : (1 - SHOVE_SMOOTHING) * shoveAverage + SHOVE_SMOOTHING * value;
        shoveObservations++;
    }

    double aggressionFrequency() {
        return (aggressiveActions + PRIOR_AGGRESSION * PRIOR_AGGRESSION_WEIGHT)
            / (actions + PRIOR_AGGRESSION_WEIGHT);
    }

    double averageBetFraction() {
        return (betFractionSum + PRIOR_BET_FRACTION * PRIOR_BET_FRACTION_WEIGHT)
            / (betFractionCount + PRIOR_BET_FRACTION_WEIGHT);
    }

    double foldRate() {
        return (foldsToBets + PRIOR_FOLD_RATE * PRIOR_FOLD_WEIGHT) / (betsFaced + PRIOR_FOLD_WEIGHT);
    }

    double bluffRate() {
        return (bluffShowdowns + PRIOR_BLUFF_RATE * PRIOR_BLUFF_WEIGHT)
            / (aggressiveShowdowns + PRIOR_BLUFF_WEIGHT);
    }

    boolean isShoverBot() {
        return shoveObservations >= SHOVE_MIN_OBSERVATIONS && shoveAverage >= SHOVE_THRESHOLD;
    }

    String describe() {
        return String.format("aggression %.0f%%, average bet %.2fx pot, bluff rate %.0f%%, fold-to-bet rate %.0f%%, all-in bot: %s",
            aggressionFrequency() * 100, averageBetFraction(), bluffRate() * 100, foldRate() * 100,
            isShoverBot() ? "yes" : "no");
    }
}
