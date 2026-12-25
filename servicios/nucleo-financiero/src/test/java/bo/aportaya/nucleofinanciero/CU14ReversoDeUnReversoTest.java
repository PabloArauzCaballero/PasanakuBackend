package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 178 · {@code aportes} no sabe volver atras un reverso: el libro no lo deshace a medias. */
class CU14ReversoDeUnReversoTest extends BaseDeReparto {

    private UUID pedir(UUID transaccion) {
        return conRolReal(() -> reversoCU.solicitar(
                        new EntradaReverso(
                                UUID.randomUUID().toString(),
                                transaccion,
                                "ERROR_OPERATIVO",
                                "se reverso por error la cuota"),
                        operadorDe(fixtura.usuario())))
                .solicitudId();
    }

    private UUID reversar(UUID transaccion) {
        UUID pedida = pedir(transaccion);
        return conRolReal(() -> reversoCU.autorizar(pedida, operadorDe(fixtura.usuario())))
                .transaccionReversoId();
    }

    private static UUID transaccion(String clave) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave);
    }

    private String loMovido(Aporte quien) {
        return saldoDelLibro(quien.billetera()) + "|" + saldoDelLibro(quien.billeteraDelGrupo()) + "|"
                + dslFixtura.fetchValue("SELECT count(*) FROM nucleo_financiero.transaccion_billetera") + "|"
                + dslFixtura.fetchValue("SELECT count(*) FROM nucleo_financiero.asiento_contable") + "|"
                + dslFixtura.fetchValue(
                        "SELECT count(*) FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.transaccion_reversada'");
    }

    private void seRechaza(Aporte quien, UUID reverso, String queHacer) {
        String antes = loMovido(quien);
        var alPedir = catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(reverso));
        assertThat(alPedir.codigo().toString()).isEqualTo("AP-CU14-01");
        assertThat(alPedir).hasMessageContaining(queHacer);

        // Una solicitud de antes de esta regla: tampoco se puede autorizar.
        UUID vieja = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.solicitud_reverso
                    (id, transaccion_original_id, solicitada_por, clave_idempotencia, tipo, motivo, estado, solicitada_en)
                VALUES (?, ?, ?, ?, 'ERROR_OPERATIVO', 'pedida antes de la regla', 'SOLICITADA', now())
                """,
                vieja,
                reverso,
                fixtura.usuario(),
                "vieja-" + vieja);
        assertThat(catchThrowableOfType(
                        ErrorDeNegocio.class,
                        () -> conRolReal(() -> reversoCU.autorizar(vieja, operadorDe(fixtura.usuario())))))
                .hasMessageContaining(queHacer);
        // Dos autorizaciones a la vez: ninguna entra.
        var hilos = java.util.stream.Stream.generate(() -> java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> org.assertj.core.api.Assertions.catchThrowable(
                                () -> conRolReal(() -> reversoCU.autorizar(vieja, operadorDe(fixtura.usuario()))))))
                .limit(2)
                .toList();
        assertThat(hilos).allSatisfy(h -> assertThat(h.join()).hasMessageContaining(queHacer));
        // Y si alguien saltea el servicio, la base.
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.reverso_transaccion
                            (transaccion_original_id, autorizada_por, tipo, motivo, monto_reversado, estado)
                        VALUES (?, ?, 'ERROR_OPERATIVO', 'directo en la base', 100, 'EJECUTADO')
                        """,
                        reverso,
                        fixtura.usuario())))
                .hasMessageContaining("R-BIL-53");
        assertThat(loMovido(quien)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado el reverso de una cuota, o el de su reembolso · Cuando se pide o se autoriza deshacerlo · Entonces se rechaza con AP-CU14-01, dice qué hacer y no se mueve nada")
    void noSeDeshace() {
        var quien = aporte("1000.00");
        var cuota = cobrado(quien, "100.00");
        procesar(cuota);
        seRechaza(quien, reversar(transaccion("aporte-cobrado:" + cuota.pagoId())), "registra la cuota de nuevo");

        var otra = cobrado(quien, "100.00");
        procesar(otra);
        var reembolso = reembolso(otra, "100.00");
        conRolReal(() -> reembolsos.procesar(reembolso));
        seRechaza(
                quien,
                reversar(transaccion("reembolso-ejecutado:" + reembolso.reembolsoId())),
                "pedi el reembolso de nuevo");
    }
}
