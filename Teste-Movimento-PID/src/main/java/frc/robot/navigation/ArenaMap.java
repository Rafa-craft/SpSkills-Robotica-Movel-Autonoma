package frc.robot.navigation;

/**
 * Mapa de ocupacao da pista para navegacao com A*.
 *
 * Referencial adotado: origem (0,0) no canto inferior esquerdo da area interna;
 * X cresce ao longo dos 4,00 m e Y ao longo dos 2,00 m.
 *
 * O mapa distingue:
 *  - parede fixa: nunca e apagada por uma leitura do LiDAR;
 *  - ocupado: leituras repetidas indicam obstaculo;
 *  - livre: raios do LiDAR atravessaram a celula;
 *  - desconhecido: ainda nao existe evidencia suficiente.
 *
 * Para o planejador A*, celulas desconhecidas devem ser tratadas como bloqueadas.
 */
public class ArenaMap {

    // Dimensoes internas indicadas no desenho da pista (nao as dimensoes externas).
    public static final double FIELD_LENGTH_METERS = 4.000;
    public static final double FIELD_WIDTH_METERS = 2.000;

    // Grade de 25 mm: 160 colunas x 80 linhas.
    public static final double GRID_RESOLUTION_METERS = 0.025;

    private static final int UNKNOWN = -1;
    private static final int FREE = 0;
    private static final int OCCUPIED = 1;

    // Evidencia probabilistica simples. Valores negativos indicam livre;
    // valores positivos indicam ocupado.
    private static final int EVIDENCE_MIN = -5;
    private static final int EVIDENCE_MAX = 5;
    private static final int FREE_THRESHOLD = -2;
    private static final int OCCUPIED_THRESHOLD = 2;

    private final int columns;
    private final int rows;
    private final int[][] evidence;
    private final boolean[][] fixedWall;

    public ArenaMap() {
        columns = (int) Math.ceil(FIELD_LENGTH_METERS / GRID_RESOLUTION_METERS);
        rows = (int) Math.ceil(FIELD_WIDTH_METERS / GRID_RESOLUTION_METERS);
        evidence = new int[columns][rows];
        fixedWall = new boolean[columns][rows];

        // As quatro bordas da area interna sao paredes permanentes.
        for (int x = 0; x < columns; x++) {
            fixedWall[x][0] = true;
            fixedWall[x][rows - 1] = true;
        }
        for (int y = 0; y < rows; y++) {
            fixedWall[0][y] = true;
            fixedWall[columns - 1][y] = true;
        }
        initializeFixedWalls();
    }

    /** Geometria nominal da planta A2, em metros, origem interna inferior esquerda.
     * Conferir as cotas na pista antes de habilitar movimento.
     * As cinco paredes sorteaveis NAO sao cadastradas como fixas.
     */
    private void initializeFixedWalls() {
        markFixedWallRectangle(0.641, 1.180, 0.659, 2.000);
        markFixedWallRectangle(1.311, 0.745, 1.329, 1.255);
        markFixedWallRectangle(2.079, 1.180, 2.097, 2.000);
        markFixedWallRectangle(2.877, 0.638, 2.895, 1.449);
        markFixedWallRectangle(2.631, 0.620, 3.141, 0.638);

        // Seis bases de 300 x 300 mm (confirmar altura visivel ao LiDAR).
        markFixedWallRectangle(0.170, 1.700, 0.470, 2.000);
        markFixedWallRectangle(1.779, 1.700, 2.079, 2.000);
        markFixedWallRectangle(3.500, 1.700, 3.800, 2.000);
        markFixedWallRectangle(0.200, 0.000, 0.500, 0.300);
        markFixedWallRectangle(1.779, 0.000, 2.079, 0.300);
        markFixedWallRectangle(3.700, 0.000, 4.000, 0.300);
    }

