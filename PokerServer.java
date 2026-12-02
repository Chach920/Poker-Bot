import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PokerServer {
    static final int PORT = 8000;
    static final GameEngine game = new GameEngine();
    static final Path FRONTEND = Paths.get("frontend").toAbsolutePath().normalize();

    public static void main(String[] args) throws IOException {
        synchronized (game) {
            game.newGame();
            game.maybeRunBotTurns();
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", new StaticFileHandler());
        server.createContext("/api/state", new StateHandler());
        server.createContext("/api/action", new ActionHandler());
        server.setExecutor(null);
        server.start();
        System.out.println("Poker server running at http://localhost:" + PORT);
        System.out.println("Open that URL in a browser to play.");
    }

    static class StaticFileHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) path = "/index.html";
            Path file = FRONTEND.resolve(path.substring(1)).normalize();
            if (!file.startsWith(FRONTEND) || !Files.exists(file) || Files.isDirectory(file)) {
                byte[] body = "Not found".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(404, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
                return;
            }
            byte[] bytes = Files.readAllBytes(file);
            String name = file.getFileName().toString();
            String contentType = name.endsWith(".html") ? "text/html; charset=utf-8"
                    : name.endsWith(".css") ? "text/css; charset=utf-8"
                    : name.endsWith(".js") ? "application/javascript; charset=utf-8"
                    : "application/octet-stream";
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }
    }

    static class StateHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            try {
                String json;
                synchronized (game) {
                    json = JsonUtil.stateToJson(game);
                }
                sendJson(exchange, 200, json);
            } catch (RuntimeException e) {
                sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(String.valueOf(e.getMessage())) + "\"}");
            }
        }
    }

    static class ActionHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendJson(exchange, 405, "{\"error\":\"POST required\"}");
                return;
            }
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String action = JsonUtil.extractString(body, "action");
            Integer amount = JsonUtil.extractInt(body, "amount");

            if (action == null) {
                sendJson(exchange, 400, "{\"error\":\"missing action\"}");
                return;
            }

            try {
                int status = 200;
                String json;
                synchronized (game) {
                    switch (action) {
                        case "new-game":
                            game.newGame();
                            game.maybeRunBotTurns();
                            json = JsonUtil.stateToJson(game);
                            break;
                        case "new-hand":
                            if (!game.handInProgress && game.canStartHand()) {
                                game.startHand();
                                game.maybeRunBotTurns();
                            }
                            json = JsonUtil.stateToJson(game);
                            break;
                        case "fold":
                        case "check":
                        case "raise": {
                            GameEngine.ActionResult result =
                                game.applyAction(GameEngine.Seat.HUMAN, action, amount);
                            if (!result.legal) {
                                status = 400;
                                json = "{\"error\":\"" + JsonUtil.escape(result.error) + "\"}";
                            } else {
                                game.maybeRunBotTurns();
                                json = JsonUtil.stateToJson(game);
                            }
                            break;
                        }
                        default:
                            status = 400;
                            json = "{\"error\":\"unknown action\"}";
                    }
                }
                sendJson(exchange, status, json);
            } catch (RuntimeException e) {
                sendJson(exchange, 500, "{\"error\":\"" + JsonUtil.escape(String.valueOf(e.getMessage())) + "\"}");
            }
        }
    }

    static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}

class JsonUtil {
    static String extractString(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]*)\"").matcher(body);
        return m.find() ? m.group(1) : null;
    }

    static Integer extractInt(String body, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(-?\\d+)").matcher(body);
        return m.find() ? Integer.parseInt(m.group(1)) : null;
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static String str(String s) {
        return "\"" + escape(s) + "\"";
    }

    static String cardsArray(List<Card> cards) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < cards.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(str(cards.get(i).toString()));
        }
        return sb.append("]").toString();
    }

    static String stringsArray(List<String> lines, int limit) {
        int start = Math.max(0, lines.size() - limit);
        StringBuilder sb = new StringBuilder("[");
        for (int i = start; i < lines.size(); i++) {
            if (i > start) sb.append(",");
            sb.append(str(lines.get(i)));
        }
        return sb.append("]").toString();
    }

    static String stateToJson(GameEngine g) {
        boolean revealBotHole = g.showdown;
        int callAmount = g.toAct == GameEngine.Seat.HUMAN ? g.currentBet - g.humanContrib : 0;
        int minRaiseTo = g.currentBet == 0
                ? GameEngine.MIN_BET
                : g.currentBet + Math.max(g.lastRaiseSize, GameEngine.MIN_BET);
        int humanMaxRaiseTo = g.humanContrib + g.humanChips;

        StringBuilder sb = new StringBuilder("{");
        sb.append("\"handInProgress\":").append(g.handInProgress).append(",");
        sb.append("\"street\":").append(str(g.street.name())).append(",");
        sb.append("\"pot\":").append(g.pot).append(",");
        sb.append("\"humanChips\":").append(g.humanChips).append(",");
        sb.append("\"botChips\":").append(g.botChips).append(",");
        sb.append("\"humanContrib\":").append(g.humanContrib).append(",");
        sb.append("\"botContrib\":").append(g.botContrib).append(",");
        sb.append("\"currentBet\":").append(g.currentBet).append(",");
        sb.append("\"callAmount\":").append(Math.max(0, Math.min(callAmount, g.humanChips))).append(",");
        sb.append("\"minRaiseTo\":").append(Math.min(minRaiseTo, humanMaxRaiseTo)).append(",");
        sb.append("\"maxRaiseTo\":").append(humanMaxRaiseTo).append(",");
        sb.append("\"canRaise\":").append(g.humanCanRaise()).append(",");
        sb.append("\"toAct\":").append(g.toAct == null ? "null" : str(g.toAct == GameEngine.Seat.HUMAN ? "human" : "bot")).append(",");
        sb.append("\"buttonIsHuman\":").append(g.buttonIsHuman).append(",");
        sb.append("\"humanHole\":").append(cardsArray(g.humanHole)).append(",");
        sb.append("\"botHole\":").append(revealBotHole ? cardsArray(g.botHole) : "[]").append(",");
        sb.append("\"board\":").append(cardsArray(g.board)).append(",");
        sb.append("\"humanFolded\":").append(g.humanFolded).append(",");
        sb.append("\"botFolded\":").append(g.botFolded).append(",");
        sb.append("\"winner\":").append(g.winner == null ? "null" : str(g.winner)).append(",");
        sb.append("\"winningHandDescription\":").append(g.winningHandDescription == null ? "null" : str(g.winningHandDescription)).append(",");
        sb.append("\"canStartHand\":").append(g.canStartHand()).append(",");
        sb.append("\"botRead\":").append(str(g.humanModel.describe())).append(",");
        sb.append("\"botNotes\":").append(g.handInProgress ? "[]" : stringsArray(g.botNotes, 12)).append(",");
        sb.append("\"log\":").append(stringsArray(g.log, 12));
        sb.append("}");
        return sb.toString();
    }
}
