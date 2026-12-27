package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo.ReembolsoAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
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
        String consulta = sql.substring(sql.indexOf("WITH devoluciones"), sql.indexOf("ROLLBACK;"));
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

    /** CU-19 aplicado en nucleo: el cobro del recargo y su devolucion, enlazados por el pago y el reembolso. */
    private static void nucleoReembolso(Caso c, UUID devolucion) {
        UUID pago = UUID.randomUUID();
        UUID reembolso = UUID.randomUUID();
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            """
                            INSERT INTO aportes.reembolso (id, pago_id, monto, motivo, estado, solicitado_por, fecha_solicitud)
                            VALUES (?, ?, 10.00, 'DUPLICADO', 'EJECUTADO', ?, now())
                            """,
                            reembolso,
                            pago,
                            UUID.randomUUID());
            for (var fila : List.of(
                    List.of(c.recargo().transaccionId(), "RECARGO_MORA", "aporte-cobrado:" + pago),
                    List.of(devolucion, "DEVOLUCION", "reembolso-ejecutado:" + reembolso))) {
                t.dsl()
                        .execute(
                                """
                                INSERT INTO nucleo_financiero.transaccion_billetera
                                  (id, tipo, clave_idempotencia, origen_tipo, origen_id, canal, moneda, estado, monto_total, hash_registro)
                                VALUES (?, ?, ?, 'OBLIGACION_APORTE', gen_random_uuid(), 'API', 'BOB', 'APLICADA', 10, 'sintetico')
                                """,
                                fila.get(0),
                                fila.get(1),
                                fila.get(2));
            }
        });
    }

    @Test
    @DisplayName("cuadre: encuentra el recargo reembolsado del que garantia no se entero, y no el que si desconto")
    void encuentraLosReembolsos() throws IOException {
        var afectado = caso();
        anotar(afectado.recargo());
        nucleoReembolso(afectado, UUID.randomUUID());

        var sano = caso();
        UUID devolucion = UUID.randomUUID();
        COMO_SERVICIO.executeWithoutResult(t -> ingreso.reembolsar(new ReembolsoAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                sano.recargo().transaccionId(),
                devolucion,
                sano.grupo(),
                Dinero.de("25.00", Moneda.BOB),
                Dinero.de("10.00", Moneda.BOB),
                "FONDO_GARANTIA")));
        nucleoReembolso(sano, devolucion);

        var deQuienEspero = caso(); // nucleo lo cobro para el grupo: garantia nunca lo anoto y no le falta nada
        nucleoReembolso(deQuienEspero, UUID.randomUUID());

        assertThat(afectados(dslFixtura))
                .contains(afectado.fondo())
                .doesNotContain(sano.fondo(), deQuienEspero.fondo());
    }

    @Test
    @DisplayName("rechaza: con un rol que no ve todo la consulta falla, no responde un cero falso")
    void noRespondeUnCeroFalso() {
        assertThatThrownBy(() -> afectados(comoElServicio())).hasStackTraceContaining("permission denied");
    }
}
