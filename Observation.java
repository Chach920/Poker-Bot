final class Observation {
    int[] hole;
    int[] board;
    int pot;
    int ownChips;
    int oppChips;
    int ownContrib;
    int oppContrib;
    int minRaiseTo;
    boolean opponentAggressive;
    boolean opponentChecked;

    int callAmount() {
        return Math.min(Math.max(0, oppContrib - ownContrib), ownChips);
    }

    double betFractionFaced() {
        int toCall = Math.max(0, oppContrib - ownContrib);
        int potBeforeBet = pot - toCall;
        if (potBeforeBet <= 0) return 3.0;
        return Math.min(3.0, (double) toCall / potBeforeBet);
    }

    double opponentStackShare() {
        int total = oppContrib + oppChips;
        return total <= 0 ? 0 : (double) oppContrib / total;
    }

    int streetsRemaining() {
        if (board.length == 0) return 3;
        if (board.length == 3) return 2;
        if (board.length == 4) return 1;
        return 0;
    }
}
