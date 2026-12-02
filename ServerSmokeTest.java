import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ServerSmokeTest {
    static int failures = 0;

    public static void main(String[] args) throws Exception {
        Thread serverThread = new Thread(() -> {
            try { PokerServer.main(new String[0]); } catch (Exception e) { e.printStackTrace(); }
        });
        serverThread.setDaemon(true);
        serverThread.start();
        Thread.sleep(1200);

        HttpClient client = HttpClient.newHttpClient();
        String base = "http://localhost:8000";

        HttpResponse<String> home = get(client, base + "/");
        check("GET / serves the frontend page", home.statusCode() == 200 && home.body().contains("Heads-up hold'em"));

        HttpResponse<String> escape = get(client, base + "/..%2fPokerServer.java");
        check("path traversal outside frontend/ is refused", escape.statusCode() == 404);

        HttpResponse<String> state = get(client, base + "/api/state");
        check("GET /api/state returns 200", state.statusCode() == 200);
        System.out.println("Initial state: " + state.body());
        check("initial state has the expected chip totals",
            extractInt(state.body(), "humanChips") + extractInt(state.body(), "botChips") + extractInt(state.body(), "pot") == 4000);

        for (int i = 0; i < 40 && stillHumanTurn(state.body()) && handInProgress(state.body()); i++) {
            boolean canRaise = state.body().contains("\"canRaise\":true");
            String action = (i % 3 == 2 && canRaise) ? "raise" : "check";
            String body = action.equals("raise")
                ? "{\"action\":\"raise\",\"amount\":" + extractInt(state.body(), "minRaiseTo") + "}"
                : "{\"action\":\"check\"}";
            HttpResponse<String> res = post(client, base + "/api/action", body);
            if (res.statusCode() != 200) {
                System.out.println("Action failed: " + res.body());
                break;
            }
            state = res;
            System.out.println("After " + action + ": street=" + extractString(state.body(), "street")
                + " pot=" + extractInt(state.body(), "pot")
                + " toAct=" + extractString(state.body(), "toAct")
                + " handInProgress=" + handInProgress(state.body()));
        }

        check("chip conservation holds via HTTP layer",
            extractInt(state.body(), "humanChips") + extractInt(state.body(), "botChips") + extractInt(state.body(), "pot") == 4000);

        if (!handInProgress(state.body())) {
            System.out.println("Hand finished. winner=" + extractString(state.body(), "winner"));
            check("bot analysis is shown once the hand is over", state.body().contains("\"botNotes\":[") && !state.body().contains("\"botNotes\":[]"));
            HttpResponse<String> newHand = post(client, base + "/api/action", "{\"action\":\"new-hand\"}");
            check("new-hand action succeeds after a hand ends", newHand.statusCode() == 200);
            if (handInProgress(newHand.body())) {
                check("bot hole cards hidden while the new hand is in progress", newHand.body().contains("\"botHole\":[]"));
                check("bot analysis hidden while the new hand is in progress", newHand.body().contains("\"botNotes\":[]"));
                state = newHand;
            }
        }

        if (handInProgress(state.body()) && stillHumanTurn(state.body())) {
            HttpResponse<String> badRaise = post(client, base + "/api/action", "{\"action\":\"raise\",\"amount\":1}");
            check("illegal raise amount rejected with 400", badRaise.statusCode() == 400);
        }

        HttpResponse<String> badAction = post(client, base + "/api/action", "{\"action\":\"dance\"}");
        check("unknown action rejected with 400", badAction.statusCode() == 400);

        System.out.println(failures == 0 ? "\nALL SERVER SMOKE TESTS PASSED" : "\n" + failures + " SERVER TEST(S) FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static boolean stillHumanTurn(String json) {
        return "human".equals(extractString(json, "toAct"));
    }

    static boolean handInProgress(String json) {
        return json.contains("\"handInProgress\":true");
    }

    static int currentBet(String json) {
        return extractInt(json, "currentBet");
    }

    static String extractString(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(body);
        return m.find() ? m.group(1) : null;
    }

    static int extractInt(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(body);
        return m.find() ? Integer.parseInt(m.group(1)) : -99999;
    }

    static void check(String label, boolean pass) {
        System.out.println((pass ? "PASS" : "FAIL") + " - " + label);
        if (!pass) failures++;
    }

    static HttpResponse<String> get(HttpClient c, String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        return c.send(req, HttpResponse.BodyHandlers.ofString());
    }

    static HttpResponse<String> post(HttpClient c, String url, String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return c.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
