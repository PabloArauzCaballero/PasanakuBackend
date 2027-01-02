package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 · restringir y pagar a la vez, y personas con mas de una restriccion. Datos sinteticos. */
class CU27RestriccionesYPagoTest extends BaseDePagoDeRestringido {

    /** Una segunda fila vigente, como las que la tabla admite; con {@code conOrigen} en falso no es de cobranza. */
    private UUID otraFila(Puesta p, boolean conOrigen) {
        UUID id = dslFixtura
                .fetchOne(
                        """
                        INSERT INTO garantia.lista_restriccion_interna
                            (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
                        SELECT usuario_id, registro_origen_id, motivo, 'VETADO', monto_adeudado, incluido_en
                          FROM garantia.lista_restriccion_interna WHERE id = ?
                        RETURNING id
                        """,
                        p.restriccionId())
                .get(0, UUID.class);
        if (!conOrigen) {
            dslFixtura.execute(
                    "UPDATE garantia.lista_restriccion_interna SET registro_origen_id = NULL WHERE id = ?", id);
        }
        return id;
    }

    private Resultado pagarTodo(UUID usuario) {
        return pagar(vuelta(cuotas(usuario).getFirst(), UUID.randomUUID(), "800.00"));
    }

    private int vigentesDe(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE usuario_id = ? AND retirado_en IS NULL",
                usuario);
    }

    private int levantamientos(UUID restriccionId) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.restriccion_levantada' AND agregado_id = ?
                """,
                restriccionId);
    }

    @Test
    @DisplayName(
            "Dado un restringido con dos restricciones vigentes por deuda · Cuando paga todo · Entonces el pago entra y se levantan las dos")
    void dosVigentes() {
        Puesta p = restringido();
        UUID otra = otraFila(p, true);
        assertThat(loQueVe(p.usuario()).nivel()).isEqualTo("VETADO");
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isTrue();

        assertThat(pagarTodo(p.usuario())).isEqualTo(Resultado.ABONADO);

        assertThat(vigentesDe(p.usuario())).isZero();
        assertThat(levantamientos(p.restriccionId())).isEqualTo(1);
        assertThat(levantamientos(otra)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido que además tiene una restricción de otro origen · Cuando paga todo · Entonces el pago entra, se levanta solo la de su deuda y la otra sigue")
    void otroOrigen() {
        Puesta p = restringido();
        UUID ajena = otraFila(p, false);
        assertThat(loQueVe(p.usuario()).pagarLaLevanta()).isFalse();

        assertThat(pagarTodo(p.usuario())).isEqualTo(Resultado.ABONADO);

        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(sinLevantar(ajena)).isEqualTo(1);
        assertThat(levantamientos(ajena)).isZero();
        assertThat(loQueVe(p.usuario()).vigente()).isTrue();
        boolean puede = Boolean.TRUE.equals(
                transaccion.execute(t -> restriccionCU.puede(p.usuario(), "CREAR_GRUPO", p.gestor())));
        assertThat(puede).isFalse();
    }

    @Test
    @DisplayName("Dado un restringido con una deuda castigada · Cuando paga la otra · Entonces sigue restringido")
    void conDeudaCastigada() {
        Puesta p = conDosDeudas();
        dslFixtura.execute(
                "UPDATE garantia.deuda_participante SET estado = 'CASTIGADA' WHERE usuario_id = ? AND saldo_actual = 250",
                p.usuario());

        assertThat(pagarTodo(p.usuario())).isEqualTo(Resultado.ABONADO);

        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido con un importe sin confirmar · Cuando paga la deuda registrada · Entonces sigue restringido")
    void sinConfirmar() {
        Puesta p = restringido(false);
        segundaDeuda(p);
        dslFixtura.execute(
                """
                INSERT INTO garantia.historial_estado_incumplimiento
                    (id, registro_id, estado_anterior, estado_nuevo, motivo, es_automatico, fecha_hora)
                SELECT gen_random_uuid(), registro_origen_id, 'NOTIFICADO', 'SUBSANADO', 'cerrado', true, now()
                  FROM garantia.lista_restriccion_interna WHERE id = ?
                """,
                p.restriccionId());

        assertThat(pagar(vuelta(cuotas(p.usuario()).getFirst(), UUID.randomUUID(), "250.00")))
                .isEqualTo(Resultado.ABONADO);

        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una deuda ya pagada · Cuando se intenta restringir · Entonces se rechaza y no queda restricción")
    void yaPagada() {
        Deudor d = deudor(true);
        pagarTodo(d.usuario());

        assertThatThrownBy(() -> restringir(d.expedienteId(), d.gestor()))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya esta pagada");

        assertThat(vigentesDe(d.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "Dado un deudor sin restricción · Cuando se lo restringe mientras se acredita su último pago · Entonces no queda restringido")
    void restringirYPagarALaVez() {
        for (int vez = 0; vez < 10; vez++) {
            Deudor d = deudor(true);
            var ultimo = vuelta(cuotas(d.usuario()).getFirst(), UUID.randomUUID(), "800.00");

            var restriccion = CompletableFuture.runAsync(() -> {
                try {
                    restringir(d.expedienteId(), d.gestor());
                } catch (ErrorDeNegocio yaNoDebe) {
                    assertThat(yaNoDebe).hasMessageContaining("ya esta pagada");
                }
            });
            CompletableFuture.allOf(restriccion, CompletableFuture.runAsync(() -> pagar(ultimo)))
                    .join();

            assertThat(vigentesDe(d.usuario())).isZero();
        }
    }

    @Test
    @DisplayName(
            "Dado un deudor con dos expedientes firmes · Cuando se lo restringe por los dos a la vez · Entonces queda una sola restricción vigente")
    void dosExpedientesALaVez() {
        for (int vez = 0; vez < 10; vez++) {
            Deudor d = deudor(true);
            UUID otro = segundaDeuda(new Puesta(d.usuario(), null, d.gestor()));

            CompletableFuture.allOf(
                            CompletableFuture.runAsync(() -> restringir(d.expedienteId(), d.gestor())),
                            CompletableFuture.runAsync(() -> restringir(otro, d.gestor())))
                    .join();

            assertThat(vigentesDe(d.usuario())).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "Dado un restringido · Cuando se lo levanta a mano mientras se acredita su último pago · Entonces el pago entra y se levanta una sola vez")
    void aManoYPagoALaVez() {
        for (int vez = 0; vez < 10; vez++) {
            Puesta p = restringido();
            var ultimo = vuelta(cuotas(p.usuario()).getFirst(), UUID.randomUUID(), "800.00");

            var pago = CompletableFuture.supplyAsync(() -> pagar(ultimo));
            CompletableFuture.allOf(pago, CompletableFuture.runAsync(() -> levantar(p.restriccionId(), p.gestor())))
                    .join();

            assertThat(pago.join()).isEqualTo(Resultado.ABONADO);
            assertThat(sinLevantar(p.restriccionId())).isZero();
            assertThat(levantamientos(p.restriccionId())).isEqualTo(1);
        }
    }
}
