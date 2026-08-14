import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;

/**
 * LUDO - GRAPHICAL VERSION (Java Swing)
 * -------------------------------------
 */
public class LudoGUI {
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--selftest")) {
            SelfTest.run(200);
            return;
        }
        SwingUtilities.invokeLater(() -> new GameWindow().setVisible(true));
    }
}

/* ============================================================
 * MODEL
 * ============================================================ */

class Dice {
    private final Random random = new Random();
    private int lastValue;
    public int roll() { lastValue = random.nextInt(6) + 1; return lastValue; }
    public int getLastValue() { return lastValue; }
}

class Token {
    public static final int IN_YARD = -1;
    public static final int LAST_RING_STEP = 50;
    public static final int HOME_STEP = 56;

    private final int id;
    private final Player owner;
    private int steps = IN_YARD;

    public Token(int id, Player owner) { this.id = id; this.owner = owner; }

    public int getId() { return id; }
    public Player getOwner() { return owner; }
    public int getSteps() { return steps; }
    public void setSteps(int steps) { this.steps = steps; }

    public boolean isInYard() { return steps == IN_YARD; }
    public boolean isHome() { return steps == HOME_STEP; }
    public boolean isOnRing() { return steps >= 0 && steps <= LAST_RING_STEP; }
    public boolean isInColumn() { return steps > LAST_RING_STEP && steps < HOME_STEP; }

    public int ringIndex() {
        if (!isOnRing()) return -1;
        return (owner.getStartIndex() + steps) % BoardModel.TRACK_SIZE;
    }

    public void sendToYard() { steps = IN_YARD; }
    public String label() { return "" + owner.getSymbol() + id; }
}

class Player {
    private final String name;
    private final char symbol;
    private final int startIndex;
    private final int quadrant;        // 0 = top-left, 1 = top-right, 2 = bottom-right, 3 = bottom-left
    private final Color colour;
    private final boolean computer;
    private final List<Token> tokens = new ArrayList<>();
    private final Deque<Token> yard = new ArrayDeque<>();      // STACK

    public Player(String name, char symbol, int startIndex, int quadrant,
                  Color colour, boolean computer) {
        this.name = name;
        this.symbol = symbol;
        this.startIndex = startIndex;
        this.quadrant = quadrant;
        this.colour = colour;
        this.computer = computer;
        for (int i = 1; i <= 4; i++) {
            Token t = new Token(i, this);
            tokens.add(t);
            yard.push(t);
        }
    }

    public String getName() { return name; }
    public char getSymbol() { return symbol; }
    public int getStartIndex() { return startIndex; }
    public int getQuadrant() { return quadrant; }
    public Color getColour() { return colour; }
    public boolean isComputer() { return computer; }
    public List<Token> getTokens() { return tokens; }

    public boolean hasTokensInYard() { return !yard.isEmpty(); }
    public int yardCount() { return yard.size(); }
    public List<Token> yardTokens() { return new ArrayList<>(yard); }

    public Token releaseFromYard() { Token t = yard.pop(); t.setSteps(0); return t; }
    public void returnToYard(Token t) { t.sendToYard(); yard.push(t); }

    public int homeCount() {
        int n = 0;
        for (Token t : tokens) if (t.isHome()) n++;
        return n;
    }
    public boolean hasWon() { return homeCount() == 4; }
}

class Move {
    private final Token token;          // null means "release a token from the yard"
    private final int toSteps;
    private final String description;

    public Move(Token token, int toSteps, String description) {
        this.token = token;
        this.toSteps = toSteps;
        this.description = description;
    }
    public Token getToken() { return token; }
    public int getToSteps() { return toSteps; }
    public String getDescription() { return description; }
}

/** The shared 52-square ring, plus the geometry that maps it onto a 15x15 grid. */
class BoardModel {
    public static final int TRACK_SIZE = 52;
    public static final int GRID = 15;

    public static final int[] START_INDEXES = {0, 13, 26, 39};

    private static final Set<Integer> SAFE_SQUARES =
            new HashSet<>(Arrays.asList(0, 8, 13, 21, 26, 34, 39, 47));

