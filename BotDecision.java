final class BotDecision {
    enum Kind { FOLD, CHECK_CALL, RAISE }

    final Kind kind;
    final int raiseTo;
    final boolean allIn;
    final boolean valueShove;
    final boolean obviousBluff;
    final double equityVsRange;
    final double bluffProbability;
    final double foldChance;
    final String analysis;

    BotDecision(Kind kind, int raiseTo, boolean allIn, boolean valueShove, boolean obviousBluff,
                double equityVsRange, double bluffProbability, double foldChance, String analysis) {
        this.kind = kind;
        this.raiseTo = raiseTo;
        this.allIn = allIn;
        this.valueShove = valueShove;
        this.obviousBluff = obviousBluff;
        this.equityVsRange = equityVsRange;
        this.bluffProbability = bluffProbability;
        this.foldChance = foldChance;
        this.analysis = analysis;
    }
}
