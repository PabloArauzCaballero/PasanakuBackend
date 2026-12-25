package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-122 · el trabajo que vuelve a preguntar por lo que el aliado no contesto. */
class CU122OrdenesSinRespuestaTest extends BaseDeOrdenesSinRespuesta {

    private int consultasHechas(UUID orden) {
        return contar("select cantidad_consultas from inversiones.orden_inversion where id = ?", orden);
    }

    private String resultado(UUID orden) {
        return String.valueOf(
                dslFixtura.fetchValue("select ultimo_resultado from inversiones.orden_inversion where id = ?", orden));
    }

    @Test
    @DisplayName(
            "Dada una orden sin respuesta · Cuando corre el reloj · Entonces se consulta con espera creciente hasta una hora, sin dejar de insistir, y la persona ve que se esta confirmando")
    void esperaCreciente() {
        UUID orden = sinRespuesta();
        assertThat(reloj.consultar(sistema())).as("recien ordenada").isZero();

        int[] minutos = {1, 2, 4, 8, 16, 32, 60, 60, 60};
        for (int i = 0; i < minutos.length; i++) {
            pasan(Duration.ofMinutes(minutos[i]).minusSeconds(1));
            assertThat(reloj.consultar(sistema()))
                    .as("antes de la consulta %d", i + 1)
                    .isZero();
            pasan(Duration.ofSeconds(1));
            assertThat(reloj.consultar(sistema())).as("consulta %d", i + 1).isEqualTo(1);
        }
        assertThat(consultasHechas(orden)).isEqualTo(minutos.length);
        assertThat(resultado(orden)).isEqualTo("SIN_RESPUESTA");
        assertThat(cu122.ver(orden, ctx).mensaje()).startsWith("Estamos confirmando tu inversion");
        assertThat(saldos()).isEqualTo("4000.00/1000.00/5000.00");
    }