    /** ring index -> {row, col} on the 15x15 grid. Built once, in play order. */
    public static final int[][] RING_CELLS = buildRing();

    private static int[][] buildRing() {
        List<int[]> path = new ArrayList<>();
        for (int c = 1; c <= 5; c++) path.add(new int[]{6, c});      //  0- 4
        for (int r = 5; r >= 0; r--) path.add(new int[]{r, 6});      //  5-10
        path.add(new int[]{0, 7});                                   // 11
        for (int r = 0; r <= 5; r++) path.add(new int[]{r, 8});      // 12-17
        for (int c = 9; c <= 14; c++) path.add(new int[]{6, c});     // 18-23
        path.add(new int[]{7, 14});                                  // 24
        for (int c = 14; c >= 9; c--) path.add(new int[]{8, c});     // 25-30
        for (int r = 9; r <= 14; r++) path.add(new int[]{r, 8});     // 31-36
        path.add(new int[]{14, 7});                                  // 37
        for (int r = 14; r >= 9; r--) path.add(new int[]{r, 6});     // 38-43
        for (int c = 5; c >= 0; c--) path.add(new int[]{8, c});      // 44-49
        path.add(new int[]{7, 0});                                   // 50
        path.add(new int[]{6, 0});                                   // 51
        return path.toArray(new int[0][]);
    }

    /** Home column cell for a player at a given step (51..55). */
    public static int[] columnCell(Player p, int steps) {
        int n = steps - 50;                       // 1..5
        switch (p.getStartIndex()) {
            case 0:  return new int[]{7, n};              // red   - row 7 heading right
            case 13: return new int[]{n, 7};              // green - col 7 heading down
            case 26: return new int[]{7, 14 - n};         // yellow- row 7 heading left
            default: return new int[]{14 - n, 7};         // blue  - col 7 heading up
        }
    }

    public static boolean isSafe(int ringIndex) { return SAFE_SQUARES.contains(ringIndex); }

    public static boolean isStartSquare(int ringIndex) {
        for (int s : START_INDEXES) if (s == ringIndex) return true;
        return false;
    }

    /** HASH MAP of ring square -> tokens standing on it, rebuilt on demand. */
    public static Map<Integer, List<Token>> occupancy(List<Player> players) {
        Map<Integer, List<Token>> map = new HashMap<>();
        for (Player p : players)
            for (Token t : p.getTokens())
                if (t.isOnRing())
                    map.computeIfAbsent(t.ringIndex(), k -> new ArrayList<>()).add(t);
        return map;
    }

    public static List<Token> tokensAt(List<Player> players, int ringIndex) {
        return occupancy(players).getOrDefault(ringIndex, new ArrayList<>());
    }
}

/** All the rules, with no reference to Swing or to System.out. */
class GameModel {
    private final List<Player> players;
    private final Deque<Player> turnQueue = new ArrayDeque<>();     // CIRCULAR QUEUE
    private final Dice dice = new Dice();
    private Player current;
    private int sixesInARow = 0;

    public GameModel(List<Player> players) {
        this.players = players;
        for (Player p : players) turnQueue.offer(p);
        current = turnQueue.poll();
    }

    public List<Player> getPlayers() { return players; }
    public Player getCurrent() { return current; }
    public Dice getDice() { return dice; }
    public int getSixesInARow() { return sixesInARow; }

    public int roll() {
        int v = dice.roll();
        if (v == 6) sixesInARow++; else sixesInARow = 0;
        return v;
    }

    /** ARRAY LIST of every legal move for the current player and roll. */
    public List<Move> generateMoves(int roll) {
        List<Move> moves = new ArrayList<>();

        if (roll == 6 && current.hasTokensInYard())
            moves.add(new Move(null, 0, "release a token from the yard"));

        for (Token t : current.getTokens()) {
            if (t.isInYard() || t.isHome()) continue;
            int target = t.getSteps() + roll;
            if (target > Token.HOME_STEP) continue;              // exact roll needed

            String note;
            if (target == Token.HOME_STEP) {
                note = t.label() + " goes HOME";
            } else if (target > Token.LAST_RING_STEP) {
                note = t.label() + " enters the home column";
            } else {
                int square = (current.getStartIndex() + target) % BoardModel.TRACK_SIZE;
                note = t.label() + " to square " + square;
                if (!BoardModel.isSafe(square))
                    for (Token other : BoardModel.tokensAt(players, square))
                        if (other.getOwner() != current) { note += " and CAPTURES " + other.label(); break; }
            }
            moves.add(new Move(t, target, note));
        }
        return moves;
    }

