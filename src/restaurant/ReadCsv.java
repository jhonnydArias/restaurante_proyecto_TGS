package restaurant;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;


public class ReadCsv {

    /** Valores por defecto. Una clave ausente en el archivo toma este valor. */
    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put("nombre", "base");
        DEFAULTS.put("horizonte", "30");
        DEFAULTS.put("dt", "0.01");
        DEFAULTS.put("intervaloSalida", "1");
        DEFAULTS.put("demandaDiaria", "80");
        DEFAULTS.put("capacidadCocina", "100");
        DEFAULTS.put("ingredientesPorPedido", "1");
        DEFAULTS.put("tiempoPreparacion", "0.04");
        DEFAULTS.put("inventarioObjetivo", "240");
        DEFAULTS.put("tiempoAjusteInventario", "1");
        DEFAULTS.put("tiempoEntrega", "2");
        DEFAULTS.put("ingredientesDisponibles0", "300");
        DEFAULTS.put("ingredientesEnTransito0", "0");
        DEFAULTS.put("pedidosPendientes0", "20");
        DEFAULTS.put("pedidosEnPreparacion0", "3.2");
    }

    /** Avisos generados al leer (por ejemplo, claves desconocidas); Main los muestra con la View. */
    private final List<String> warnings = new ArrayList<>();

    public List<String> getWarnings() { return warnings; }

    /** Lee un archivo .properties y aplica encima las sobrescrituras de la linea de comandos. */
    public Configuration readConfiguration(String path, Map<String, String> overrides) throws IOException {
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(path)) {
            p.load(in);
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String k : p.stringPropertyNames()) values.put(k.trim(), p.getProperty(k).trim());
        values.putAll(overrides);
        return build(values);
    }

    /** Configuracion con los valores por defecto (cuando no se pasa ningun archivo). */
    public Configuration defaultConfiguration(Map<String, String> overrides) {
        return build(new LinkedHashMap<>(overrides));
    }

    private Configuration build(Map<String, String> values) {
        Map<String, String> m = new LinkedHashMap<>(DEFAULTS);
        for (Map.Entry<String, String> e : values.entrySet()) {
            if (m.containsKey(e.getKey())) m.put(e.getKey(), e.getValue());
            else warnings.add("Aviso: parametro desconocido '" + e.getKey() + "' (ignorado)");
        }
        return new Configuration(
            m.get("nombre"), number(m, "horizonte"), number(m, "dt"), number(m, "intervaloSalida"),
            number(m, "demandaDiaria"), number(m, "capacidadCocina"), number(m, "ingredientesPorPedido"),
            number(m, "tiempoPreparacion"), number(m, "inventarioObjetivo"),
            number(m, "tiempoAjusteInventario"), number(m, "tiempoEntrega"),
            number(m, "ingredientesDisponibles0"), number(m, "ingredientesEnTransito0"),
            number(m, "pedidosPendientes0"), number(m, "pedidosEnPreparacion0"));
    }

    private static double number(Map<String, String> m, String key) {
        try {
            return Double.parseDouble(m.get(key).replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Valor no numerico para '" + key + "': " + m.get(key));
        }
    }

    /** Escribe la serie temporal en CSV: carpeta/nombre.csv. Devuelve la ruta escrita. */
    public Path writeSeries(String folder, String nombre, List<Simulator.Row> series) throws IOException {
        Files.createDirectories(Paths.get(folder));
        Path csv = Paths.get(folder, nombre + ".csv");
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(csv, StandardCharsets.UTF_8))) {
            w.println(Simulator.HEADER);
            for (Simulator.Row r : series) w.println(Simulator.toCsvLine(r));
        }
        return csv;
    }
}