    /** Marca todas as celulas que intersectam a area fisica do obstaculo. */
    public void markFixedWallRectangle(double minX, double minY,
                                       double maxX, double maxY) {
        final double r = GRID_RESOLUTION_METERS;
        final double eps = 1e-9;
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                if ((x + 1) * r > minX + eps && x * r < maxX - eps
                        && (y + 1) * r > minY + eps && y * r < maxY - eps) {
                    fixedWall[x][y] = true;
                }
            }
        }
    }

    public int getColumns() {
        return columns;
    }

    public int getRows() {
        return rows;
    }

    public double getResolutionMeters() {
        return GRID_RESOLUTION_METERS;
    }

    public boolean isInsideWorld(double xMeters, double yMeters) {
        return xMeters >= 0.0 && xMeters < FIELD_LENGTH_METERS
                && yMeters >= 0.0 && yMeters < FIELD_WIDTH_METERS;
    }

    public int worldToCellX(double xMeters) {
        return (int) Math.floor(xMeters / GRID_RESOLUTION_METERS);
    }

    public int worldToCellY(double yMeters) {
        return (int) Math.floor(yMeters / GRID_RESOLUTION_METERS);
    }

    public double cellCenterX(int cellX) {
        return (cellX + 0.5) * GRID_RESOLUTION_METERS;
    }

    public double cellCenterY(int cellY) {
        return (cellY + 0.5) * GRID_RESOLUTION_METERS;
    }

    /** Marca uma célula observada como livre. Paredes fixas não são removidas. */
    public void markFree(double xMeters, double yMeters) {
        if (!isInsideWorld(xMeters, yMeters)) {
            return;
        }
        int x = worldToCellX(xMeters);
        int y = worldToCellY(yMeters);
        if (!fixedWall[x][y]) {
            evidence[x][y] = clampEvidence(evidence[x][y] - 1);
        }
    }

    /** Marca uma célula como obstáculo detectado. */
    public void markOccupied(double xMeters, double yMeters) {
        if (!isInsideWorld(xMeters, yMeters)) {
            return;
        }
        int x = worldToCellX(xMeters);
        int y = worldToCellY(yMeters);
        if (!fixedWall[x][y]) {
            evidence[x][y] = clampEvidence(evidence[x][y] + 3);
        }
    }

    /**
     * Registra um raio LiDAR em coordenadas do campo.
     * As células atravessadas são marcadas como livres e, se hitObstacle=true,
     * a célula final é marcada como ocupada.
     *
     * start e end devem estar no mesmo referencial do mapa.
     */
    public void markLidarRay(double startX, double startY,
                             double endX, double endY,
                             boolean hitObstacle) {
        if (!isInsideWorld(startX, startY)) {
            return;
        }

        int x0 = worldToCellX(startX);
        int y0 = worldToCellY(startY);
        int x1 = worldToCellX(endX);
        int y1 = worldToCellY(endY);

        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int error = dx - dy;

        int x = x0;
        int y = y0;

        while (true) {
            boolean isEnd = (x == x1 && y == y1);
            boolean inside = isInsideCell(x, y);

            if (!inside) {
                break;
            }

            if (isEnd) {
                if (hitObstacle) {
                    markCellOccupied(x, y);
                } else {
                    markCellFree(x, y);
                }
                break;
            }

            markCellFree(x, y);

            int twiceError = 2 * error;
            if (twiceError > -dy) {
                error -= dy;
                x += sx;
            }
            if (twiceError < dx) {
                error += dx;
                y += sy;
            }
        }
    }

    /** Adiciona uma parede conhecida do desenho da arena como segmento fixo. */
    public void markFixedWallSegment(double x1, double y1,
                                     double x2, double y2) {
        double length = Math.hypot(x2 - x1, y2 - y1);
        int steps = Math.max(1,
                (int) Math.ceil(length / (GRID_RESOLUTION_METERS * 0.5)));

        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            double x = x1 + (x2 - x1) * t;
            double y = y1 + (y2 - y1) * t;
            if (isInsideWorld(x, y)) {
                fixedWall[worldToCellX(x)][worldToCellY(y)] = true;
            }
        }
    }

    /** Retorna UNKNOWN, FREE ou OCCUPIED para uma coordenada em metros. */
    public int getCellState(double xMeters, double yMeters) {
        if (!isInsideWorld(xMeters, yMeters)) {
            return OCCUPIED;
        }
        return getCellState(worldToCellX(xMeters), worldToCellY(yMeters));
    }

    /** Retorna UNKNOWN, FREE ou OCCUPIED para índices de célula. */
    public int getCellState(int cellX, int cellY) {
        if (!isInsideCell(cellX, cellY) || fixedWall[cellX][cellY]) {
            return OCCUPIED;
        }
        if (evidence[cellX][cellY] >= OCCUPIED_THRESHOLD) {
            return OCCUPIED;
        }
        if (evidence[cellX][cellY] <= FREE_THRESHOLD) {
            return FREE;
        }
        return UNKNOWN;
    }

    public boolean isOccupied(int cellX, int cellY) {
        return getCellState(cellX, cellY) == OCCUPIED;
    }

    public boolean isKnownFree(int cellX, int cellY) {
        return getCellState(cellX, cellY) == FREE;
    }

    /**
     * Verifica se o centro do robô pode ocupar uma célula.
     * Todas as células dentro do raio de segurança precisam estar conhecidas
     * como livres. Desconhecido e ocupado são bloqueados.
     */
    public boolean isTraversable(int cellX, int cellY,
                                 double robotClearanceMeters) {
        int radiusCells = (int) Math.ceil(
                robotClearanceMeters / GRID_RESOLUTION_METERS);

        for (int dx = -radiusCells; dx <= radiusCells; dx++) {
            for (int dy = -radiusCells; dy <= radiusCells; dy++) {
                double distance = Math.hypot(dx, dy) * GRID_RESOLUTION_METERS;
                if (distance > robotClearanceMeters + GRID_RESOLUTION_METERS * 0.25) {
                    continue;
                }
                if (!isKnownFree(cellX + dx, cellY + dy)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Quantidade de celulas classificadas como livres. */
    public int countKnownFreeCells() {
        int count = 0;
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                if (getCellState(x, y) == FREE) count++;
            }
        }
        return count;
    }

    /** Quantidade de celulas classificadas como ocupadas. */
    public int countOccupiedCells() {
        int count = 0;
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                if (getCellState(x, y) == OCCUPIED) count++;
            }
        }
        return count;
    }

    /** Quantidade de celulas ainda desconhecidas. */
    public int countUnknownCells() {
        int count = 0;
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                if (getCellState(x, y) == UNKNOWN) count++;
            }
        }
        return count;
    }

    /**
     * Representacao textual do mapa para conferir no SmartDashboard.
     * # = ocupado, . = livre, ? = desconhecido.
     * A primeira linha representa o lado de maior Y da arena.
     */
    public String toAsciiString() {
        StringBuilder result = new StringBuilder();
        for (int y = rows - 1; y >= 0; y--) {
            for (int x = 0; x < columns; x++) {
                int state = getCellState(x, y);
                char symbol = state == OCCUPIED ? '#'
                        : state == FREE ? '.' : '?';
                result.append(symbol);
            }
            if (y > 0) {
                result.append('\n');
            }
        }
        return result.toString();
    }

    /** Limpa somente as evidências do LiDAR; preserva bordas e paredes fixas. */
    public void clearLidarEvidence() {
        for (int x = 0; x < columns; x++) {
            for (int y = 0; y < rows; y++) {
                evidence[x][y] = 0;
            }
        }
    }

    private void markCellFree(int x, int y) {
        if (isInsideCell(x, y) && !fixedWall[x][y]) {
            evidence[x][y] = clampEvidence(evidence[x][y] - 1);
        }
    }

    private void markCellOccupied(int x, int y) {
        if (isInsideCell(x, y) && !fixedWall[x][y]) {
            evidence[x][y] = clampEvidence(evidence[x][y] + 3);
        }
    }

    private boolean isInsideCell(int x, int y) {
        return x >= 0 && x < columns && y >= 0 && y < rows;
    }

    private int clampEvidence(int value) {
        return Math.max(EVIDENCE_MIN, Math.min(EVIDENCE_MAX, value));
    }

    // Constantes úteis para o AStarPathPlanner consultar os estados do mapa.
    public static int unknownState() {
        return UNKNOWN;
    }

    public static int freeState() {
        return FREE;
    }

    public static int occupiedState() {
        return OCCUPIED;
    }
}