    /** Applies a move and returns a short report of what happened. */
    public String applyMove(Move move) {
        StringBuilder report = new StringBuilder();
        Token token = move.getToken();

        if (token == null) {
            token = current.releaseFromYard();
            report.append(token.label()).append(" enters at square ").append(token.ringIndex());
        } else {
            token.setSteps(move.getToSteps());
            report.append(move.getDescription());
        }

        if (token.isOnRing()) {
            int square = token.ringIndex();
            if (!BoardModel.isSafe(square))
                for (Token other : BoardModel.tokensAt(players, square))
                    if (other.getOwner() != current) {
                        other.getOwner().returnToYard(other);
                        report.append(" | ").append(other.label()).append(" sent back to the yard");
                    }
        }
        return report.toString();
    }

    /** True if the same player rolls again. */
    public boolean earnsExtraRoll() {
        return dice.getLastValue() == 6 && sixesInARow < 3;
    }

    public void endTurn() {
        sixesInARow = 0;
        if (!current.hasWon()) turnQueue.offer(current);
        current = turnQueue.poll();
    }

    public Player winner() {
        for (Player p : players) if (p.hasWon()) return p;
        return null;
    }

    /** Greedy one-move-ahead choice used by computer players. */
    public Move bestMove(List<Move> moves) {
        Move best = moves.get(0);
        int bestScore = Integer.MIN_VALUE;
        for (Move m : moves) {
            String d = m.getDescription();
            int score;
            if (d.contains("CAPTURES")) score = 100;
            else if (d.contains("HOME")) score = 80;
            else if (d.contains("yard")) score = 60;
            else if (d.contains("home column")) score = 40;
            else score = m.getToSteps();
            if (score > bestScore) { bestScore = score; best = m; }
        }
        return best;
    }
}

/* ============================================================
 * VIEW - the board drawing surface
 * ============================================================ */
class BoardPanel extends JPanel {
    private static final int CELL = 42;
    private static final int SIZE = BoardModel.GRID * CELL;

    private final GameModel model;
    private List<Move> selectable = new ArrayList<>();
    private final Map<Move, Rectangle> hitBoxes = new LinkedHashMap<>();

    public BoardPanel(GameModel model) {
        this.model = model;
        setPreferredSize(new Dimension(SIZE + 1, SIZE + 1));
        setBackground(new Color(245, 243, 236));
    }

    public void setSelectable(List<Move> moves) {
        this.selectable = moves;
        repaint();
    }

    public void clearSelectable() {
        this.selectable = new ArrayList<>();
        repaint();
    }

    /** Returns the move whose token was clicked, or null. */
    public Move moveAt(Point p) {
        for (Map.Entry<Move, Rectangle> e : hitBoxes.entrySet())
            if (e.getValue().contains(p)) return e.getKey();
        return null;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        hitBoxes.clear();

        drawYards(g);
        drawRing(g);
        drawHomeColumns(g);
        drawCentre(g);
        drawTokens(g);
    }

    private Rectangle cellRect(int row, int col) {
        return new Rectangle(col * CELL, row * CELL, CELL, CELL);
    }

    private int[] quadrantOrigin(int quadrant) {
        switch (quadrant) {
            case 0:  return new int[]{0, 0};
            case 1:  return new int[]{0, 9};
            case 2:  return new int[]{9, 9};
            default: return new int[]{9, 0};
        }
    }

