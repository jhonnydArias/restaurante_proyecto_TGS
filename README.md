# Modelo dinámico: pedidos e inventario de un restaurante (Punto 4.1 – TGS)

Simulación en Java puro (sin frameworks) con integración por **Euler**, Δt configurable.

## Estructura
- `src/restaurant/`
  - `Main.java` – punto de entrada; tiene como atributos la `Configuration` y la simulación del escenario en curso. Su trabajo está dividido en métodos pequeños que se llaman entre sí dentro de la misma clase (`parseArguments`, `run`, `loadScenarios`, `runScenario`, `reportScenario`, `printQueueSummary`, `printInventorySummary`, `validateTimeStep`, ...).
  - `Configuration.java` – parámetros del modelo, recibidos solo por constructor (no lee archivos).
  - `Simulator.java` – ecuaciones del modelo e integración por Euler.
  - `ReadCsv.java` – lee los `.properties` de configuración y escribe los CSV de salida.
  - `View.java` – única clase que imprime en consola (`showMessage(String)`).
- `config/` – un `.properties` por escenario: `base`, `e1_demanda110`, `e2_objetivo120`, `e3_entrega1`.
- `salida/` – serie temporal CSV de cada escenario (4 niveles + 6 flujos por paso), todo en números enteros.
- `graficas/` – gráficas (generadas con `graficar.py`).
- `evidencia/` – registros de consola con marca de tiempo.

## Ejecución
    ./ejecutar.sh                      # compila y corre los 4 escenarios
    python3 graficar.py                # regenera las gráficas (requiere matplotlib)

Manual:

    javac -d bin src/restaurant/*.java
    java -cp bin restaurant.Main config/base.properties
    java -cp bin restaurant.Main config/base.properties dt=0.1 demandaDiaria=95 salida=otra_carpeta

Los argumentos `clave=valor` sobrescriben cualquier parámetro sin recompilar.

## Modelo
Niveles: `ingredientesDisponibles`, `ingredientesEnTransito`, `pedidosPendientes`, `pedidosEnPreparacion`.

| Flujo | Ecuación |
|---|---|
| abastecimientoOrdenado | máx(0, (inventarioObjetivo − ingredientesDisponibles) / tiempoAjusteInventario) |
| recepcionIngredientes | ingredientesEnTransito / tiempoEntrega |
| llegadaPedidos | demandaDiaria |
| inicioPreparacion | mín(capacidadCocina, pedidosPendientes/Δt + llegadaPedidos, ingredientesDisponibles/(ingredientesPorPedido·Δt)) |
| consumoIngredientes | inicioPreparacion · ingredientesPorPedido |
| entregaPedidos | pedidosEnPreparacion / tiempoPreparacion |

### Salida en enteros y coherente
Niveles y flujos del CSV son **enteros**. Dentro de la simulación, cada flujo es la cantidad de unidades que se mueven en un paso (tasa × Δt, redondeada con arrastre del residuo, sin acumular error); en el CSV se suman por intervalo de salida. Como lo que sale de un nivel entra a otro, cada fila cumple exactamente `nivel(siguiente) = nivel + entradas − salidas`:

- `pedidosPendientes`: baja cuando `inicioPreparacion` supera a `llegadaPedidos`.
- `ingredientesDisponibles`: baja por `consumoIngredientes` y sube por `recepcionIngredientes`.
- `ingredientesEnTransito`: baja cuando se recibe (`recepcionIngredientes`) y sube por `abastecimientoOrdenado`.
- `pedidosEnPreparacion`: sube con `inicioPreparacion` y baja con `entregaPedidos`.

Ningún nivel puede ser negativo.

**Longitud del CSV:** con `intervaloSalida=1` hay una fila por día (31 filas). Los niveles son los del instante de la fila y cada flujo es la suma de lo ocurrido en ese día, por lo que los flujos quedan en unidades/día (llegadaPedidos = 80) y la regla `nivel(siguiente) = nivel + entradas − salidas` sigue valiendo. La última fila (día 30) tiene flujos 0 porque no hay un intervalo posterior. Con `intervaloSalida=0.25` se obtiene una fila cada 6 horas.

Columnas extra: `paso` (número del paso de simulación, entero) y `t` (tiempo en días).

Bucles: B1 (atención de pedidos, balanceo), B2 (reposición con retraso, balanceo).
Equilibrio del inventario: objetivo − mín(demanda, capacidad)·ingredientesPorPedido·tiempoAjusteInventario.

## Parámetros (según la Ficha de alcance, Anexo A)
demandaDiaria 80, capacidadCocina 100, ingredientesPorPedido 1, tiempoPreparacion 0,04 d (≈ 57,6 min), inventarioObjetivo 240,
tiempoAjusteInventario 1 d, tiempoEntrega 2 d, niveles iniciales 300 / 0 / 20 / 3,2, Δt = 0,01 d, horizonte 30 d.
`intervaloSalida` (1 d por defecto) solo controla cada cuánto se escribe una fila en el CSV; la simulación siempre usa Δt.
Como la serie es entera, el nivel inicial 3,2 de `pedidosEnPreparacion` se redondea a 3 (en equilibrio oscila entre 3 y 4, con promedio 3,2).

## Resultados (Δt = 0,01 d, horizonte 30 d, valores enteros)
| Escenario | Cola final | Cola máx. | Inventario final | Inventario mín. |
|---|---|---|---|---|
| Base | 0 | 20 (inicial) | 160 | 104 (día 3,22) |
| E1 demanda 110 | 320 (+10/día) | 320 | 140 | 71 (día 3,44) |
| E2 objetivo 120 | 0 | 18 tras el día 1 (día 4,92); luego se absorbe | 40 | 0 (día 3,92) |
| E3 entrega 1 día | 0 | 20 (inicial) | 160 | 135 (día 2,67) |

Validación (criterios de la ficha): (1) base con cola final 0 e inventario final igual al equilibrio teórico (160); (2) E1 crece 10 pedidos/día;
(3) al repetir con Δt = 0,005 d los niveles finales no difieren (0 unidades) en ningún escenario. Por ser enteros, la tolerancia
usada es 5 % o ±2 unidades.
