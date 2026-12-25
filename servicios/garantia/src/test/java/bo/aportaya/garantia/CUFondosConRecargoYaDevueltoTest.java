package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La consulta de operaciones que encuentra los fondos que ya quedaron con plata devuelta (R-GAR-19). */
class CUFondosConRecargoYaDevueltoTest extends BaseDeRecargoYReverso {

    private static final String ARCHIVO = "despliegue/diagnosticos/fondos_con_recargo_ya_devuelto.sql";

    private static List<UUID> afectados(DSLContext dsl) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(ARCHIVO))) {
            raiz = raiz.getParent();
        }
        String sql = Files.readString(raiz.resolve(ARCHIVO));
        String consulta = sql.substring(sql.indexOf("SELECT m.fondo_id"), sql.indexOf("ROLLBACK;"));
        return dsl.transactionResult(c -> {
            c.dsl().execute("SET LOCAL row_security = off");
            return c.dsl().fetch(consulta).getValues("fondo_id", UUID.class);
        });
    }

    /** El expediente de nucleo-financiero, sin sus dos transacciones de billetera: aca solo importa el cruce. */
    private static void nucleoRevirtio(TransaccionReversada r, String estado) {
        dslFixtura.transaction(c -> {
            c.dsl().execute("SET LOCAL session_replication_role = replica");
            c.dsl()
                    .execute(
                            """
                            INSERT INTO nucleo_financiero.reverso_transaccion
                              (transaccion_original_id, transaccion_reverso_id, autorizada_por, tipo, motivo, estado)
                            VALUES (?, ?, ?, 'ERROR_OPERATIVO', 'sintetico', ?)
                            """,
                            r.transaccionOriginalId(),
                            r.transaccionReversoId(),
                            UUID.randomUUID(),
                            estado);
        });
    }

    @Test
    @DisplayName("cuadre: encuentra el fondo que quedo en 225 y no marca los sanos ni un reverso sin ejecutar")
    void encuentraSoloLosAfectados() throws IOException {
        var afectado = caso(); // como quedaba antes del arreglo: el recargo sumado y el reverso perdido
        anotar(afectado.recargo());
        nucleoRevirtio(afectado.reverso(), "EJECUTADO");

        var enOrden = caso();
        anotar(enOrden.recargo());
        revertir(enOrden.reverso());
        nucleoRevirtio(enOrden.reverso(), "EJECUTADO");

        var invertido = caso();
        revertir(invertido.reverso());
        anotar(invertido.recargo());
        nucleoRevirtio(invertido.reverso(), "EJECUTADO");

        var sinEjecutar = caso();
        anotar(sinEjecutar.recargo());
        nucleoRevirtio(sinEjecutar.reverso(), "SOLICITADO");

        assertThat(afectados(dslFixtura))
                .contains(afectado.fondo())
                .doesNotContain(enOrden.fondo(), invertido.fondo(), sinEjecutar.fondo());
    }

    @Test
    @DisplayName("rechaza: con un rol que no ve todo la consulta falla, no responde un cero falso")
    void noRespondeUnCeroFalso() {
        assertThatThrownBy(() -> afectados(comoElServicio())).hasStackTraceContaining("permission denied");
    }
}
