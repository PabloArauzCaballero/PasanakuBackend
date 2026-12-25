package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU13EjecutarConDestino.EntradaDebito;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.SalidaCierre;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** R-BIL-54 · lo apartado para una inversion espera a que se sepa que paso con la orden. */
class CU13RetencionDeInversionTest extends BaseDeInversiones {

    private UUID usuario;
    private UUID cuenta;
    private UUID retencion;

    @BeforeEach
    void preparar() {
        usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", new BigDecimal("1000.00"));
        sistemaFx.custodiaDeInversion("BOB");
        retencion = retenerInversion(usuario, cuenta, "300.00", UUID.randomUUID());
    }

    private String estado() {
        return dslFixtura
                .fetchValue("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion)
                .toString();
    }

    private String saldos() {
        return dslFixtura
                .fetchValue(
                        "SELECT saldo_disponible || '/' || saldo_retenido FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                        cuenta)
                .toString();
    }

    private void vencer() {
        transaccion.execute(t -> retencionCU.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()))));
    }

    private void debitar() {
        transaccion.execute(t -> ejecucionCU.debitarInversion(
                new EntradaDebito("deb-" + retencion, retencion, Dinero.de("300.00", Moneda.BOB), Optional.of(usuario)),
                comoServicio("SERVICIO_INVERSIONES")));
    }

    private SalidaCierre liberar(String servicio) {
        return transaccion.execute(t -> liberacionCU.liberar(retencion, comoServicio(servicio)));
    }

    private static String codigoDe(org.assertj.core.api.ThrowableAssert.ThrowingCallable intento) {
        return catchThrowableOfType(ErrorDeNegocio.class, intento).codigo().valor();
    }

    @ParameterizedTest
    @ValueSource(ints = {29, 30, 31, 400})
    @DisplayName(
            "Dado un importe apartado para una inversión hace 29, 30 y 31 días · Cuando corre el vencimiento · Entonces sigue apartado, y se puede cobrar o liberar una sola vez")
    void noVence(int dias) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.retencion_saldo SET creada_en = now() - make_interval(days => ?) WHERE id = ?",
                dias,
                retencion);
        vencer();
        assertThat(estado()).isEqualTo("VIGENTE");
        assertThat(saldos()).isEqualTo("700.00/300.00");

        if (dias % 2 == 0) {
            debitar();
            debitar();
            assertThat(saldos()).isEqualTo("700.00/0.00");
            assertThat(codigoDe(() -> liberar("SERVICIO_INVERSIONES"))).isEqualTo("AP-CU13-03");
        } else {
            assertThat(liberar("SERVICIO_INVERSIONES").estado()).isEqualTo("LIBERADA");
            assertThat(liberar("SERVICIO_INVERSIONES").estado()).isEqualTo("LIBERADA");
            assertThat(saldos()).isEqualTo("1000.00/0.00");
            assertThat(codigoDe(this::debitar)).isEqualTo("AP-CU13-03");
        }
    }

    @Test
    @DisplayName(
            "Dado un importe apartado para una inversión · Cuando su titular quiere soltarlo · Entonces AP-CU13-05 y sigue apartado, e `inversiones` sí lo libera")
    void elTitularNoLaSuelta() {
        assertThat(codigoDe(() -> transaccion.execute(t -> retencionCU.liberar(retencion, contextoDe(usuario)))))
                .isEqualTo("AP-CU13-05");
        assertThat(codigoDe(() -> transaccion.execute(t -> retencionCU.ejecutar(retencion, contextoDe(usuario)))))
                .isEqualTo("AP-CU13-05");
        assertThat(codigoDe(() -> liberar("SERVICIO_ENTREGAS"))).isEqualTo("AP-CU13-09");
        assertThat(saldos()).isEqualTo("700.00/300.00");

        liberar("SERVICIO_INVERSIONES");
        assertThat(saldos()).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("concurrencia: cobrarla y liberarla a la vez, pasa una sola")
    void aLaVez() {
        for (int i = 0; i < 10; i++) {
            preparar();
            var cobro = CompletableFuture.runAsync(() -> catchThrowable(this::debitar));
            var vuelta = CompletableFuture.runAsync(() -> catchThrowable(() -> liberar("SERVICIO_INVERSIONES")));
            cobro.join();
            vuelta.join();
            assertThat(saldos()).isEqualTo("EJECUTADA".equals(estado()) ? "700.00/0.00" : "1000.00/0.00");
        }
    }

    @Test
    @DisplayName("rechaza: R-BIL-54, la base no la deja vencer, ponerle fecha ni soltarla a nombre de una persona")
    void laBase() {
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET expira_en = now() + interval '30 days' WHERE id = ?",
                        retencion)))
                .hasStackTraceContaining("ck_retencion_inversion_sin_vencimiento");
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET estado = 'VENCIDA' WHERE id = ?", retencion)))
                .hasStackTraceContaining("R-BIL-54");
        assertThat(catchThrowable(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET estado = 'LIBERADA', liberada_por = ? WHERE id = ?",
                        usuario,
                        retencion)))
                .hasStackTraceContaining("R-BIL-54");
        assertThat(estado()).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName("cuadre: la que ya existia con fecha la pierde al aplicar el esquema, y la regla la acepta")
    void lasDeAntes() throws Exception {
        String reglas =
                Files.readString(Path.of(System.getProperty("user.dir"), "../../sql/40_reglas/restricciones.sql"));
        int desde = reglas.indexOf("DO $$ BEGIN\n  UPDATE nucleo_financiero.retencion_saldo SET expira_en = NULL");
        String relleno = reglas.substring(desde, reglas.indexOf("END $$;", desde) + "END $$;".length());
        dslFixtura.transaction(t -> {
            var d = t.dsl();
            d.execute(
                    "ALTER TABLE nucleo_financiero.retencion_saldo DROP CONSTRAINT ck_retencion_inversion_sin_vencimiento");
            d.execute(
                    "UPDATE nucleo_financiero.retencion_saldo SET expira_en = now() + interval '1 day' WHERE id = ?",
                    retencion);
            d.execute(relleno);
            d.execute(
                    "ALTER TABLE nucleo_financiero.retencion_saldo ADD CONSTRAINT ck_retencion_inversion_sin_vencimiento"
                            + " CHECK (referencia_tipo IS DISTINCT FROM 'ORDEN_INVERSION' OR estado <> 'VIGENTE' OR expira_en IS NULL)");
        });
        assertThat(dslFixtura.fetchValue(
                        "SELECT expira_en FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion))
                .isNull();
        assertThat(estado()).isEqualTo("VIGENTE");
    }
}