    private void drawYards(Graphics2D g) {
        for (Player p : model.getPlayers()) {
            int[] o = quadrantOrigin(p.getQuadrant());
            int x = o[1] * CELL, y = o[0] * CELL, s = 6 * CELL;
            g.setColor(p.getColour());
            g.fillRoundRect(x + 4, y + 4, s - 8, s - 8, 18, 18);
            g.setColor(Color.WHITE);
            g.fillRoundRect(x + 22, y + 22, s - 44, s - 44, 14, 14);
            g.setColor(new Color(0, 0, 0, 60));
            g.drawRoundRect(x + 4, y + 4, s - 8, s - 8, 18, 18);
        }
    }

    private void drawRing(Graphics2D g) {
        for (int i = 0; i < BoardModel.TRACK_SIZE; i++) {
            int[] rc = BoardModel.RING_CELLS[i];
            Rectangle r = cellRect(rc[0], rc[1]);

            Color fill = Color.WHITE;
            for (Player p : model.getPlayers())
                if (p.getStartIndex() == i) fill = p.getColour();

            g.setColor(fill);
            g.fill(r);

            if (BoardModel.isSafe(i) && !BoardModel.isStartSquare(i)) {
                g.setColor(new Color(210, 210, 210));
                g.fill(r);
                g.setColor(new Color(120, 120, 120));
                drawStar(g, r);
            }
            g.setColor(new Color(90, 90, 90));
            g.draw(r);
        }
    }

