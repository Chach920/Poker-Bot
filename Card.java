import java.util.Objects;

public final class Card {
    private static final String[] VALUE_NAMES = {
        "", "A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"
    };
    private static final String[] SUIT_NAMES = { "", "C", "D", "H", "S" };
    private static final Card[] ALL = new Card[52];
    private static final int[] RANKS = new int[52];
    private static final int[] SUITS = new int[52];

    static {
        for (int i = 0; i < 52; i++) {
            ALL[i] = new Card(i / 4 + 1, i % 4 + 1);
            RANKS[i] = ALL[i].getRankHigh();
            SUITS[i] = ALL[i].getSuit();
        }
    }

    private final int value;
    private final int suit;

    public Card(int value, int suit) {
        if (value < 1 || value > 13) {
            throw new IllegalArgumentException("Card value must be 1-13, got " + value);
        }
        if (suit < 1 || suit > 4) {
            throw new IllegalArgumentException("Card suit must be 1-4, got " + suit);
        }
        this.value = value;
        this.suit = suit;
    }

    public static Card of(int index) {
        return ALL[index];
    }

    public static int rankOf(int index) {
        return RANKS[index];
    }

    public static int suitOf(int index) {
        return SUITS[index];
    }

    public int getValue() {
        return value;
    }

    public int getSuit() {
        return suit;
    }

    public int getRankHigh() {
        return value == 1 ? 14 : value;
    }

    public int index() {
        return (value - 1) * 4 + (suit - 1);
    }

    @Override
    public String toString() {
        return VALUE_NAMES[value] + SUIT_NAMES[suit];
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Card)) return false;
        Card c = (Card) o;
        return value == c.value && suit == c.suit;
    }

    @Override
    public int hashCode() {
        return Objects.hash(value, suit);
    }
}
