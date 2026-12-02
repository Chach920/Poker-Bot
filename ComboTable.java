final class ComboTable {
    static final int STRONG = 0;
    static final int MEDIUM = 1;
    static final int DRAW = 2;
    static final int WEAK = 3;

    final int size;
    final int[] oppA;
    final int[] oppB;
    final double[] equity;
    final double[] ourHigh;
    final double[] oppHigh;
    final double[] shape;
    final double[] percentile;
    final int[] klass;
    final double[] weight;

    ComboTable(int size) {
        this.size = size;
        oppA = new int[size];
        oppB = new int[size];
        equity = new double[size];
        ourHigh = new double[size];
        oppHigh = new double[size];
        shape = new double[size];
        percentile = new double[size];
        klass = new int[size];
        weight = new double[size];
    }
}
