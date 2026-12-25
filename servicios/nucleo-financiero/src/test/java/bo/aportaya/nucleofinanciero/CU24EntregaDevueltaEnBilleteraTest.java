package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Salida;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El banco devuelve una entrega: la plata vuelve a la billetera del grupo junto con el contra-asiento, y el pago nuevo la saca
 * otra vez. Los dos avisos viajan por temas distintos y pueden llegar en cualquier orden. Datos sinteticos.
 */
class CU24EntregaDevueltaEnBilleteraTest extends BaseDeEntregas {

    private static EventoRecibido pago(UUID entrega, UUID grupo, int numero, String neto, String alFondo) {
        var evento = entrega(entrega, grupo, neto, alFondo);
        ((ObjectNode) evento.carga()).put("numeroDePago", numero);
        return evento;
    }

    /** Las partidas del pago con debe y haber intercambiados, como {@code AsientoDeEntrega.inverso()} de entregas. */
    private static EventoRecibido devolucion(UUID entrega, UUID grupo, int numero, String neto, String alFondo) {
        ObjectNode carga = pago(entrega, grupo, numero, neto, alFondo).carga().deepCopy();
        carga.at("/asiento/partidas").forEach(p -> {
            String debe = p.get("debe").asText();
            ((ObjectNode) p).put("debe", p.get("haber").asText()).put("haber", debe);
        });
        return new EventoRecibido(UUID.randomUUID(), ReversarConBilletera.EVENTO, UUID.randomUUID(), carga);
    }

    private static Salida devolver(EventoRecibido e) {
        return conRolReal(() -> devueltas.procesar(e));
    }

    /** Lo que el mayor dice que hay en el pozo por esa entrega: cero si todo lo que salio volvio. */
    private static BigDecimal netoEnElMayor(UUID entrega) {
        return dsl.fetchOne(
                        """
                        SELECT COALESCE(SUM(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_tipo = 'ENTREGA' AND a.origen_id = ? AND c.codigo = ?""",
                        entrega,
                        MAPEO.get("POZO_GRUPO.BOB"))
                .get(0, BigDecimal.class);
    }

    private void quedan(Aporte a, String enElGrupo) {
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo(enElGrupo);
    }

    @Test
    @DisplayName(
            "Dado un evento de entrega devuelta por el banco · Cuando se consume · Entonces nace el contra-asiento y la plata vuelve a la billetera del grupo, una sola vez")
    void devolucionYPagoNuevo() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var primero = pago(id, a.grupo(), 1, "500.00", "0.00");
        entregar(primero);
        quedan(a, "0.00");

