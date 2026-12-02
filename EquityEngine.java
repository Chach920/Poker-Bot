import java.util.Arrays;
import java.util.Random;

final class EquityEngine {
    private static final int FLOP_RUNOUTS = 100;
    private static final int PREFLOP_RUNOUTS = 60;
    private static final double FLUSH_DRAW_BONUS = 0.35;
    private static final double OPEN_ENDED_BONUS = 0.25;
    private static final double GUTSHOT_BONUS = 0.12;
    private static final double STRONG_PREFLOP_PERCENTILE = 0.85;
    private static final double MEDIUM_PREFLOP_PERCENTILE = 0.50;

    private EquityEngine() {}

    static ComboTable analyze(int[] hole, int[] board, Random rng) {
        int boardLen = board.length;
        boolean[] dead = new boolean[52];
        for (int c : hole) dead[c] = true;
        for (int c : board) dead[c] = true;

        int liveCount = 52 - hole.length - boardLen;
        int[] live = new int[liveCount];
        int next = 0;
        for (int c = 0; c < 52; c++) {
            if (!dead[c]) live[next++] = c;
        }

        int comboCount = liveCount * (liveCount - 1) / 2;
        ComboTable table = new ComboTable(comboCount);
        int need = 5 - boardLen;

        int[] our = new int[7];
        int[] opp = new int[7];
        our[0] = hole[0];
        our[1] = hole[1];
        for (int k = 0; k < boardLen; k++) {
            our[2 + k] = board[k];
            opp[2 + k] = board[k];
        }
        int[] pool = new int[liveCount - 2];
        int boardCategory = boardLen >= 3
            ? HandEvaluator.category(HandEvaluator.evaluate(board, boardLen))
            : -1;
        double[] tally = new double[4];

        int combo = 0;
        for (int i = 0; i < liveCount; i++) {
            for (int j = i + 1; j < liveCount; j++) {
                opp[0] = live[i];
                opp[1] = live[j];
                int p = 0;
                for (int k = 0; k < liveCount; k++) {
                    if (k != i && k != j) pool[p++] = live[k];
                }

                Arrays.fill(tally, 0);
                if (need == 0) {
                    tallyOutcome(our, opp, tally);
                } else if (need == 1) {
                    for (int card : pool) {
                        our[2 + boardLen] = card;
                        opp[2 + boardLen] = card;
                        tallyOutcome(our, opp, tally);
                    }
                } else {
                    int runouts = need == 2 ? FLOP_RUNOUTS : PREFLOP_RUNOUTS;
                    for (int r = 0; r < runouts; r++) {
                        for (int t = 0; t < need; t++) {
                            int pick = t + rng.nextInt(pool.length - t);
                            int swap = pool[t];
                            pool[t] = pool[pick];
                            pool[pick] = swap;
                            our[2 + boardLen + t] = pool[t];
                            opp[2 + boardLen + t] = pool[t];
                        }
                        tallyOutcome(our, opp, tally);
                    }
                }

                table.oppA[combo] = live[i];
                table.oppB[combo] = live[j];
                table.equity[combo] = tally[0] / tally[3];
                table.ourHigh[combo] = tally[1] / tally[3];
                table.oppHigh[combo] = tally[2] / tally[3];
                table.weight[combo] = 1.0;

                if (boardLen >= 3) {
                    long key = HandEvaluator.evaluate(opp, 2 + boardLen);
                    int category = HandEvaluator.category(key);
                    double bonus = drawBonus(live[i], live[j], board);
                    table.shape[combo] = category + HandEvaluator.tieFraction(key) * 0.99 + bonus;
                    boolean improved = category > boardCategory;
                    if (improved && category >= HandEvaluator.TWO_PAIR) table.klass[combo] = ComboTable.STRONG;
                    else if (improved) table.klass[combo] = ComboTable.MEDIUM;
                    else if (bonus > 0) table.klass[combo] = ComboTable.DRAW;
                    else table.klass[combo] = ComboTable.WEAK;
                } else {
                    table.shape[combo] = PreflopRanking.score(live[i], live[j]);
                }
                combo++;
            }
        }

        assignPercentiles(table);
        if (boardLen < 3) {
            for (int c = 0; c < table.size; c++) {
                double q = table.percentile[c];
                table.klass[c] = q >= STRONG_PREFLOP_PERCENTILE ? ComboTable.STRONG
                    : q >= MEDIUM_PREFLOP_PERCENTILE ? ComboTable.MEDIUM : ComboTable.WEAK;
            }
        }
        return table;
    }

    private static void tallyOutcome(int[] our, int[] opp, double[] tally) {
        long ourKey = HandEvaluator.evaluate(our, 7);
        long oppKey = HandEvaluator.evaluate(opp, 7);
        if (ourKey > oppKey) tally[0] += 1.0;
        else if (ourKey == oppKey) tally[0] += 0.5;
        if (HandEvaluator.category(ourKey) >= HandEvaluator.STRAIGHT) tally[1] += 1.0;
        if (HandEvaluator.category(oppKey) >= HandEvaluator.STRAIGHT) tally[2] += 1.0;
        tally[3] += 1.0;
    }

    private static void assignPercentiles(ComboTable table) {
        int n = table.size;
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Double.compare(table.shape[a], table.shape[b]));
        int start = 0;
        while (start < n) {
            int end = start;
            while (end + 1 < n && table.shape[order[end + 1]] == table.shape[order[start]]) end++;
            double q = n == 1 ? 0.5 : ((start + end) / 2.0) / (n - 1);
            for (int k = start; k <= end; k++) table.percentile[order[k]] = q;
            start = end + 1;
        }
    }

    private static double drawBonus(int a, int b, int[] board) {
        if (board.length >= 5) return 0;
        int[] suitBoard = new int[5];
        int boardMask = 0;
        for (int c : board) {
            suitBoard[Card.suitOf(c)]++;
            boardMask |= 1 << Card.rankOf(c);
        }
        int[] suitAll = suitBoard.clone();
        suitAll[Card.suitOf(a)]++;
        suitAll[Card.suitOf(b)]++;

        double bonus = 0;
        for (int s = 1; s <= 4; s++) {
            if (suitAll[s] == 4 && suitAll[s] > suitBoard[s]) bonus = FLUSH_DRAW_BONUS;
        }
        int allMask = boardMask | (1 << Card.rankOf(a)) | (1 << Card.rankOf(b));
        int newWindows = fourOfFiveWindows(allMask) - fourOfFiveWindows(boardMask);
        if (newWindows >= 2) bonus += OPEN_ENDED_BONUS;
        else if (newWindows == 1) bonus += GUTSHOT_BONUS;
        return bonus;
    }

    private static int fourOfFiveWindows(int mask) {
        if (((mask >> 14) & 1) == 1) mask |= 1 << 1;
        int windows = 0;
        for (int high = 14; high >= 5; high--) {
            int present = Integer.bitCount(mask & (0b11111 << (high - 4)));
            if (present == 4) windows++;
        }
        return windows;
    }
}
