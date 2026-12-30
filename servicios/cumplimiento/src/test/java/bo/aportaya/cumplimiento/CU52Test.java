package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaProrroga;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 · Atender un reclamo en plazo. */
class CU52Test extends BaseDeReclamoCU52 {

    @Test
    @DisplayName(
            "Dado un reclamo ingresado un lunes · Cuando se registra · Entonces plazo_respuesta queda guardado a 5 días hábiles y no se recalcula luego")
    void criterio1() {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo("18.00"), ctx));

        assertThat(salida.diasHabilesPlazo()).isEqualTo(5);
        // Guardado, no derivado: si se recalculara, un feriado nuevo movería el plazo
        // que ya se le prometio al cliente.
        var guardado = dslFixtura.fetchOne(
                "SELECT plazo_respuesta, dias_habiles_plazo FROM cumplimiento.reclamo_cliente WHERE id = ?",
                salida.reclamoId());
        assertThat(guardado.get("plazo_respuesta", OffsetDateTime.class)).isEqualTo(salida.plazoRespuesta());
        assertThat(guardado.get("dias_habiles_plazo", Short.class)).isEqualTo((short) 5);
        // Y la conservacion a diez años queda desde el ingreso (R-CON-05).
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.reclamo_cliente
                         WHERE id = ? AND conservar_hasta >= (fecha_ingreso + interval '10 years')::date
                        """,
                        salida.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reclamo que requiere prórroga · Cuando se comunica al cliente dentro de los 5 días · Entonces plazo_prorrogado_hasta no excede 10 días hábiles")
    void criterio2() {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo("18.00"), ctx));
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);

        transaccion.execute(t -> {
            reclamoCU.prorrogar(
                    new EntradaProrroga(
                            salida.reclamoId(), salida.plazoRespuesta().plusDays(4), ahora, null, null),
                    ctx);
            return null;
        });

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.reclamo_cliente
                         WHERE id = ? AND plazo_prorrogado_hasta <= fecha_ingreso + interval '10 days'
                           AND prorroga_comunicada_al_cliente_en IS NOT NULL
                        """,
                        salida.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un reclamo con resultado FAVORABLE y monto reclamado de Bs 18 · Cuando se intenta cerrar sin devolución asociada · Entonces el cierre se rechaza")
    void criterio3() {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo("18.00"), ctx));

        // R-CON-04: darle la razon a alguien y no devolverle la plata es darsela de
        // mentira.
        assertThatThrownBy(() -> transaccion.execute(t -> respuestaCU.responder(
                        new EntradaRespuesta(salida.reclamoId(), "FAVORABLE", "Tenia razon", null), atiende)))
                .hasMessageContaining("exige la devolucion");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE id = ? AND estado <> 'CERRADO'",
                        salida.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: la misma clave de idempotencia dos veces devuelve la misma respuesta y un solo efecto")
    void reintento() {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo(null), ctx));
        var respuesta = new EntradaRespuesta(salida.reclamoId(), "DESFAVORABLE", "El cobro esta en el tarifario", null);

        var primera = transaccion.execute(t -> respuestaCU.responder(respuesta, atiende));
        // Backoffice carril A · H3: el reintento identico del mismo responsable es el recibo de antes,
        // no un error (antes lanzaba "ya estaba cerrado", contra lo que dice el nombre de esta prueba).
        var repetida = transaccion.execute(t -> respuestaCU.responder(respuesta, atiende));
        assertThat(repetida).isEqualTo(primera);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.reclamo_respondido' AND agregado_id = ?
                        """,
                        salida.reclamoId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE id = ? AND estado = 'CERRADO'",
                        salida.reclamoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos transacciones sobre el mismo agregado, una gana y nunca hay doble efecto")
    void concurrencia() throws Exception {
        var salida = transaccion.execute(t -> reclamoCU.ingresar(reclamo(null), ctx));
        // Dos respuestas DISTINTAS a la vez: una gana y la otra es AP-CU52-06. Dos identicas ya no chocan
        // (son el mismo recibo, CU52RespuestaTest): para seguir probando el conflicto, difieren en el texto.
        var respuestas = java.util.List.of(
                new EntradaRespuesta(salida.reclamoId(), "DESFAVORABLE", "El cobro esta en el tarifario", null),
                new EntradaRespuesta(salida.reclamoId(), "DESFAVORABLE", "El cobro figura en el tarifario", null));
        var turno = new java.util.concurrent.atomic.AtomicInteger();

        var barrera = new java.util.concurrent.CyclicBarrier(2);
        var errores = java.util.Collections.synchronizedList(new java.util.ArrayList<Throwable>());
        Runnable intento = () -> {
            try {
                var respuesta = respuestas.get(turno.getAndIncrement());
                barrera.await();
                transaccion.execute(t -> respuestaCU.responder(respuesta, atiende));
            } catch (Exception e) {
                errores.add(e);
            }
        };
        var uno = new Thread(intento);
        var dos = new Thread(intento);
        uno.start();
        dos.start();
        uno.join();
        dos.join();

        assertThat(errores).hasSize(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.evento_dominio
                         WHERE tipo = 'cumplimiento.reclamo_respondido' AND agregado_id = ?
                        """,
                        salida.reclamoId()))
                .isEqualTo(1);
    }
}
