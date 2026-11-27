package restaurant;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


public class Main {

    private static final double TOLERANCE_PERCENT = 5.0;   // tolerancia de la validacion de dt
    private static final double TOLERANCE_UNITS = 2.0;     // al ser enteros, +-2 unidades es ruido de redondeo

    // Colaboradores
    private final View view = new View();
    private final ReadCsv readCsv = new ReadCsv();

    // Argumentos de la linea de comandos ya clasificados
    private final List<String> files = new ArrayList<>();
    private final Map<String, String> overrides = new LinkedHashMap<>();
    private final List<String> ignoredArguments = new ArrayList<>();
    private String outputFolder = "salida";

    // Estado del escenario en curso
    private Configuration config;
    private List<Simulator.Row> simulation;

    public static void main(String[] args) throws IOException {
        Main app = new Main();
        app.parseArguments(args);
        app.run();
    }



    /** Separa los argumentos en archivos .properties, sobrescrituras clave=valor y argumentos ignorados. */
    private void parseArguments(String[] args) {
        for (String a : args) {
            if (a.endsWith(".properties")) {
                files.add(a);
            } else if (a.contains("=")) {
                String[] kv = a.split("=", 2);
                if (kv[0].equals("salida")) outputFolder = kv[1];
                else overrides.put(kv[0], kv[1]);
            } else {
                ignoredArguments.add(a);
            }
        }
    }

    private void run() throws IOException {
        List<Configuration> scenarios = loadScenarios();
        printReadingMessages();
        printHeader();
        for (Configuration scenario : scenarios) runScenario(scenario);
    }

    private List<Configuration> loadScenarios() throws IOException {
        List<Configuration> scenarios = new ArrayList<>();
        if (files.isEmpty()) scenarios.add(readCsv.defaultConfiguration(overrides));
        else for (String f : files) scenarios.add(readCsv.readConfiguration(f, overrides));
        return scenarios;
    }

    private void printReadingMessages() {
        for (String a : ignoredArguments) view.showMessage("Argumento ignorado: " + a);
        for (String warning : readCsv.getWarnings()) view.showMessage(warning);
    }

    private void printHeader() {
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        view.showMessage("=== Simulacion restaurante: pedidos e inventario === (" + now + ")");
    }

    private void runScenario(Configuration scenario) throws IOException {
        this.config = scenario;
        warnIfDtTooLarge();
        this.simulation = Simulator.simulate(config);
        reportScenario();
    }

    private void warnIfDtTooLarge() {
        if (config.isDtGreaterThanDelays())
            view.showMessage("Aviso: dt es mayor que un retraso del modelo; el resultado puede ser inestable.");
    }

    // ------------------------------------------------------------------ reporte de un escenario

    private void reportScenario() throws IOException {
        Path csv = readCsv.writeSeries(outputFolder, config.nombre, Simulator.sample(simulation, config));
        double equilibrium = theoreticalInventoryEquilibrium();

        printScenarioTitle();
        printQueueSummary();
        printInventorySummary();
        printQueueGrowth();
        view.showMessage(fmt("Equilibrio teorico del inventario: %.2f porciones", equilibrium));
        validateTimeStep();
        if (config.nombre.equals("base")) validateBaseScenario(equilibrium);
        view.showMessage("Serie temporal escrita en: " + csv);
    }

    private void printScenarioTitle() {
        view.showMessage("");
        view.showMessage("--- Escenario: " + config.nombre + " ---");
        view.showMessage("Parametros: " + config);
    }

    private void printQueueSummary() {
        Simulator.Row first = first(simulation), last = last(simulation);
        int maxQueue = 0;
        double timeOfMaxQueue = 0;
        for (Simulator.Row r : simulation) {
            if (r.pedidosPendientes > maxQueue) { maxQueue = r.pedidosPendientes; timeOfMaxQueue = r.t; }
        }
        view.showMessage(fmt("Cola (pedidosPendientes):       inicial=%d  final=%d  maxima=%d (dia %.2f)",
            first.pedidosPendientes, last.pedidosPendientes, maxQueue, timeOfMaxQueue));
        view.showMessage(fmt("En preparacion:             inicial=%d  final=%d",
            first.pedidosEnPreparacion, last.pedidosEnPreparacion));
    }

