1. Goal
    I built this algorthm for fun. I've been playing poker with friends lately, and wanted to build something that used that experience and taught me a bit about statistics, algorithm design, etc...
    What kind of incited this project directly was my friend's flawed poker strategy. He would justify checks by comparing the cost of the check to the amount in the pot. Ex, if the pot was 100 and two people were playing, he would match a raise of 50 (total pot 200) if he thought he had a 25% chance of winning. However, he completely ignored the future raises, trapping him in a cycle that drained the winnings from his otherwise solid intuition, strategy, and luck.

2. General idea
    * Score hands based on the expected chance of winning given cards in hand and cards shown.
    * Decide between raising/checking/folding based on that chance and a projection of future bets
    * Adjust depending on conditions that suggest bluffing behavior, bots that always go all-in, etc...

Just a general disclaimer...
 - Code itself was AI generated
 - Exact implementation was controlled by me and specified directly in prompting
 - I have reviewed the code manually to ensure its accurate depiction of my vision and for personal understanding

To run, input:

javac *.java

java PokerServer

Then open localhost in browser.
