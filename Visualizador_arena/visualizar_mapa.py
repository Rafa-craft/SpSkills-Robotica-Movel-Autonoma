
from networktables import NetworkTables
import matplotlib.pyplot as plt
from matplotlib.colors import ListedColormap
from matplotlib.animation import FuncAnimation
import numpy as np

# Substitua pelo IP do seu VMX-pi
NetworkTables.initialize(server="10.5.62.2")

dashboard = NetworkTables.getTable("SmartDashboard")

# Mapa inicialmente desconhecido
ARENA_WIDTH = 4.0
ARENA_HEIGHT = 2.0
grid = np.zeros((40, 80))

# Cinza: desconhecido
# Branco: livre
# Preto: ocupado
colors = ListedColormap([
    "gray",
    "white",
    "black"
])

fig, ax = plt.subplots(figsize=(12, 6))

image = ax.imshow(
    grid,
    cmap=colors,
    vmin=0,
    vmax=2,
    origin="lower",
    extent=[0, ARENA_WIDTH, 0, ARENA_HEIGHT],
    interpolation="nearest"
)

ax.set_title("Mapa da Arena - LiDAR")
ax.set_xlabel("X (metros)")
ax.set_ylabel("Y (metros)")

# Linha da rota calculada
path_line, = ax.plot(
    [], [],
    color="limegreen",
    linewidth=2,
    marker="o",
    markersize=5,
    label="Rota A*"
)

# Posicao do robo
robot_point, = ax.plot(
    [], [],
    "bo",
    markersize=10,
    label="Robo"
)

# Destino
target_point, = ax.plot(
    [], [],
    "r*",
    markersize=12,
    label="Destino"
)

ax.legend(loc="upper right")

def update(frame):

    data = dashboard.getString("ArenaMap/Grid", "")

    if not data:
        return

    values = {
        "?": 0,
        ".": 1,
        "#": 2
    }

    cells = [
        values[c]
        for c in data
        if c in values
    ]

    # Arena 4 x 2 m, celulas quadradas: colunas = 2 * linhas.
    rows = int(round(np.sqrt(len(cells) / 2)))
    cols = 2 * rows
    if rows == 0 or rows * cols != len(cells):
        ax.set_title("Mapa da Arena - grade invalida")
        return

    resolution = ARENA_WIDTH / cols
    new_grid = np.flipud(np.array(cells).reshape(rows, cols))

    image.set_data(new_grid)

    # Receber a rota calculada
    path_x = dashboard.getNumberArray(
        "ArenaMap/PathX", []
    )

    path_y = dashboard.getNumberArray(
        "ArenaMap/PathY", []
    )

    if len(path_x) == len(path_y):
        path_line.set_data(path_x, path_y)

    # Posicao do robo
    robot_x = dashboard.getNumber(
        "ArenaMap/RobotX", 0.320
    )

    robot_y = dashboard.getNumber(
        "ArenaMap/RobotY", 1.450
    )

    robot_point.set_data([robot_x], [robot_y])

    # Posicao do destino
    target_x = dashboard.getNumber(
        "ArenaMap/TargetX", 0.985
    )

    target_y = dashboard.getNumber(
        "ArenaMap/TargetY", 0.310
    )

    target_point.set_data([target_x], [target_y])

    status = dashboard.getString(
        "ArenaMap/PathStatus", "Aguardando"
    )

    ax.set_title(f"Mapa da Arena - {status} | {resolution * 1000:g} mm ({cols} x {rows})")

animation = FuncAnimation(
    fig,
    update,
    interval=200,
    cache_frame_data=False
)

plt.show()
