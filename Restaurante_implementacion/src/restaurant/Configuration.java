package restaurant;

import java.util.Locale;

/**
 * Parametros del modelo. Es un objeto de datos inmutable: todos los valores
 * llegan por el constructor (no lee archivos ni imprime nada).
 */
public class Configuration {
    public final String nombre;
    // Horizonte y paso de integracion (dias)
    public final double horizonte;
    public final double dt;
    public final double intervaloSalida;        // dias entre dos filas del CSV (solo afecta la salida)
    // Parametros del sistema
    public final double demandaDiaria;              // pedidos/dia
    public final double capacidadCocina;          // pedidos/dia
    public final double ingredientesPorPedido;      // porciones equivalentes/pedido
    public final double tiempoPreparacion;          // dias
    public final double inventarioObjetivo;          // porciones equivalentes
    public final double tiempoAjusteInventario;  // dias
    public final double tiempoEntrega;             // dias
    // Valores iniciales de los niveles
    public final double ingredientesDisponibles0;
    public final double ingredientesEnTransito0;
    public final double pedidosPendientes0;
    public final double pedidosEnPreparacion0;

    public Configuration(String nombre, double horizonte, double dt, double intervaloSalida,
                         double demandaDiaria, double capacidadCocina, double ingredientesPorPedido,
                         double tiempoPreparacion, double inventarioObjetivo,
                         double tiempoAjusteInventario, double tiempoEntrega,
                         double ingredientesDisponibles0, double ingredientesEnTransito0,
                         double pedidosPendientes0, double pedidosEnPreparacion0) {
        this.nombre = nombre;
        this.horizonte = horizonte;
        this.dt = dt;
        this.intervaloSalida = intervaloSalida;
        this.demandaDiaria = demandaDiaria;
        this.capacidadCocina = capacidadCocina;
        this.ingredientesPorPedido = ingredientesPorPedido;
        this.tiempoPreparacion = tiempoPreparacion;
        this.inventarioObjetivo = inventarioObjetivo;
        this.tiempoAjusteInventario = tiempoAjusteInventario;
        this.tiempoEntrega = tiempoEntrega;
        this.ingredientesDisponibles0 = ingredientesDisponibles0;
        this.ingredientesEnTransito0 = ingredientesEnTransito0;
        this.pedidosPendientes0 = pedidosPendientes0;
        this.pedidosEnPreparacion0 = pedidosEnPreparacion0;
    }

    /** Nueva configuracion identica a esta pero con otro paso de integracion (para validar dt). */
    public Configuration withDt(double newDt) {
        return new Configuration(nombre, horizonte, newDt, intervaloSalida, demandaDiaria, capacidadCocina,
            ingredientesPorPedido, tiempoPreparacion, inventarioObjetivo, tiempoAjusteInventario,
            tiempoEntrega, ingredientesDisponibles0, ingredientesEnTransito0,
            pedidosPendientes0, pedidosEnPreparacion0);
    }

    /** Lanza una excepcion si los parametros no son coherentes. */
    public void validate() {
        if (dt <= 0) throw new IllegalArgumentException("dt debe ser > 0");
        if (intervaloSalida <= 0) throw new IllegalArgumentException("intervaloSalida debe ser > 0");
        if (horizonte <= 0) throw new IllegalArgumentException("horizonte debe ser > 0");
        if (tiempoPreparacion <= 0 || tiempoEntrega <= 0 || tiempoAjusteInventario <= 0)
            throw new IllegalArgumentException("Los tiempos deben ser > 0");
        if (ingredientesPorPedido <= 0) throw new IllegalArgumentException("ingredientesPorPedido debe ser > 0");
    }

    /** true si dt supera un retraso del modelo (Euler puede volverse inestable). */
    public boolean isDtGreaterThanDelays() {
        return dt > tiempoPreparacion || dt > tiempoEntrega;
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
            "demandaDiaria=%.2f capacidadCocina=%.2f ingredientesPorPedido=%.2f tiempoPreparacion=%.2f "
          + "inventarioObjetivo=%.2f tiempoAjusteInventario=%.2f tiempoEntrega=%.2f dt=%.4f horizonte=%.1f intervaloSalida=%.2f",
            demandaDiaria, capacidadCocina, ingredientesPorPedido, tiempoPreparacion,
            inventarioObjetivo, tiempoAjusteInventario, tiempoEntrega, dt, horizonte, intervaloSalida);
    }
}
