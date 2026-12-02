import java.util.List;

public final class HandEvaluator {
    public static final int HIGH_CARD = 0;
    public static final int ONE_PAIR = 1;
    public static final int TWO_PAIR = 2;
    public static final int TRIPS = 3;
    public static final int STRAIGHT = 4;
    public static final int FLUSH = 5;
    public static final int FULL_HOUSE = 6;
    public static final int QUADS = 7;
    public static final int STRAIGHT_FLUSH = 8;

    private static final String[] CATEGORY_NAMES = {
        "High card", "Pair", "Two pair", "Three of a kind", "Straight",
        "Flush", "Full house", "Four of a kind", "Straight flush"
    };

    private static final int TIE_BITS = 20;
    private static final long TIE_MASK = (1L << TIE_BITS) - 1;

    private HandEvaluator() {}

    public static long evaluate(List<Card> cards) {
        int[] idx = Deck.indices(cards);
        return evaluate(idx, idx.length);
    }

    public static long evaluate(int[] cards, int n) {
        int[] rankCount = new int[15];
        int[] suitCount = new int[5];
        int[] suitMask = new int[5];
        int allMask = 0;
        for (int i = 0; i < n; i++) {
            int r = Card.rankOf(cards[i]);
            int s = Card.suitOf(cards[i]);
            rankCount[r]++;
            suitCount[s]++;
            suitMask[s] |= 1 << r;
            allMask |= 1 << r;
        }

        int flushSuit = 0;
        for (int s = 1; s <= 4; s++) {
            if (suitCount[s] >= 5) flushSuit = s;
        }
        if (flushSuit > 0) {
            int straightFlushTop = straightTop(suitMask[flushSuit]);
            if (straightFlushTop > 0) return make(STRAIGHT_FLUSH, straightFlushTop, 1);
        }

        int quad = 0;
        int[] trips = new int[4];
        int tripCount = 0;
        int[] pairs = new int[4];
        int pairCount = 0;
        for (int r = 14; r >= 2; r--) {
            int c = rankCount[r];
            if (c == 4) quad = r;
            else if (c == 3) trips[tripCount++] = r;
            else if (c == 2) pairs[pairCount++] = r;
        }

        if (quad > 0) {
            int kicker = kickers(rankCount, 1 << quad, 1);
            return make(QUADS, (quad << 4) | kicker, 2);
        }
        if (tripCount >= 1 && (tripCount >= 2 || pairCount >= 1)) {
            int pairPart = pairCount >= 1 ? pairs[0] : 0;
            if (tripCount >= 2) pairPart = Math.max(pairPart, trips[1]);
            return make(FULL_HOUSE, (trips[0] << 4) | pairPart, 2);
        }
        if (flushSuit > 0) {
            int packed = 0;
            int found = 0;
            for (int r = 14; r >= 2 && found < 5; r--) {
                if (((suitMask[flushSuit] >> r) & 1) == 1) {
                    packed = (packed << 4) | r;
                    found++;
                }
            }
            return make(FLUSH, packed, 5);
        }
        int straightHigh = straightTop(allMask);
        if (straightHigh > 0) return make(STRAIGHT, straightHigh, 1);
        if (tripCount == 1) {
            int kick = kickers(rankCount, 1 << trips[0], 2);
            return make(TRIPS, (trips[0] << 8) | kick, 3);
        }
        if (pairCount >= 2) {
            int kick = kickers(rankCount, (1 << pairs[0]) | (1 << pairs[1]), 1);
            return make(TWO_PAIR, (pairs[0] << 8) | (pairs[1] << 4) | kick, 3);
        }
        if (pairCount == 1) {
            int kick = kickers(rankCount, 1 << pairs[0], 3);
            return make(ONE_PAIR, (pairs[0] << 12) | kick, 4);
        }
        return make(HIGH_CARD, kickers(rankCount, 0, 5), 5);
    }

    public static int category(long key) {
        return (int) (key >> TIE_BITS);
    }

    public static double tieFraction(long key) {
        return (key & TIE_MASK) / (double) TIE_MASK;
    }

    public static String describe(long key) {
        return CATEGORY_NAMES[category(key)];
    }

    public static String describeBest(List<Card> cards) {
        return describe(evaluate(cards));
    }

    private static long make(int category, int nibbles, int count) {
        return ((long) category << TIE_BITS) | ((long) nibbles << (4 * (5 - count)));
    }

    private static int kickers(int[] rankCount, int excludeMask, int count) {
        int value = 0;
        int found = 0;
        for (int r = 14; r >= 2 && found < count; r--) {
            if (rankCount[r] > 0 && ((excludeMask >> r) & 1) == 0) {
                value = (value << 4) | r;
                found++;
            }
        }
        return value << (4 * (count - found));
    }

    private static int straightTop(int mask) {
        if (((mask >> 14) & 1) == 1) mask |= 1 << 1;
        for (int high = 14; high >= 5; high--) {
            int window = 0b11111 << (high - 4);
            if ((mask & window) == window) return high;
        }
        return 0;
    }
}
