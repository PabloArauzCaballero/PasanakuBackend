package bo.aportaya.cumplimiento;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;

/** Los umbrales de {@code sql/60_semillas/06-umbrales-uif.sql}, para las pruebas que levantan el servicio entero. */
public final class SemillaDeUmbrales {

    private static final DSLContext DUENO = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);

    private SemillaDeUmbrales() {}

    public static void encender() {
        apagar();
        DUENO.execute(
                """
                UPDATE catalogo.umbral_reporte_uif SET vigente_desde = DATE '2000-01-01' + (random() * 5000)::int
                 WHERE NOT activo
                """);
        // La semilla nombra la tabla sin esquema: se califica aca, sin tocar el search_path de la conexion.
        DUENO.execute(leer().replace("INSERT INTO umbral_reporte_uif", "INSERT INTO catalogo.umbral_reporte_uif"));
    }

    /**
     * Los cinco que exige el servicio, con los valores de la semilla y vigentes desde antes de las operaciones de prueba (la
     * semilla los hace regir desde el dia en que se siembra). Reusa las filas que haya: no deja duplicados a otras clases.
     */
    public static void encenderLosDelMotor() {
        apagar();
        for (Object[] u : new Object[][] {
            {"PCC-01", "i", "CARGA_BILLETERA", true, "1000", 3},
            {"PCC-01", "i", "RETIRO_BILLETERA", true, "1000", 3},
            {"ROG-03", "g", "TRANSFERENCIA_BILLETERA", true, "1000", 3},
            {"ROG-03", "c", "ELECTRONICA", false, "2000", null},
            {"ROG-03", "d", "ELECTRONICA", true, "10000", 10}
        }) {
            int hay = DUENO.execute(
                    """
                    UPDATE catalogo.umbral_reporte_uif
                       SET activo = true, inciso = ?, umbral_usd = ?::numeric, ventana_dias_calendario = ?::smallint,
                           vigente_desde = DATE '2026-06-11', vigente_hasta = NULL
                     WHERE id = (SELECT id FROM catalogo.umbral_reporte_uif
                                  WHERE formulario = ? AND concepto_operacion = ? AND es_acumulado = ?
                                  ORDER BY id LIMIT 1)
                    """,
                    u[1],
                    u[4],
                    u[5],
                    u[0],
                    u[2],
                    u[3]);
            if (hay == 0) {
                DUENO.execute(
                        """
                        INSERT INTO catalogo.umbral_reporte_uif
                            (inciso, umbral_usd, ventana_dias_calendario, formulario, concepto_operacion, es_acumulado,
                             exige_declaracion_origen_destino, reinicia_tras_superar, base_normativa, vigente_desde,
                             activo)
                        VALUES (?, ?::numeric, ?::smallint, ?, ?, ?, ?, true, 'Como la semilla', DATE '2026-06-11', true)
                        """,
                        u[1],
                        u[4],
                        u[5],
                        u[0],
                        u[2],
                        u[3],
                        "PCC-01".equals(u[0]));
            }
        }
    }

    /** Las que cargo {@link #encender} se van con la prueba; las que usa un registro ya escrito solo se apagan. */
    public static void descargar() {
        apagar();
        DUENO.execute(
                """
                DELETE FROM catalogo.umbral_reporte_uif u
                 WHERE NOT EXISTS (SELECT 1 FROM cumplimiento.registro_operacion_relevante r
                                    WHERE r.umbral_reporte_id = u.id)
                """);
    }

    public static void apagar() {
        DUENO.execute("UPDATE catalogo.umbral_reporte_uif SET activo = false WHERE activo");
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
