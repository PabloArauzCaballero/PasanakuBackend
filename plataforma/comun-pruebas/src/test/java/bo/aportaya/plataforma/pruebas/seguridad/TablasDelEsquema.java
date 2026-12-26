package bo.aportaya.plataforma.pruebas.seguridad;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** De donde puede leer una alarma: las tablas del esquema y las funciones de conteo que tiene permitidas. */
final class TablasDelEsquema {

    private TablasDelEsquema() {}

    /** schema.tabla de cada CREATE TABLE de sql/10_tablas y de la infraestructura de mensajeria. */
    static Set<String> leer(Path raiz) throws IOException {
        Pattern crear = Pattern.compile("CREATE TABLE IF NOT EXISTS ([a-z_]+\\.[a-z_]+)");
        Set<String> tablas = new HashSet<>();
        // Las funciones de conteo de rol_alarmas (fn_ops_*) viven en el esquema de las funciones de regla.
        Matcher f = Pattern.compile("CREATE (?:OR REPLACE )?FUNCTION (fn_ops_[a-z_]+)")
                .matcher(Files.readString(raiz.resolve("sql/40_reglas/restricciones.sql")));
        while (f.find()) {
            tablas.add("aportes." + f.group(1));
        }
        try (Stream<Path> sql = Files.walk(raiz.resolve("sql"))) {
            for (Path archivo : sql.filter(p -> p.toString().endsWith(".sql"))
                    .filter(p -> {
                        String ruta = p.toString().replace('\\', '/');
                        return ruta.contains("/10_tablas/") || ruta.contains("/15_infra/");
                    })
                    .toList()) {
                Matcher m = crear.matcher(Files.readString(archivo));
                while (m.find()) {
                    tablas.add(m.group(1));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Tambien las funciones de consulta: solo las STABLE, que PostgreSQL no deja escribir.
        Pattern nombre = Pattern.compile("^ ([a-z_]+\\.[a-z_]+)\\(");
        for (String funcion : Files.readString(raiz.resolve("sql/40_reglas/restricciones.sql"))
                .split("CREATE OR REPLACE FUNCTION")) {
            Matcher consulta = nombre.matcher(funcion);
            if (consulta.find() && funcion.contains("$$ LANGUAGE sql STABLE")) {
                tablas.add(consulta.group(1));
            }
        }
        return tablas;
    }
}
