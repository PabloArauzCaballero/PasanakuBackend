package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-PUB-35 · volver a aplicar el esquema copia los controles de antes sin frenar otra vez a quien ya se libero. */
class CU143MigracionDeControlesTest extends BaseDeSocios {

    @Test
    @DisplayName("Dado un negocio con una coincidencia ya liberada · Cuando se vuelve a aplicar el esquema dos veces ·"
            + " Entonces la copia queda liberada y el negocio no vuelve a frenarse")
    void liberadaSigueLiberada() throws IOException {
        UUID socio = socioNuevo();
        UUID cribado = UUID.randomUUID();
        fixtura.execute(
                """
                INSERT INTO cumplimiento.cribado_contraparte (id, tipo_contraparte, referencia_id, resultado, coincidencias,
                    versiones_listas, listas_simuladas, solicitado_por, resuelto_por, resuelto_en, clave_idempotencia,
                    liberado_por, liberado_en)
                VALUES (?, 'PERSONA_JURIDICA', ?, 'CONFIRMADA', 1, 'sintetica', FALSE, 'prueba', ?, now(), ?, ?, now())
                """,
                cribado,
                socio,
                usuario(),
                cribado.toString(),
                usuario());
        String migracion = migracion();
        fixtura.execute(migracion);
        fixtura.execute(migracion);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.cribado_de_socio WHERE cribado_id = ? AND liberado_en IS NOT NULL",
                        cribado))
                .isEqualTo(1);
        assertThat(frenado(socio)).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un negocio con un NIT de treinta caracteres y un control anterior · Cuando se vuelve a aplicar el"
                    + " esquema · Entonces el control se copia entero")
    void nitLargo() throws IOException {
        UUID socio = socioNuevo();
        UUID cribado = UUID.randomUUID();
        String nit = "1".repeat(30);
        fixtura.execute("UPDATE publicidad.socio_comercial SET numero_documento = ? WHERE id = ?", nit, socio);
        fixtura.execute(
                """
                INSERT INTO cumplimiento.cribado_contraparte (id, tipo_contraparte, referencia_id, resultado, coincidencias,
                    versiones_listas, listas_simuladas, solicitado_por, clave_idempotencia)
                VALUES (?, 'PERSONA_JURIDICA', ?, 'SIN_COINCIDENCIA', 0, 'sintetica', FALSE, 'prueba', ?)
                """,
                cribado,
                socio,
                cribado.toString());
        fixtura.execute(migracion());
        assertThat(uno("SELECT documento FROM publicidad.cribado_de_socio WHERE cribado_id = ?", cribado))
                .isEqualTo(nit);
    }

    private static String migracion() throws IOException {
        Path dir = Path.of("").toAbsolutePath();
        while (!Files.exists(dir.resolve("sql/40_reglas/restricciones.sql"))) {
            dir = dir.getParent();
        }
        String sql = Files.readString(dir.resolve("sql/40_reglas/restricciones.sql"));
        int desde = sql.indexOf(
                "INSERT INTO publicidad.cribado_de_socio", sql.indexOf("-- Migracion: los controles de antes"));
        return sql.substring(desde, sql.indexOf("ON CONFLICT DO NOTHING;", desde) + "ON CONFLICT DO NOTHING".length());
    }
}
