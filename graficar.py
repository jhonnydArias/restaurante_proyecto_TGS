"""Genera las graficas a partir de los CSV de salida/. Uso: python3 graficar.py"""
import csv, os
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

ESC = [("base", "Base (demanda 80)"),
       ("e1_demanda110", "E1: demanda 110"),
       ("e2_objetivo120", "E2: objetivo 120"),
       ("e3_entrega1", "E3: entrega 1 día")]

def leer(n):
    with open(f"salida/{n}.csv") as f:
        r = list(csv.DictReader(f))
    return {k: [float(x[k]) for x in r] for k in r[0]}

datos = {n: leer(n) for n, _ in ESC}
os.makedirs("graficas", exist_ok=True)

def comparativa(var, titulo, ylabel, archivo, linea=None):
    plt.figure(figsize=(8, 4.5))
    for n, lab in ESC:
        plt.plot(datos[n]["t"], datos[n][var], label=lab, lw=2)
    if linea is not None:
        plt.axhline(linea[0], color="gray", ls="--", lw=1, label=linea[1])
    plt.title(titulo); plt.xlabel("Tiempo (días)"); plt.ylabel(ylabel)
    plt.grid(alpha=.3); plt.legend(); plt.tight_layout()
    plt.savefig(f"graficas/{archivo}", dpi=150); plt.close()

comparativa("pedidosPendientes", "Pedidos pendientes (cola) por escenario", "pedidos", "comparativa_cola.png")
comparativa("ingredientesDisponibles", "Inventario de ingredientes por escenario", "porciones equivalentes",
            "comparativa_inventario.png", (240, "Inventario objetivo base (240)"))

for n, lab in ESC:
    d = datos[n]
    fig, ax = plt.subplots(2, 2, figsize=(10, 6), sharex=True)
    for a, (v, t, u) in zip(ax.flat, [
            ("ingredientesDisponibles", "Ingredientes disponibles", "porciones"),
            ("ingredientesEnTransito", "Ingredientes en tránsito", "porciones"),
            ("pedidosPendientes", "Pedidos pendientes", "pedidos"),
            ("pedidosEnPreparacion", "Pedidos en preparación", "pedidos")]):
        a.plot(d["t"], d[v], lw=2); a.set_title(t); a.set_ylabel(u); a.grid(alpha=.3)
    for a in ax[1]: a.set_xlabel("Tiempo (días)")
    fig.suptitle(f"Niveles – {lab}"); fig.tight_layout()
    fig.savefig(f"graficas/niveles_{n}.png", dpi=150); plt.close(fig)
print("Gráficas generadas:", sorted(os.listdir("graficas")))