    private void printInventorySummary() {
        Simulator.Row first = first(simulation), last = last(simulation);
        int minInventory = Integer.MAX_VALUE, maxInventory = Integer.MIN_VALUE;
        double timeOfMinInventory = 0;
        for (Simulator.Row r : simulation) {
            if (r.ingredientesDisponibles < minInventory) {
                minInventory = r.ingredientesDisponibles;
                timeOfMinInventory = r.t;
            }
            if (r.ingredientesDisponibles > maxInventory) maxInventory = r.ingredientesDisponibles;
        }
        view.showMessage(fmt("Inventario:                 inicial=%d  final=%d  minimo=%d (dia %.2f)  maximo=%d",
            first.ingredientesDisponibles, last.ingredientesDisponibles, minInventory, timeOfMinInventory, maxInventory));
        view.showMessage(fmt("En transito:                inicial=%d  final=%d",
            first.ingredientesEnTransito, last.ingredientesEnTransito));
    }

    private void printQueueGrowth() {
        Simulator.Row last = last(simulation);
        double window = Math.min(10.0, config.horizonte);
        int back = (int) Math.round(window / config.dt);
        Simulator.Row reference = simulation.get(Math.max(0, simulation.size() - 1 - back));
        double slope = (last.pedidosPendientes - reference.pedidosPendientes) / (last.t - reference.t);
        view.showMessage(fmt("Crecimiento de la cola (ultimos %.0f dias): %.2f pedidos/dia", window, slope));
    }


    private double theoreticalInventoryEquilibrium() {
        double q = Math.min(config.demandaDiaria, config.capacidadCocina);
        return config.inventarioObjetivo - q * config.ingredientesPorPedido * config.tiempoAjusteInventario;
    }


    /** Repite la simulacion con dt/2 y compara el valor final de cada nivel. */
    private void validateTimeStep() {
        Simulator.Row coarse = last(simulation);
        Configuration fineConfig = config.withDt(config.dt / 2);
        Simulator.Row fine = last(Simulator.simulate(fineConfig));

        double maxUnits = Math.max(
            Math.max(Math.abs(coarse.ingredientesDisponibles - fine.ingredientesDisponibles),
                     Math.abs(coarse.ingredientesEnTransito - fine.ingredientesEnTransito)),
            Math.max(Math.abs(coarse.pedidosPendientes - fine.pedidosPendientes),
                     Math.abs(coarse.pedidosEnPreparacion - fine.pedidosEnPreparacion)));
        boolean ok = withinTolerance(coarse.ingredientesDisponibles, fine.ingredientesDisponibles)
                  && withinTolerance(coarse.ingredientesEnTransito, fine.ingredientesEnTransito)
                  && withinTolerance(coarse.pedidosPendientes, fine.pedidosPendientes)
                  && withinTolerance(coarse.pedidosEnPreparacion, fine.pedidosEnPreparacion);

        view.showMessage(fmt("Validacion de dt (dt=%.4f vs dt=%.4f): dif. max = %.0f unidades  -> %s",
            config.dt, fineConfig.dt, maxUnits,
            ok ? "CUMPLE (<5 % o <=2 unidades)" : "NO CUMPLE"));
    }

    private void validateBaseScenario(double equilibrium) {
        Simulator.Row last = last(simulation);
        boolean zeroQueue = last.pedidosPendientes == 0;
        double inventoryDiff = Math.abs(last.ingredientesDisponibles - equilibrium) / equilibrium;
        view.showMessage(fmt("Validacion base: cola final 0 -> %s; inventario final vs %.0f: %.2f %% -> %s",
            zeroQueue ? "CUMPLE" : "NO CUMPLE", equilibrium, inventoryDiff * 100,
            inventoryDiff < TOLERANCE_PERCENT / 100 ? "CUMPLE (<5 %)" : "NO CUMPLE"));
    }

    /** Con enteros: la diferencia es aceptable si es menor al 5 % de la referencia o de a lo sumo 2 unidades. */
    private static boolean withinTolerance(int value, int reference) {
        double diff = Math.abs(value - reference);
        return diff <= Math.max(Math.abs(reference) * TOLERANCE_PERCENT / 100, TOLERANCE_UNITS);
    }



    private static String fmt(String format, Object... args) {
        return String.format(Locale.US, format, args);
    }

    private static Simulator.Row first(List<Simulator.Row> series) { return series.get(0); }

    private static Simulator.Row last(List<Simulator.Row> series) { return series.get(series.size() - 1); }
}
