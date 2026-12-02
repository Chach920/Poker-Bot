import java.util.Random;

final class TestSupport {
    static int failures = 0;

    static void check(String label, boolean pass) {
        System.out.println((pass ? "PASS" : "FAIL") + " - " + label);
        if (!pass) failures++;
    }

    static int[] cards(String... names) {
        int[] out = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            String name = names[i];
            String rank = name.substring(0, name.length() - 1);
            int suit = "CDHS".indexOf(name.charAt(name.length() - 1)) + 1;
            int value = rank.equals("A") ? 1 : rank.equals("K") ? 13 : rank.equals("Q") ? 12
                : rank.equals("J") ? 11 : Integer.parseInt(rank);
            out[i] = new Card(value, suit).index();
        }
        return out;
    }

    static Observation observation(String[] hole, String[] board, int pot, int ownChips, int oppChips,
                                   int ownContrib, int oppContrib, boolean opponentAggressive) {
        Observation o = new Observation();
        o.hole = cards(hole);
        o.board = board.length == 0 ? new int[0] : cards(board);
        o.pot = pot;
        o.ownChips = ownChips;
        o.oppChips = oppChips;
        o.ownContrib = ownContrib;
        o.oppContrib = oppContrib;
        o.minRaiseTo = oppContrib == 0 ? 20 : oppContrib + Math.max(20, oppContrib - ownContrib);
        o.opponentAggressive = opponentAggressive;
        return o;
    }

    static double averageEquity(ComboTable t) {
        double s = 0;
        for (int j = 0; j < t.size; j++) s += t.equity[j];
        return s / t.size;
    }

    static double finish(String name) {
        System.out.println(failures == 0 ? "\nALL " + name + " TESTS PASSED" : "\n" + failures + " " + name + " TEST(S) FAILED");
        return failures;
    }

    static Random seeded(long seed) {
        return new Random(seed);
    }
}
