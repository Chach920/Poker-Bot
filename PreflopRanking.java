public final class PreflopRanking {
    private PreflopRanking() {}

    public static double score(int cardA, int cardB) {
        int rankA = Card.rankOf(cardA);
        int rankB = Card.rankOf(cardB);
        int high = Math.max(rankA, rankB);
        int low = Math.min(rankA, rankB);

        double raw;
        if (high == 14) raw = 10;
        else if (high == 13) raw = 8;
        else if (high == 12) raw = 7;
        else if (high == 11) raw = 6;
        else raw = high / 2.0;

        if (rankA == rankB) {
            raw = Math.max(5, raw * 2);
        } else {
            if (Card.suitOf(cardA) == Card.suitOf(cardB)) raw += 2;
            int gap = high - low - 1;
            if (gap == 1) raw -= 1;
            else if (gap == 2) raw -= 2;
            else if (gap == 3) raw -= 4;
            else if (gap >= 4) raw -= 5;
            if (gap <= 1 && high < 12) raw += 1;
        }

        raw = Math.max(0, Math.min(20, raw));
        return raw * 5.0;
    }
}
