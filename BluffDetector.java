import java.util.Arrays;

final class BluffDetector {
    private static final double STRONG_BET = 0.75;
    private static final double DRAW_BET = 0.45;
    private static final double MEDIUM_BET = 0.35;
    private static final double STRONG_CHECK = 0.30;
    private static final double MEDIUM_CHECK = 0.75;
    private static final double DRAW_CHECK = 0.70;
    private static final double WEAK_CHECK = 0.85;
    private static final double SMALL_BET_LIMIT = 0.40;
    private static final double SMALL_BET_BOOST = 1.3;
    private static final double MAX_OVERBET_EXCESS = 2.0;
    private static final double STACK_RISK_DISCOUNT = 0.7;

    static final class Assessment {
        double bluffProbability;
        double betFraction;
        boolean overbet;
        boolean shover;
    }

    private BluffDetector() {}

    static Assessment assess(Observation obs, OpponentModel model, ComboTable table) {
        Assessment result = new Assessment();
        Arrays.fill(table.weight, 0, table.size, 1.0);

        if (model.isShoverBot()) {
            result.shover = true;
            result.bluffProbability = 1.0;
            return result;
        }

        if (obs.opponentAggressive) {
            double fraction = obs.betFractionFaced();
            double excess = Math.min(MAX_OVERBET_EXCESS, Math.max(0, fraction - 1.0));
            double riskFactor = 1.0 - STACK_RISK_DISCOUNT * obs.opponentStackShare();
            double weakBet = model.bluffRate()
                * (fraction < SMALL_BET_LIMIT ? SMALL_BET_BOOST : 1.0)
                * (1 + 0.5 * excess) * riskFactor;
            double mediumBet = MEDIUM_BET * (1 + 0.25 * excess) * riskFactor;

            double total = 0;
            double bluffMass = 0;
            for (int j = 0; j < table.size; j++) {
                double w;
                switch (table.klass[j]) {
                    case ComboTable.STRONG: w = STRONG_BET; break;
                    case ComboTable.MEDIUM: w = mediumBet; break;
                    case ComboTable.DRAW: w = DRAW_BET; break;
                    default: w = weakBet; break;
                }
                table.weight[j] = w;
                total += w;
                if (table.klass[j] == ComboTable.WEAK || table.klass[j] == ComboTable.DRAW) bluffMass += w;
            }
            result.betFraction = fraction;
            result.overbet = fraction > 1.0;
            result.bluffProbability = total > 0 ? bluffMass / total : 0;
        } else if (obs.opponentChecked) {
            for (int j = 0; j < table.size; j++) {
                switch (table.klass[j]) {
                    case ComboTable.STRONG: table.weight[j] = STRONG_CHECK; break;
                    case ComboTable.MEDIUM: table.weight[j] = MEDIUM_CHECK; break;
                    case ComboTable.DRAW: table.weight[j] = DRAW_CHECK; break;
                    default: table.weight[j] = WEAK_CHECK; break;
                }
            }
        }
        return result;
    }
}