        var aviso = devolucion(id, a.grupo(), 1, "500.00", "0.00");
        var devuelta = devolver(aviso);
        assertThat(devuelta.resultado()).isEqualTo(Resultado.APLICADA);
        quedan(a, "500.00");
        assertThat(netoEnElMayor(id)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.asiento_contable r ON r.id = t.asiento_contable_id WHERE t.id = ? AND t.tipo = 'REVERSO' AND t.grupo_id = ? AND r.asiento_reversa_id IS NOT NULL",
                        devuelta.transaccionId().orElseThrow(),
                        a.grupo()))
                .isEqualTo(1);

        // Repetida, con el mismo mensaje y con otro; y el pago viejo otra vez, tambien con otro mensaje.
        var otroMensaje = devolucion(id, a.grupo(), 1, "500.00", "0.00");
        assertThat(devolver(aviso).resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(devolver(otroMensaje).resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(marcas(otroMensaje.eventoId())).isEqualTo(1);
        assertThat(entregar(primero).resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(entregar(pago(id, a.grupo(), 1, "500.00", "0.00")).resultado())
                .isEqualTo(Resultado.YA_APLICADA);
        quedan(a, "500.00");
        assertThat(asientosDe(id)).isEqualTo(2);
        assertThat(sinBilletera(HechoConBilletera.ENTREGA))
                .doesNotContain(devuelta.asientoId().orElseThrow());

        var segundo = pago(id, a.grupo(), 2, "500.00", "0.00");
        assertThat(entregar(segundo).resultado()).isEqualTo(Resultado.APLICADA);
        assertThat(entregar(segundo).resultado()).isEqualTo(Resultado.YA_APLICADA);
        assertThat(entregar(primero).resultado()).isEqualTo(Resultado.YA_APLICADA);
        quedan(a, "0.00");
        assertThat(netoEnElMayor(id)).isEqualByComparingTo("-500.00");
        assertThat(asientosDe(id)).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "Dado el pago nuevo de una entrega cuya devolución todavía no llegó · Cuando se consume · Entonces se rechaza con AP-CU24-06 sin marca, y entra al reintentar cuando la devolución ya está")
    void elPagoNuevoSeAdelanta() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var segundo = pago(id, a.grupo(), 2, "500.00", "0.00");
        assertThat(codigo(catchThrowable(() -> entregar(segundo)))).isEqualTo("AP-CU24-06");
        entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));

        assertThat(codigo(catchThrowable(() -> entregar(segundo)))).isEqualTo("AP-CU24-06");
        assertThat(marcas(segundo.eventoId())).isZero();

        devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"));
        assertThat(entregar(segundo).resultado()).isEqualTo(Resultado.APLICADA);
        quedan(a, "0.00");
        assertThat(asientosDe(id)).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolución antes que el pago se rechaza sin marcarse (AP-CU24-06); la del segundo pago no deshace el primero")
    void laDevolucionSeAdelanta() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        var aviso = devolucion(id, a.grupo(), 1, "500.00", "0.00");
        assertThat(codigo(catchThrowable(() -> devolver(aviso)))).isEqualTo("AP-CU24-06");
        assertThat(marcas(aviso.eventoId())).isZero();

        entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));
        var delSegundo = devolucion(id, a.grupo(), 2, "500.00", "0.00");
        assertThat(codigo(catchThrowable(() -> devolver(delSegundo)))).isEqualTo("AP-CU24-06");
        quedan(a, "0.00");

        assertThat(devolver(aviso).resultado()).isEqualTo(Resultado.APLICADA);
        quedan(a, "500.00");
    }

    @Test
    @DisplayName(
            "compensa: una entrega que repuso el fondo vuelve entera; si el fondo ya usó su parte, no queda a medias (AP-CU12-01)")
    void conReposicionDelFondo() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        entregar(pago(id, a.grupo(), 1, "450.00", "50.00"));
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("50.00");

        entregar(cobertura(UUID.randomUUID(), a.grupo(), "50.00"));
        var aviso = devolucion(id, a.grupo(), 1, "450.00", "50.00");
        assertThat(codigo(catchThrowable(() -> devolver(aviso)))).isEqualTo("AP-CU12-01");
        assertThat(asientosDe(id)).as("ni contra-asiento ni movimiento").isEqualTo(1);
        assertThat(marcas(aviso.eventoId())).isZero();
        quedan(a, "50.00");

        alFondo(a, "50.00");
        assertThat(devolver(aviso).resultado()).isEqualTo(Resultado.APLICADA);
        quedan(a, "550.00");
        assertThat(saldoDelFondo(a.grupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "compensa: devuelta una entrega vieja, asentada y sin movimiento: queda el contra-asiento y la billetera, que nunca bajó, no sube")
    void deUnaQueNuncaMovioLaBilletera() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        UUID asiento = soloAsentar(entrega(id, a.grupo(), "500.00", "0.00"));

        assertThat(devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00")).resultado())
                .isEqualTo(Resultado.SIN_MOVIMIENTO);

        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).doesNotContain(asiento);
        assertThat(conRolReal(() -> entregas.completar(HechoConBilletera.ENTREGA, asiento))
                        .resultado())
                .isEqualTo(Resultado.YA_APLICADA);
        quedan(a, "500.00");
        assertThat(netoEnElMayor(id)).isZero();
    }

    @Test
    @DisplayName(
            "cuadre: el pago nuevo asentado sin movimiento aparece como faltante aunque el primero, ya devuelto, sí lo tuviera, y se completa")
    void elSegundoPagoSeCompleta() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));
        devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"));
        UUID segundo = soloAsentar(pago(id, a.grupo(), 2, "500.00", "0.00"));

        assertThat(sinBilletera(HechoConBilletera.ENTREGA)).contains(segundo);
        assertThat(conRolReal(() -> entregas.completar(HechoConBilletera.ENTREGA, segundo))
                        .resultado())
                .isEqualTo(Resultado.APLICADA);
        quedan(a, "0.00");
    }

    @Test
    @DisplayName(
            "rechaza una devolución que no es el inverso exacto (AP-CU24-05) y un número de pago ilegible (AP-CU24-07)")
    void loQueNoCierra() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));

        assertThat(codigo(catchThrowable(() -> devolver(devolucion(id, a.grupo(), 1, "499.99", "0.00")))))
                .isEqualTo("AP-CU24-05");
        for (int malo : List.of(0, -1)) {
            assertThat(codigo(catchThrowable(() -> devolver(devolucion(id, a.grupo(), malo, "500.00", "0.00")))))
                    .isEqualTo("AP-CU24-07");
        }
        quedan(a, "0.00");
    }

    @Test
    @DisplayName(
            "concurrencia: la misma devolución por ocho mensajes a la vez vuelve una sola vez, y el pago nuevo sale una sola vez")
    void ochoALaVez() {
        var a = conPozo("500.00");
        UUID id = UUID.randomUUID();
        entregar(pago(id, a.grupo(), 1, "500.00", "0.00"));

        assertThat(aLaVez(() -> devolver(devolucion(id, a.grupo(), 1, "500.00", "0.00"))))
                .containsOnlyOnce(Resultado.APLICADA);
        quedan(a, "500.00");
        assertThat(aLaVez(() -> entregar(pago(id, a.grupo(), 2, "500.00", "0.00"))))
                .containsOnlyOnce(Resultado.APLICADA);
        quedan(a, "0.00");
        assertThat(asientosDe(id)).isEqualTo(3);
    }

    private static List<Resultado> aLaVez(java.util.function.Supplier<Salida> accion) {
        var tareas = IntStream.range(0, 8)
                .mapToObj(i -> CompletableFuture.supplyAsync(accion))
                .toList();
        return tareas.stream().map(t -> t.join().resultado()).toList();
    }
}