    private void drawStar(Graphics2D g, Rectangle r) {
        int cx = r.x + r.width / 2, cy = r.y + r.height / 2, rad = r.width / 3;
        int[] xs = new int[10], ys = new int[10];
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 2 + i * Math.PI / 5;
            int rr = (i % 2 == 0) ? rad : rad / 2;
            xs[i] = cx + (int) (rr * Math.cos(ang));
            ys[i] = cy - (int) (rr * Math.sin(ang));
        }
        g.fillPolygon(xs, ys, 10);
    }

    private void drawHomeColumns(Graphics2D g) {
        for (Player p : model.getPlayers())
            for (int step = 51; step <= 55; step++) {
                int[] rc = BoardModel.columnCell(p, step);
                Rectangle r = cellRect(rc[0], rc[1]);
                g.setColor(lighten(p.getColour()));
                g.fill(r);
                g.setColor(new Color(90, 90, 90));
                g.draw(r);
            }
    }

    private void drawCentre(Graphics2D g) {
        Rectangle c = new Rectangle(6 * CELL, 6 * CELL, 3 * CELL, 3 * CELL);
        g.setColor(new Color(250, 250, 250));
        g.fill(c);
        g.setColor(new Color(90, 90, 90));
        g.draw(c);

        int cx = c.x + c.width / 2, cy = c.y + c.height / 2;
        for (Player p : model.getPlayers()) {
            int[] xs, ys;
            switch (p.getQuadrant()) {
                case 0:  xs = new int[]{c.x, c.x, cx};                       // left wedge
                         ys = new int[]{c.y, c.y + c.height, cy}; break;
                case 1:  xs = new int[]{c.x, c.x + c.width, cx};             // top wedge
                         ys = new int[]{c.y, c.y, cy}; break;
                case 2:  xs = new int[]{c.x + c.width, c.x + c.width, cx};   // right wedge
                         ys = new int[]{c.y, c.y + c.height, cy}; break;
                default: xs = new int[]{c.x, c.x + c.width, cx};             // bottom wedge
                         ys = new int[]{c.y + c.height, c.y + c.height, cy};
            }
            g.setColor(p.getColour());
            g.fillPolygon(xs, ys, 3);
        }

        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 13));
        String s = "HOME";
        g.drawString(s, cx - g.getFontMetrics().stringWidth(s) / 2, cy + 5);
    }

    private void drawTokens(Graphics2D g) {
        Map<Token, Move> movable = new HashMap<>();
        for (Move m : selectable) if (m.getToken() != null) movable.put(m.getToken(), m);

        Move release = null;
        for (Move m : selectable) if (m.getToken() == null) release = m;

        for (Player p : model.getPlayers()) {
            // tokens waiting in the yard
            int[] o = quadrantOrigin(p.getQuadrant());
            List<Token> inYard = p.yardTokens();
            for (int i = 0; i < inYard.size(); i++) {
                double rr = o[0] + (i / 2 == 0 ? 1.5 : 3.5);
                double cc = o[1] + (i % 2 == 0 ? 1.5 : 3.5);
                Rectangle box = drawToken(g, inYard.get(i), rr, cc, 0);
                if (release != null && p == model.getCurrent() && i == inYard.size() - 1) {
                    highlight(g, box);
                    hitBoxes.put(release, box);
                }
            }

            // tokens on the ring and in the home column
            Map<Integer, List<Token>> occ = BoardModel.occupancy(model.getPlayers());
            for (Token t : p.getTokens()) {
                double rr, cc;
                int offset = 0;
                if (t.isOnRing()) {
                    int[] rc = BoardModel.RING_CELLS[t.ringIndex()];
                    rr = rc[0]; cc = rc[1];
                    List<Token> here = occ.get(t.ringIndex());
                    if (here != null && here.size() > 1) offset = here.indexOf(t) * 7 - 5;
                } else if (t.isInColumn()) {
                    int[] rc = BoardModel.columnCell(p, t.getSteps());
                    rr = rc[0]; cc = rc[1];
                } else {
                    continue;   // yard already drawn, home drawn below
                }
                Rectangle box = drawToken(g, t, rr, cc, offset);
                if (movable.containsKey(t)) {
                    highlight(g, box);
                    hitBoxes.put(movable.get(t), box);
                }
            }

            // finished tokens sit in the centre wedge
            int done = p.homeCount();
            for (int i = 0; i < done; i++) {
                double rr = 7 + (p.getQuadrant() == 1 ? -0.35 : p.getQuadrant() == 3 ? 0.35 : 0);
                double cc = 7 + (p.getQuadrant() == 0 ? -0.35 : p.getQuadrant() == 2 ? 0.35 : 0);
                drawSmallDot(g, p.getColour(), rr, cc, i);
            }
        }
    }

    private Rectangle drawToken(Graphics2D g, Token t, double row, double col, int offset) {
        int d = (int) (CELL * 0.72);
        int x = (int) (col * CELL + (CELL - d) / 2.0) + offset;
        int y = (int) (row * CELL + (CELL - d) / 2.0) + offset;

        g.setColor(new Color(0, 0, 0, 45));
        g.fillOval(x + 2, y + 3, d, d);
        g.setColor(t.getOwner().getColour());
        g.fillOval(x, y, d, d);
        g.setColor(Color.DARK_GRAY);
        g.drawOval(x, y, d, d);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 12));
        String s = String.valueOf(t.getId());
        g.drawString(s, x + d / 2 - g.getFontMetrics().stringWidth(s) / 2, y + d / 2 + 4);

        return new Rectangle(x, y, d, d);
    }

    private void drawSmallDot(Graphics2D g, Color c, double row, double col, int i) {
        int d = 10;
        int x = (int) (col * CELL) + (i % 2) * 12 - 6;
        int y = (int) (row * CELL) + (i / 2) * 12 - 6;
        g.setColor(c);
        g.fillOval(x, y, d, d);
        g.setColor(Color.WHITE);
        g.drawOval(x, y, d, d);
    }

    private void highlight(Graphics2D g, Rectangle box) {
        g.setStroke(new BasicStroke(3f));
        g.setColor(new Color(20, 20, 20));
        g.drawOval(box.x - 4, box.y - 4, box.width + 8, box.height + 8);
        g.setColor(new Color(255, 235, 59));
        g.drawOval(box.x - 6, box.y - 6, box.width + 12, box.height + 12);
        g.setStroke(new BasicStroke(1f));
    }

    private static Color lighten(Color c) {
        return new Color(Math.min(255, c.getRed() + 70),
                         Math.min(255, c.getGreen() + 70),
                         Math.min(255, c.getBlue() + 70));
    }
}

/* ============================================================
 * CONTROLLER - the window, the buttons and the turn flow
 * ============================================================ */
