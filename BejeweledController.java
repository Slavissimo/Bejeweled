package sk.school.bejeweled.server.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.WebApplicationContext;
import sk.school.bejeweled.entity.Comment;
import sk.school.bejeweled.entity.Score;
import sk.school.bejeweled.model.Board;
import sk.school.bejeweled.model.GemType;
import sk.school.bejeweled.model.Position;
import sk.school.bejeweled.service.CommentService;
import sk.school.bejeweled.service.RatingService;
import sk.school.bejeweled.service.ScoreService;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
@Scope(WebApplicationContext.SCOPE_SESSION)
@RequestMapping("/bejeweled")
public class BejeweledController {

    private static final String GAME_NAME = "bejeweled";
    private static final int POINTS_PER_GEM = 10;

    private final ScoreService scoreService;
    private final CommentService commentService;
    private final RatingService ratingService;

    private Board board;
    private int score = 0;
    private int combo = 0;
    private String message = "";
    private boolean gameOver = false;
    private boolean gameStarted = false;
    private boolean scoreSaved = false;
    private int timeLeft = 120;
    private static final int GAME_DURATION = 120;

    @Autowired
    public BejeweledController(ScoreService scoreService,
                                CommentService commentService,
                                RatingService ratingService) {
        this.scoreService = scoreService;
        this.commentService = commentService;
        this.ratingService = ratingService;
    }

    @RequestMapping
    public String bejeweled(
            @RequestParam(value = "row1", required = false) Integer row1,
            @RequestParam(value = "col1", required = false) Integer col1,
            @RequestParam(value = "row2", required = false) Integer row2,
            @RequestParam(value = "col2", required = false) Integer col2,
            @RequestParam(value = "action", required = false) String action,
            @RequestParam(value = "comment", required = false) String comment,
            @RequestParam(value = "rating", required = false) Integer rating,
            Model model) {

        String playerName = getPlayerName();

        if ("new".equals(action) || board == null) {
            startNewGame();
        }

        if (row1 != null && col1 != null && row2 != null && col2 != null && !gameOver) {
            processMove(row1 - 1, col1 - 1, row2 - 1, col2 - 1);
        }

        if (gameOver && !scoreSaved && isLoggedIn()) {
            saveScore(playerName);
            scoreSaved = true;
        }

        if (comment != null && !comment.isBlank() && isLoggedIn()) {
            try {
                commentService.addComment(new Comment(playerName, GAME_NAME, comment.trim(), new Date()));
                message = "Komentar bol pridany!";
            } catch (Exception e) {
                message = "Chyba pri ukladani komentara.";
            }
        }

        if (rating != null && rating >= 1 && rating <= 5 && isLoggedIn()) {
            try {
                ratingService.setRating(GAME_NAME, playerName, rating);
                message = "Hodnotenie bolo ulozene!";
            } catch (Exception e) {
                message = "Chyba pri ukladani hodnotenia.";
            }
        }

        model.addAttribute("htmlBoard", buildHtmlBoard());
        model.addAttribute("score", score);
        model.addAttribute("combo", combo);
        model.addAttribute("message", message);
        model.addAttribute("gameOver", gameOver);
        model.addAttribute("gameStarted", gameStarted);
        model.addAttribute("timeLeft", timeLeft);
        model.addAttribute("playerName", playerName);
        model.addAttribute("loggedIn", isLoggedIn());

        try {
            model.addAttribute("topScores", scoreService.getTopScores(GAME_NAME));
        } catch (Exception e) {
            model.addAttribute("topScores", List.of());
        }

        try {
            model.addAttribute("comments", commentService.getComments(GAME_NAME));
        } catch (Exception e) {
            model.addAttribute("comments", List.of());
        }

        try {
            model.addAttribute("avgRating", ratingService.getAverageRating(GAME_NAME));
        } catch (Exception e) {
            model.addAttribute("avgRating", 0);
        }

        if (isLoggedIn()) {
            try {
                model.addAttribute("myRating", ratingService.getRating(GAME_NAME, playerName));
            } catch (Exception e) {
                model.addAttribute("myRating", 0);
            }
        } else {
            model.addAttribute("myRating", 0);
        }

        return "bejeweled";
    }

    @RequestMapping("/move")
    @ResponseBody
    public Map<String, Object> ajaxMove(
            @RequestParam int row1,
            @RequestParam int col1,
            @RequestParam int row2,
            @RequestParam int col2) {

        Map<String, Object> result = new HashMap<>();

        if (board == null || gameOver) {
            result.put("error", "Hra nie je spustena.");
            return result;
        }

        processMove(row1 - 1, col1 - 1, row2 - 1, col2 - 1);

        if (gameOver && !scoreSaved && isLoggedIn()) {
            saveScore(getPlayerName());
            scoreSaved = true;
        }

        result.put("board", buildHtmlBoard());
        result.put("score", score);
        result.put("combo", combo);
        result.put("message", message);
        result.put("gameOver", gameOver);
        result.put("timeLeft", timeLeft);
        return result;
    }

    @RequestMapping("/new")
    @ResponseBody
    public Map<String, Object> ajaxNewGame() {
        startNewGame();
        Map<String, Object> result = new HashMap<>();
        result.put("board", buildHtmlBoard());
        result.put("score", score);
        result.put("combo", combo);
        result.put("message", message);
        result.put("gameOver", gameOver);
        result.put("gameStarted", gameStarted);
        result.put("timeLeft", timeLeft);
        return result;
    }

