final class BetPredictor {
    private static final double SHOVER_AGGRESSION = 0.95;
    private static final double SHOVER_BET_FRACTION = 3.0;
    private static final double WETNESS_AGGRESSION_GAIN = 0.5;
    private static final double WETNESS_SIZE_GAIN = 0.4;
    private static final double LATER_STREET_GAIN = 0.15;
    private static final double MAX_BET_CHANCE = 0.95;

    private BetPredictor() {}

    static double futureInvestment(Observation obs, OpponentModel model, double wetness,
                                   double pot, double stack) {
        boolean shover = model.isShoverBot();
        double aggression = shover ? SHOVER_AGGRESSION : model.aggressionFrequency();
        double fraction = shover ? SHOVER_BET_FRACTION : model.averageBetFraction();
        double total = 0;
        double projectedPot = pot;
        for (int street = 0; street < obs.streetsRemaining(); street++) {
            double chance = Math.min(MAX_BET_CHANCE,
                aggression * (1 + WETNESS_AGGRESSION_GAIN * wetness) * (1 + LATER_STREET_GAIN * street));
            double bet = Math.min(stack - total, fraction * (1 + WETNESS_SIZE_GAIN * wetness) * projectedPot);
            if (bet <= 0) break;
            total += chance * bet;
            projectedPot += 2 * chance * bet;
        }
        return Math.max(0, total);
    }
}
