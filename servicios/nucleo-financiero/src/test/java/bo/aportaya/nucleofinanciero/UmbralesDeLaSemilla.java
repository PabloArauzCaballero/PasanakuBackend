package bo.aportaya.nucleofinanciero;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jooq.DSLContext;

/** Los umbrales de {@code sql/60_semillas/06-umbrales-uif.sql}, tal cual, encendidos solo mientras corre una clase. */
final class UmbralesDeLaSemilla {

    private UmbralesDeLaSemilla() {}

    static void encender(DSLContext dsl) {
        int yaEstaban = dsl.execute(
                """
                UPDATE catalogo.umbral_reporte_uif SET activo = true
                 WHERE base_normativa LIKE 'Instructivo EIF%' AND concepto_operacion <> 'ACTIVO_VIRTUAL'
                """);
        if (yaEstaban > 0) {
            return;
        }
        // La semilla nombra la tabla sin esquema: se califica aca, sin tocar el search_path de la conexion.
        dsl.execute(leer().replace("INSERT INTO umbral_reporte_uif", "INSERT INTO catalogo.umbral_reporte_uif"));
        dsl.execute(
                """
                UPDATE catalogo.umbral_reporte_uif SET vigente_desde = current_date - 60
                 WHERE base_normativa LIKE 'Instructivo EIF%'
                """);
    }

    /** Se apagan, no se borran: un registro ya escrito los referencia. */
    static void apagar(DSLContext dsl) {
        dsl.execute("UPDATE catalogo.umbral_reporte_uif SET activo = false");
    }

    private static String leer() {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        try {
            return Files.readString(raiz.resolve("sql/60_semillas/06-umbrales-uif.sql"));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer la semilla de umbrales", e);
        }
    }
}