    @RequestMapping("/timer")
    @ResponseBody
    public Map<String, Object> ajaxTimer(
            @RequestParam int elapsed) {
        Map<String, Object> result = new HashMap<>();
        if (!gameStarted || gameOver) {
            result.put("timeLeft", timeLeft);
            result.put("gameOver", gameOver);
            return result;
        }
        timeLeft = Math.max(0, GAME_DURATION - elapsed);
        if (timeLeft == 0 && !gameOver) {
            gameOver = true;
            if (!scoreSaved && isLoggedIn()) {
                saveScore(getPlayerName());
                scoreSaved = true;
            }
        }
        result.put("timeLeft", timeLeft);
        result.put("gameOver", gameOver);
        result.put("score", score);
        result.put("message", timeLeft == 0 ? "Čas vypršal! Finálne skóre: " + score : message);
        return result;
    }

    @RequestMapping("/hint")
    @ResponseBody
    public Map<String, Object> ajaxHint() {
        Map<String, Object> result = new HashMap<>();
        if (board == null || gameOver) {
            result.put("error", "Hra nie je spustena.");
            return result;
        }
        int[] hint = board.findHint();
        if (hint == null) {
            result.put("error", "Ziadny tah nenajdeny.");
            return result;
        }
        result.put("row1", hint[0] + 1);
        result.put("col1", hint[1] + 1);
        result.put("row2", hint[2] + 1);
        result.put("col2", hint[3] + 1);
        return result;
    }

    private void startNewGame() {
        board = new Board();
        board.initialize();
        score = 0;
        combo = 0;
        message = "Hra zacala! Zamena dvoch susednych kamenov.";
        gameOver = false;
        gameStarted = true;
        scoreSaved = false;
        timeLeft = GAME_DURATION;
    }

    private void processMove(int row1, int col1, int row2, int col2) {
        Position first = new Position(row1, col1);
        Position second = new Position(row2, col2);

        if (!board.isInside(first) || !board.isInside(second)) {
            message = "Neplatny tah! Suradnice su mimo hracej plochy.";
            return;
        }

        if (!board.areAdjacent(first, second)) {
            message = "Neplatny tah! Policka musia byt susedne.";
            return;
        }

        board.swap(first, second);
        Set<Position> matches = board.findMatches();

        if (matches.isEmpty()) {
            board.swap(first, second);
            message = "Neplatny tah! Nevznikla ziadna zhoda.";
            return;
        }

        combo = 0;
        int turnPoints = 0;
        while (!matches.isEmpty()) {
            combo++;
            int earned = matches.size() * POINTS_PER_GEM * combo;
            score += earned;
            turnPoints += earned;

            board.removeMatches(matches);
            board.collapseColumns();
            board.fillEmptyCells();
            matches = board.findMatches();
        }

        message = "Platny tah! Combo x" + combo + " | Ziskane body: " + turnPoints;

        if (!board.hasPossibleMoves()) {
            gameOver = true;
            message = "Game Over! Nie su ziadne mozne tahy. Finalne skore: " + score;
        }
    }

    private void saveScore(String playerName) {
        try {
            scoreService.addScore(new Score(playerName, GAME_NAME, score, new Date()));
        } catch (Exception ignored) {}
    }

    private boolean isLoggedIn() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal());
    }

    private String getPlayerName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()
                && !"anonymousUser".equals(auth.getPrincipal())) {
            return auth.getName();
        }
        return "Anonymous";
    }

    private String buildHtmlBoard() {
        if (board == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("<table class='bejeweled-board'>");

        for (int row = 0; row < Board.ROWS; row++) {
            sb.append("<tr>");
            for (int col = 0; col < Board.COLUMNS; col++) {
                GemType gem = board.getGemAt(row, col);
                String gemClass = gem != null ? "gem gem-" + gem.name().toLowerCase() : "gem gem-empty";
                String gemChar = gem != null ? gemSymbol(gem) : "";
                String gemName = gem != null ? gemName(gem) : "";

                // Links for swapping: click first selects, second triggers swap via URL
                // We use a simple approach: each cell is a link with its coordinates
                sb.append("<td class='").append(gemClass).append("'>");
                sb.append("<a href='/bejeweled?action=swap&row1=").append(row + 1)
                        .append("&col1=").append(col + 1)
                        .append("&row2=").append(row + 1)
                        .append("&col2=").append(col + 1)
                        .append("' data-row='").append(row + 1)
                        .append("' data-col='").append(col + 1)
                        .append("' title='").append(gemName)
                        .append("' onclick='return selectGem(this)'>");
                sb.append("<span>").append(gemChar).append("</span>");
                sb.append("</a>");
                sb.append("</td>");
            }
            sb.append("</tr>");
        }
        sb.append("</table>");
        return sb.toString();
    }

    private String gemSymbol(GemType gem) {
        return switch (gem) {
            case A -> "💎";
            case B -> "🟢";
            case C -> "🔵";
            case D -> "🟡";
            case E -> "🟣";
            case F -> "🔴";
        };
    }

    private String gemName(GemType gem) {
        return switch (gem) {
            case A -> "Diamant";
            case B -> "Smaragd";
            case C -> "Safir";
            case D -> "Topaz";
            case E -> "Ametyst";
            case F -> "Rubin";
        };
    }
}