class GameWindow extends JFrame {
    private final GameModel model;
    private final BoardPanel boardPanel;
    private final JTextArea log = new JTextArea();
    private final JLabel turnLabel = new JLabel();
    private final JLabel diceLabel = new JLabel("-", SwingConstants.CENTER);
    private final JButton rollButton = new JButton("Roll Dice");
    private final JPanel scorePanel = new JPanel();

    private boolean gameOver = false;

    public GameWindow() {
        super("Ludo - Systems Analysis and Design demo");
        model = new GameModel(askForPlayers());
        boardPanel = new BoardPanel(model);

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        ((JComponent) getContentPane()).setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(boardPanel, BorderLayout.CENTER);
        add(buildSidePanel(), BorderLayout.EAST);

        boardPanel.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { handleBoardClick(e.getPoint()); }
        });
        rollButton.addActionListener(e -> doRoll());

        pack();
        setLocationRelativeTo(null);
        write("Game started. " + model.getCurrent().getName() + " goes first.");
        beginTurn();
    }

    /* ---------- setup ---------- */

    private List<Player> askForPlayers() {
        String[] options = {"1 Human vs 3 Computers", "2 Humans", "4 Humans", "4 Computers (auto demo)"};
        int choice = JOptionPane.showOptionDialog(null,
                "Choose a game setup", "New Ludo Game",
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);
        if (choice < 0) choice = 0;

        String[] names   = {"Red", "Green", "Yellow", "Blue"};
        char[] symbols   = {'R', 'G', 'Y', 'B'};
        Color[] colours  = {new Color(211, 47, 47), new Color(56, 142, 60),
                            new Color(230, 175, 20), new Color(25, 118, 210)};

        int count;
        boolean[] cpu;
        switch (choice) {
            case 1:  count = 2; cpu = new boolean[]{false, false}; break;
            case 2:  count = 4; cpu = new boolean[]{false, false, false, false}; break;
            case 3:  count = 4; cpu = new boolean[]{true, true, true, true}; break;
            default: count = 4; cpu = new boolean[]{false, true, true, true};
        }

        List<Player> players = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String name = names[i] + (cpu[i] ? " (CPU)" : "");
            players.add(new Player(name, symbols[i], BoardModel.START_INDEXES[i], i, colours[i], cpu[i]));
        }
        return players;
    }

    private JPanel buildSidePanel() {
        JPanel side = new JPanel();
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setPreferredSize(new Dimension(260, 0));

        turnLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        turnLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        diceLabel.setFont(new Font("SansSerif", Font.BOLD, 40));
        diceLabel.setOpaque(true);
        diceLabel.setBackground(Color.WHITE);
        diceLabel.setBorder(BorderFactory.createLineBorder(Color.GRAY));
        diceLabel.setMaximumSize(new Dimension(240, 80));
        diceLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        rollButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        rollButton.setMaximumSize(new Dimension(240, 40));
        rollButton.setAlignmentX(Component.LEFT_ALIGNMENT);

        scorePanel.setLayout(new BoxLayout(scorePanel, BoxLayout.Y_AXIS));
        scorePanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        scorePanel.setBorder(BorderFactory.createTitledBorder("Progress"));

        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setFont(new Font("Monospaced", Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(log);
        scroll.setBorder(BorderFactory.createTitledBorder("Game log"));
        scroll.setAlignmentX(Component.LEFT_ALIGNMENT);

        side.add(turnLabel);
        side.add(Box.createVerticalStrut(8));
        side.add(diceLabel);
        side.add(Box.createVerticalStrut(8));
        side.add(rollButton);
        side.add(Box.createVerticalStrut(10));
        side.add(scorePanel);
        side.add(Box.createVerticalStrut(10));
        side.add(scroll);
        return side;
    }

    /* ---------- turn flow ---------- */

    private void beginTurn() {
        if (gameOver) return;
        Player p = model.getCurrent();
        turnLabel.setText(p.getName() + "'s turn");
        turnLabel.setForeground(p.getColour());
        refreshScores();

        if (p.isComputer()) {
            rollButton.setEnabled(false);
            delay(700, this::doRoll);
        } else {
            rollButton.setEnabled(true);
        }
    }

    private void doRoll() {
        if (gameOver) return;
        rollButton.setEnabled(false);

        int value = model.roll();
        diceLabel.setText(String.valueOf(value));
        write(model.getCurrent().getName() + " rolled " + value);

        List<Move> moves = model.generateMoves(value);

        if (moves.isEmpty()) {
            write("   no legal move - turn passes");
            delay(600, this::finishTurn);
        } else if (moves.size() == 1 || model.getCurrent().isComputer()) {
            Move m = moves.size() == 1 ? moves.get(0) : model.bestMove(moves);
            delay(model.getCurrent().isComputer() ? 600 : 250, () -> apply(m));
        } else {
            boardPanel.setSelectable(moves);
            write("   click a highlighted token to move it");
        }
    }

    private void handleBoardClick(Point point) {
        if (gameOver) return;
        Move m = boardPanel.moveAt(point);
        if (m != null) apply(m);
    }

    private void apply(Move move) {
        boardPanel.clearSelectable();
        write("   " + model.applyMove(move));
        boardPanel.repaint();
        refreshScores();

        Player winner = model.winner();
        if (winner != null) {
            gameOver = true;
            rollButton.setEnabled(false);
            turnLabel.setText(winner.getName() + " wins!");
            write("*** " + winner.getName() + " wins - all four tokens are home ***");
            JOptionPane.showMessageDialog(this, winner.getName() + " wins the game!",
                    "Game over", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        if (model.earnsExtraRoll()) {
            write("   a six earns another roll");
            beginTurn();
        } else {
            delay(400, this::finishTurn);
        }
    }

    private void finishTurn() {
        model.endTurn();
        beginTurn();
    }

    private void refreshScores() {
        scorePanel.removeAll();
        for (Player p : model.getPlayers()) {
            JLabel l = new JLabel(String.format("%-14s yard %d   home %d",
                    p.getName(), p.yardCount(), p.homeCount()));
            l.setFont(new Font("Monospaced", Font.PLAIN, 12));
            l.setForeground(p.getColour());
            scorePanel.add(l);
        }
        scorePanel.revalidate();
        scorePanel.repaint();
    }

    private void write(String text) {
        log.append(text + "\n");
        log.setCaretPosition(log.getDocument().getLength());
    }

    /** Runs an action once after a pause, without freezing the interface. */
    private void delay(int ms, Runnable action) {
        javax.swing.Timer t = new javax.swing.Timer(ms, e -> action.run());
        t.setRepeats(false);
        t.start();
    }
}

/* ============================================================
 * SELF TEST - proves the rules terminate correctly, no window needed
 * ============================================================ */
class SelfTest {
    public static void run(int games) {
        int[] wins = new int[4];
        long totalTurns = 0;

        for (int g = 0; g < games; g++) {
            List<Player> players = new ArrayList<>();
            String[] names = {"Red", "Green", "Yellow", "Blue"};
            char[] syms = {'R', 'G', 'Y', 'B'};
            for (int i = 0; i < 4; i++)
                players.add(new Player(names[i], syms[i], BoardModel.START_INDEXES[i],
                        i, Color.BLACK, true));

            GameModel m = new GameModel(players);
            int turns = 0;
            while (m.winner() == null && turns < 200000) {
                turns++;
                int v = m.roll();
                List<Move> moves = m.generateMoves(v);
                if (!moves.isEmpty()) m.applyMove(m.bestMove(moves));
                if (m.winner() != null) break;
                if (!m.earnsExtraRoll()) m.endTurn();
            }
            totalTurns += turns;
            Player w = m.winner();
            if (w == null) { System.out.println("FAIL: game " + g + " did not finish"); return; }
            for (int i = 0; i < 4; i++) if (players.get(i) == w) wins[i]++;
        }

        System.out.println("Self test: " + games + " games completed, all finished with a winner.");
        System.out.println("Average rolls per game: " + (totalTurns / games));
        System.out.println("Wins by seat R/G/Y/B: " + Arrays.toString(wins));
        System.out.println("Ring path cells: " + BoardModel.RING_CELLS.length + " (expected 52)");
    }
}
