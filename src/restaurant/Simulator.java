package restaurant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Modelo de dinamica de sistemas del restaurante (4 niveles, 2 bucles de balanceo)
 * integrado con el metodo de Euler:  nivel(t+dt) = nivel(t) + entradas - salidas.
 *
 * Niveles y flujos son numeros ENTEROS. Un flujo es la cantidad de unidades que se mueven durante
 * un paso (tasa * dt, redondeada arrastrando el residuo para que el error no se acumule). Como
 * cada unidad que sale de un nivel entra en otro, cada fila cumple exactamente:
 *   pedidosPendientes(sig)        = pedidosPendientes        + llegadaPedidos          - inicioPreparacion
 *   pedidosEnPreparacion(sig)     = pedidosEnPreparacion     + inicioPreparacion       - entregaPedidos
 *   ingredientesDisponibles(sig)  = ingredientesDisponibles  + recepcionIngredientes   - consumoIngredientes
 *   ingredientesEnTransito(sig)   = ingredientesEnTransito   + abastecimientoOrdenado  - recepcionIngredientes
 * y ningun nivel puede ser negativo.
 */
public class Simulator {

    /** Una fila de la serie temporal: paso, tiempo, niveles y flujos (unidades movidas en el paso). */
    public static class Row {
        public int paso;
        public double t;
        public int ingredientesDisponibles, ingredientesEnTransito, pedidosPendientes, pedidosEnPreparacion;
        public int abastecimientoOrdenado, recepcionIngredientes, consumoIngredientes;
        public int llegadaPedidos, inicioPreparacion, entregaPedidos;
    }

    public static final String HEADER =
        "paso,t,ingredientesDisponibles,ingredientesEnTransito,pedidosPendientes,pedidosEnPreparacion,"
      + "abastecimientoOrdenado,recepcionIngredientes,consumoIngredientes,"
      + "llegadaPedidos,inicioPreparacion,entregaPedidos";

    /** Convierte una cantidad fraccionaria por paso en unidades enteras, arrastrando el residuo al paso siguiente. */
    private static class Rounder {
        private double carry = 0;

        int next(double amount) {
            double total = amount + carry;
            int whole = (int) Math.round(total);
            carry = total - whole;
            return whole;
        }

        void reset() { carry = 0; }
    }

    public static List<Row> simulate(Configuration c) {
        c.validate();
        int steps = (int) Math.round(c.horizonte / c.dt);

        int available = (int) Math.round(c.ingredientesDisponibles0);
        int inTransit = (int) Math.round(c.ingredientesEnTransito0);
        int pending = (int) Math.round(c.pedidosPendientes0);
        int inPreparation = (int) Math.round(c.pedidosEnPreparacion0);

        Rounder arrivalRounder = new Rounder();
        Rounder orderRounder = new Rounder();
        Rounder receiptRounder = new Rounder();
        Rounder startRounder = new Rounder();
        Rounder deliveryRounder = new Rounder();

        List<Row> series = new ArrayList<>(steps + 1);

        for (int k = 0; k <= steps; k++) {
            // ---- Flujos (unidades movidas en este paso, calculadas con los niveles actuales) ----
            int llegadaPedidos = arrivalRounder.next(c.demandaDiaria * c.dt);

            double orderRate = Math.max(0, (c.inventarioObjetivo - available) / c.tiempoAjusteInventario);
            int abastecimientoOrdenado = Math.max(0, orderRounder.next(orderRate * c.dt));

            int recepcionIngredientes = receiptRounder.next(inTransit / c.tiempoEntrega * c.dt);
            recepcionIngredientes = Math.max(0, Math.min(recepcionIngredientes, inTransit));

            int entregaPedidos = deliveryRounder.next(inPreparation / c.tiempoPreparacion * c.dt);
            entregaPedidos = Math.max(0, Math.min(entregaPedidos, inPreparation));

            // Limitado por la capacidad de la cocina, la cola (mas llegadas) y los ingredientes disponibles.
            int wanted = startRounder.next(c.capacidadCocina * c.dt);
            int byIngredients = (int) Math.floor(available / c.ingredientesPorPedido);
            int inicioPreparacion = Math.max(0, Math.min(wanted, Math.min(pending + llegadaPedidos, byIngredients)));
            if (inicioPreparacion < wanted) startRounder.reset();
            int consumoIngredientes = (int) Math.round(inicioPreparacion * c.ingredientesPorPedido);

            Row r = new Row();
            r.paso = k;
            r.t = k * c.dt;
            r.ingredientesDisponibles = available;
            r.ingredientesEnTransito = inTransit;
            r.pedidosPendientes = pending;
            r.pedidosEnPreparacion = inPreparation;
            r.abastecimientoOrdenado = abastecimientoOrdenado;
            r.recepcionIngredientes = recepcionIngredientes;
            r.consumoIngredientes = consumoIngredientes;
            r.llegadaPedidos = llegadaPedidos;
            r.inicioPreparacion = inicioPreparacion;
            r.entregaPedidos = entregaPedidos;
            series.add(r);

            // ---- Actualizacion de niveles por Euler (nivel = nivel + entradas - salidas) ----
            available     += recepcionIngredientes - consumoIngredientes;
            inTransit     += abastecimientoOrdenado - recepcionIngredientes;
            pending       += llegadaPedidos - inicioPreparacion;
            inPreparation += inicioPreparacion - entregaPedidos;
        }
        return series;
    }

