import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class Deck {
    private Deck() {}

    public static List<Card> full() {
        List<Card> deck = new ArrayList<>(52);
        for (int i = 0; i < 52; i++) {
            deck.add(Card.of(i));
        }
        return deck;
    }

    public static List<Card> shuffled(Random rng) {
        List<Card> deck = full();
        Collections.shuffle(deck, rng);
        return deck;
    }

    public static int[] indices(List<Card> cards) {
        int[] out = new int[cards.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = cards.get(i).index();
        }
        return out;
    }
}