    @ParameterizedTest
    @ValueSource(ints = {29, 30, 31})
    @DisplayName(
            "Dada una orden sin respuesta hace 29, 30 o 31 dias · Cuando el aliado por fin confirma · Entonces se cobra y nace la inversion una sola vez")
    void contestaDespuesDeUnMes(int dias) {
        UUID orden = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        pasan(Duration.ofDays(dias));
        reloj.consultar(sistema());
        assertThat(estado(orden)).isEqualTo("INCIERTA");
        assertThat(saldos()).isEqualTo("4000.00/1000.00/5000.00");

        aliado.modo(AliadoDoble.Modo.NORMAL);
        pasan(Duration.ofHours(1));
        reloj.consultar(sistema());
        pasan(Duration.ofHours(2));
        assertThat(reloj.consultar(sistema())).as("resuelta, ya no se pregunta").isZero();

        assertThat(estado(orden)).isEqualTo("CONFIRMADA");
        assertThat(aliado.envios(orden)).isEqualTo(1);
        assertThat(saldos()).isEqualTo("4000.00/0.00/4000.00");
        assertThat(inversiones()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden que el aliado rechaza al volver a preguntarle · Cuando corre el reloj · Entonces se libera entera una sola vez")
    void rechazada() {
        UUID orden = sinRespuesta();
        aliado.modo(AliadoDoble.Modo.RECHAZA);
        pasan(Duration.ofMinutes(1));
        reloj.consultar(sistema());
        pasan(Duration.ofDays(1));
        assertThat(reloj.consultar(sistema())).isZero();
        assertThat(estado(orden)).isEqualTo("RECHAZADA");
        assertThat(saldos()).isEqualTo("5000.00/0.00/5000.00");
        assertThat(libro.veces("LIBERAR:" + orden)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza una confirmacion que no coincide: queda a la vista, sigue apartado y no frena a las demas")
    void unaQueNoCoincide() {
        aliado.distorsionDeMonto("0.01");
        UUID mala = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        aliado.distorsionDeMonto("0.00");
        UUID buena = orden(PRODUCTO_DPF, AliadoDoble.Modo.PERDIDA);
        aliado.modo(AliadoDoble.Modo.NORMAL);
        pasan(Duration.ofMinutes(1));

        assertThat(reloj.consultar(sistema())).isEqualTo(2);

        assertThat(resultado(mala)).isEqualTo("NO_COINCIDE");
        assertThat(estado(mala)).isEqualTo("INCIERTA");
        assertThat(estado(buena)).isEqualTo("CONFIRMADA");
        assertThat(saldos()).isEqualTo("3000.00/1000.00/4000.00");
    }

    @Test
    @DisplayName("rechaza mandar lo que no se envio mientras las inversiones estan cerradas; abiertas, lo manda")
    void apartadaSinEnviar() {
        UUID orden = sinRespuesta();
        dslFixtura.execute("update inversiones.orden_inversion set estado = 'RETENIDA' where id = ?", orden);
        aliado.modo(AliadoDoble.Modo.NORMAL);
        pasan(Duration.ofHours(2));

        assertThat(consultarCon(false).consultar(sistema())).isZero();
        assertThat(estado(orden)).isEqualTo("RETENIDA");
        assertThat(reloj.consultar(sistema())).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("CONFIRMADA");
    }

    @Test
    @DisplayName("concurrencia: varias replicas a la vez consultan cada orden una sola vez")
    void variasReplicas() {
        UUID[] ordenes = {sinRespuesta(), sinRespuesta(), sinRespuesta()};
        pasan(Duration.ofMinutes(1));
        CompletableFuture<?>[] vueltas = new CompletableFuture<?>[6];
        for (int i = 0; i < vueltas.length; i++) {
            vueltas[i] = CompletableFuture.runAsync(() -> reloj.consultar(sistema()));
        }
        CompletableFuture.allOf(vueltas).join();
        for (UUID orden : ordenes) {
            assertThat(consultasHechas(orden)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "rechaza por R-INV-11: la base no deja confirmar ni crear la inversion sin el cobro, ni cobrar y liberar la misma orden")
    void sinCobroNoHayInversion() {
        libro.fallarEn("debitar", true);
        UUID orden = orden(PRODUCTO_DPF, AliadoDoble.Modo.NORMAL);
        assertThat(estado(orden)).isEqualTo("POR_COBRAR");

        assertThat(rechazaLaBase("update inversiones.orden_inversion set estado = 'CONFIRMADA' where id = ?", orden))
                .contains("R-INV-11");
        assertThat(rechazaLaBase(
                        """
                        insert into inversiones.posicion_inversion (id, usuario_id, producto_inversion_id, version_condiciones_id,
                               orden_inversion_id, tipo, principal, moneda, fecha_constitucion, fecha_vencimiento, posicion_externa, estado, version)
                        select gen_random_uuid(), usuario_id, producto_inversion_id, version_condiciones_id, id, 'DPF', monto, moneda,
                               date '2026-10-12', date '2027-04-10', 'POS-DE-PRUEBA', 'ABIERTA', 0
                          from inversiones.orden_inversion where id = ?
                        """,
                        orden))
                .contains("R-INV-11");
        assertThat(rechazaLaBase(
                        """
                        insert into inversiones.instruccion_libro (id, origen_tipo, origen_id, tipo, usuario_id, cuenta_billetera_id, monto,
                               moneda, clave_idempotencia, estado, intentos)
                        select gen_random_uuid(), 'ORDEN', id, 'LIBERAR', usuario_id, cuenta_billetera_id, monto, moneda, 'LIBERAR:' || id,
                               'PENDIENTE', 0 from inversiones.orden_inversion where id = ?
                        """,
                        orden))
                .contains("uq_instruccion_libro_desenlace_de_orden");
    }

    @Test
    @DisplayName(
            "compensa: si el libro dice que falta saldo al cobrar, la orden no queda trabada: se reintenta y se cobra")
    void cobroRechazadoPorSaldo() {
        libro.fallarEn("saldo-al-debitar", true);
        UUID orden = orden(PRODUCTO_DPF, AliadoDoble.Modo.NORMAL);
        assertThat(estado(orden)).isEqualTo("POR_COBRAR");
        assertThat(inversiones()).isZero();

        libro.fallarEn("saldo-al-debitar", false);
        aplicador.reintentarPendientes(500, sistema());
        assertThat(estado(orden)).isEqualTo("CONFIRMADA");
        assertThat(saldos()).isEqualTo("4000.00/0.00/4000.00");
    }
}