    /**
     * Reduce la serie para el CSV: deja una fila cada intervaloSalida dias. Los niveles son los del
     * instante de la fila y cada flujo es la SUMA de lo ocurrido en el intervalo que empieza en esa fila,
     * asi que sigue valiendo nivel(sig) = nivel + entradas - salidas. La ultima fila no tiene un
     * intervalo posterior, por eso sus flujos son 0. La simulacion y las validaciones usan todos los pasos.
     */
    public static List<Row> sample(List<Row> series, Configuration c) {
        int stride = (int) Math.max(1, Math.round(c.intervaloSalida / c.dt));
        int last = series.size() - 1;
        List<Row> out = new ArrayList<>();
        for (int k = 0; k <= last; k += stride) out.add(summarizeInterval(series, k, Math.min(k + stride, last)));
        if (last % stride != 0) out.add(summarizeInterval(series, last, last));
        return out;
    }

    /** Fila con los niveles del paso 'from' y los flujos sumados de los pasos from .. to-1. */
    private static Row summarizeInterval(List<Row> series, int from, int to) {
        Row base = series.get(from);
        Row r = new Row();
        r.paso = base.paso;
        r.t = base.t;
        r.ingredientesDisponibles = base.ingredientesDisponibles;
        r.ingredientesEnTransito = base.ingredientesEnTransito;
        r.pedidosPendientes = base.pedidosPendientes;
        r.pedidosEnPreparacion = base.pedidosEnPreparacion;
        for (int j = from; j < to; j++) {
            Row s = series.get(j);
            r.abastecimientoOrdenado += s.abastecimientoOrdenado;
            r.recepcionIngredientes += s.recepcionIngredientes;
            r.consumoIngredientes += s.consumoIngredientes;
            r.llegadaPedidos += s.llegadaPedidos;
            r.inicioPreparacion += s.inicioPreparacion;
            r.entregaPedidos += s.entregaPedidos;
        }
        return r;
    }

    public static String toCsvLine(Row r) {
        return r.paso + "," + formatTime(r.t) + "," + r.ingredientesDisponibles + "," + r.ingredientesEnTransito + ","
            + r.pedidosPendientes + "," + r.pedidosEnPreparacion + "," + r.abastecimientoOrdenado + ","
            + r.recepcionIngredientes + "," + r.consumoIngredientes + "," + r.llegadaPedidos + ","
            + r.inicioPreparacion + "," + r.entregaPedidos;
    }

    /** Tiempo en dias sin ceros sobrantes (0, 0.25, 1, 30 ...). */
    private static String formatTime(double t) {
        return BigDecimal.valueOf(t).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
