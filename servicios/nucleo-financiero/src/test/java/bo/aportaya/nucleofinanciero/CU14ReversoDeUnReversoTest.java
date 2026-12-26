package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 178 · R-BIL-53: ningun reverso se deshace, y el rechazo dice que hacer segun lo que era y si sigue en pie. */
class CU14ReversoDeUnReversoTest extends BaseDeReparto {

    private UUID pedir(UUID transaccion) {
        return conRolReal(() -> reversoCU.solicitar(
                        new EntradaReverso(
                                UUID.randomUUID().toString(),
                                transaccion,
                                "ERROR_OPERATIVO",
                                "se reverso por error la cuota"),
                        reversoCU.porComprobar(transaccion, operadorDe(fixtura.usuario())),
                        operadorDe(fixtura.usuario())))
                .solicitudId();
    }

    private UUID reversar(UUID transaccion) {
        UUID pedida = pedir(transaccion);
        return autorizar(pedida, transaccion);
    }

    private UUID autorizar(UUID solicitud, UUID transaccion) {
        return conRolReal(() -> reversoCU.autorizar(
                        solicitud,
                        reversoCU.porComprobar(transaccion, operadorDe(fixtura.usuario())),
                        operadorDe(fixtura.usuario())))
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
        assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> autorizar(vieja, reverso)))
                .hasMessageContaining(queHacer);
        // Dos autorizaciones a la vez: ninguna entra.
        var hilos = java.util.stream.Stream.generate(() -> java.util.concurrent.CompletableFuture.supplyAsync(
                        () -> org.assertj.core.api.Assertions.catchThrowable(() -> autorizar(vieja, reverso))))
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
        assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.reverso_transaccion SET transaccion_original_id = ? WHERE transaccion_reverso_id = ?",
                        reverso,
                        reverso)))
                .hasMessageContaining("R-BIL-53");
        assertThat(loMovido(quien)).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado el reverso de cualquier operación · Cuando se pide o se autoriza deshacerlo · Entonces se rechaza con AP-CU14-01, dice qué hacer y no se mueve nada")
    void noSeDeshace() {
        var quien = aporte("1000.00");
        var cuota = cobrado(quien, "100.00");
        procesar(cuota);
        seRechaza(quien, reversar(transaccion("aporte-cobrado:" + cuota.pagoId())), "pagar la cuota de nuevo");

        var otra = cobrado(quien, "100.00");
        procesar(otra);
        var reembolso = reembolso(otra, "100.00");
        conRolReal(() -> reembolsos.procesar(reembolso));
        seRechaza(
                quien,
                reversar(transaccion("reembolso-ejecutado:" + reembolso.reembolsoId())),
                "pedi el reembolso de nuevo");
    }

    @Test
    @DisplayName("rechaza · deshacer el reverso de cada tipo de movimiento que admite la base, y dice que hacer")
    void deCadaTipo() {
        String definicion = (String) dslFixtura.fetchValue(
                "SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'ck_transaccion_billetera_tipo'");
        var tipos = java.util.regex.Pattern.compile("'([A-Z0-9_]+)'")
                .matcher(definicion)
                .results()
                .map(m -> m.group(1))
                .filter(t -> !"REVERSO".equals(t))
                .toList();
        assertThat(tipos)
                .contains("RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "COMPRA_A_ALIADO", "ENTREGA_DE_FONDO", "INVERSION");

        for (String tipo : tipos) {
            conCadena(tipo, 1, reverso -> assertThat(catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(reverso)))
                    .as(tipo)
                    .hasMessageContaining("Un reverso no se deshace: registra la operacion de nuevo"));
        }
    }

    @Test
    @DisplayName(
            "rechaza · un reverso ya deshecho antes de la regla: la operacion sigue en pie y el texto no manda a repetirla")
    void unoYaDeshecho() {
        conCadena("APORTE_A_GRUPO", 2, reverso -> assertThat(
                        catchThrowableOfType(ErrorDeNegocio.class, () -> pedir(reverso)))
                .hasMessageContaining("la operacion original esta vigente")
                .hasMessageContaining("Operaciones"));
    }

    /** Una operacion de ese tipo con {@code reversos} encadenados, como la dejo una version anterior. Se borra al terminar. */
    private void conCadena(String tipo, int reversos, java.util.function.Consumer<UUID> con) {
        var ids = new java.util.ArrayList<UUID>();
        try {
            // Una transferencia sin asiento solo existe de antes de R-CTB-19.
            AntesDeLaRegla.hacer(dslFixtura, () -> {
                dslFixtura.transaction(x -> {
                    var t = org.jooq.impl.DSL.using(x);
                    t.execute("SET LOCAL session_replication_role = replica");
                    for (int i = 0; i <= reversos; i++) {
                        UUID id = UUID.randomUUID();
                        t.execute(
                                """
                            INSERT INTO nucleo_financiero.transaccion_billetera
                                (id, tipo, origen_tipo, origen_id, canal, monto_total, moneda, estado, clave_idempotencia, hash_registro)
                            VALUES (?, ?, 'AJUSTE', ?, 'API', 100, 'BOB', 'APLICADA', ?, 'sintetico')
                            """,
                                id,
                                i == 0 ? tipo : "REVERSO",
                                i == 0 ? UUID.randomUUID() : ids.get(i - 1),
                                "cadena-" + id);
                        ids.add(id);
                    }
                });
                return null;
            });
            con.accept(ids.get(reversos));
        } finally {
            dslFixtura.transaction(x -> {
                var t = org.jooq.impl.DSL.using(x);
                t.execute("SET LOCAL session_replication_role = replica");
                for (UUID id : ids) {
                    t.execute("DELETE FROM nucleo_financiero.transaccion_billetera WHERE id = ?", id);
                }
            });
        }
    }
}
