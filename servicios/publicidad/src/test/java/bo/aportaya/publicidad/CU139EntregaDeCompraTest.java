package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.CompraNoEncontrada;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-139 · despues de retener (CORR-C H5.S1.M3): el aliado confirma (BOLA), la carrera contra el vencimiento, el evento
 * {@code retencion_liberada} repetido y la cancelacion, contra PostgreSQL real y el doble declarado de nucleo.
 */
class CU139EntregaDeCompraTest extends BaseDeCompras {

    // ------------------------------------------------------------------ confirmar entrega

    @Test
    @DisplayName(
            "Dada una compra RETENIDA · Cuando el aliado dueño confirma la entrega · Entonces núcleo genera un solo asiento cuadrado y la compra queda PAGADA")
    void confirmarEntrega() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        String clave = UUID.randomUUID().toString();
        Vista pagada = confirmar(compra, clave, representante);
        Vista otra = confirmar(compra, clave, representante);

        assertThat(pagada.estado()).isEqualTo("PAGADA");
        assertThat(otra.estado()).isEqualTo("PAGADA");
        assertThat(nucleo.orden).containsExactly("retener", "marcar", "pagar");
        assertThat(nucleo.pagos).hasSize(1);
        assertThat(stockReservado(oferta)).as("vendida: la unidad no vuelve").isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una compra de otra persona o de otro aliado · Cuando alguien ajeno intenta confirmarla o cancelarla · Entonces recibe 404 y nada cambia")
    void soloElAliadoDuenoConfirma() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID otroSocio = fixtura.socio("ACTIVO");
        UUID deOtroSocio = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES (gen_random_uuid(), ?, ?, 'ACTIVO', 'ADMIN', ?, now())
                """,
                otroSocio,
                deOtroSocio,
                deOtroSocio);
        UUID revocado = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES (gen_random_uuid(), ?, ?, 'REVOCADO', 'ADMIN', ?, now())
                """,
                socio,
                revocado,
                revocado);
        for (UUID ajeno : List.of(comprador, fixtura.usuario(), deOtroSocio, revocado)) {
            assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), ajeno))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        }
        assertThatThrownBy(() ->
                        cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(representante)))
                .isInstanceOf(CompraNoEncontrada.class);
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.pagos).isEmpty();
    }

    @Test
    @DisplayName(
            "concurrencia: si el vencimiento liberó la retención antes del pago, AP-CU139-07, compra LIBERADA y stock devuelto una vez")
    void venceAntesDelPago() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alMarcar = BilleteraDeCompras.Resultado.YA_CERRADA;
        nucleo.alPagar = BilleteraDeCompras.Resultado.YA_CERRADA;
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-07"));
        assertThat(estado(compra.compraId())).isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();

        // Y el evento de liberacion que llega despues no devuelve el stock otra vez.
        boolean cerro = consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(compra));
        assertThat(cerro).isFalse();
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName(
            "reintento: con núcleo caído al pagar la compra queda ENTREGA_CONFIRMADA (503) y repetir termina el pago con la misma clave")
    void caidaAlPagar() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alPagar = BilleteraDeCompras.Resultado.NO_DISPONIBLE;
        String clave = UUID.randomUUID().toString();
        assertThatThrownBy(() -> confirmar(compra, clave, representante)).isInstanceOf(BilleteraNoDisponible.class);
        assertThat(estado(compra.compraId())).isEqualTo("ENTREGA_CONFIRMADA");

        nucleo.alPagar = BilleteraDeCompras.Resultado.HECHO;
        assertThat(confirmar(compra, clave, representante).estado()).isEqualTo("PAGADA");
        assertThat(nucleo.clavesDePago).hasSize(2).containsOnly(nucleo.clavesDePago.get(0));
    }

    // ------------------------------------------------------------------ liberacion (evento) y cancelacion

    @Test
    @DisplayName(
            "Dado el evento retencion_liberada de una compra · Cuando llega dos veces · Entonces la compra queda LIBERADA y el stock vuelve una sola vez")
    void eventoRepetido() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID eventoId = UUID.randomUUID();
        boolean primera = consumidor.procesar(eventoId, UUID.randomUUID(), evento(compra));
        boolean segunda = consumidor.procesar(eventoId, UUID.randomUUID(), evento(compra));
        boolean otroId = consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(compra));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
        assertThat(otroId).isFalse();
        assertThat(estado(compra.compraId())).isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();
        System.out.println("EVENTO | retencion_liberada x3 (2 con el mismo id) -> cerro=" + primera + "/" + segunda
                + "/" + otroId + " stock_reservado=" + stockReservado(oferta));
    }

    @Test
    @DisplayName(
            "Dada una compra RETENIDA cuya retención vence mientras el aliado confirma · Cuando corren las dos cosas a la vez · Entonces gana una sola y el stock vuelve como mucho una vez")
    void confirmarContraLiberacion() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
            int antes = stockReservado(oferta);
            var listo = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(2);
            Future<String> confirma = hilos.submit(() -> {
                listo.await();
                try {
                    return confirmar(compra, UUID.randomUUID().toString(), representante)
                            .estado();
                } catch (ErrorDeNegocio e) {
                    return e.codigo().valor();
                }
            });
            Future<Boolean> libera = hilos.submit(() -> {
                listo.await();
                return consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(compra));
            });
            listo.countDown();
            String c = confirma.get();
            boolean l = libera.get();
            hilos.shutdown();
            String fin = estado(compra.compraId());
            int devuelto = antes - stockReservado(oferta);
            assertThat(devuelto).isBetween(0, 1);
            assertThat(fin.equals("LIBERADA")).isEqualTo(devuelto == 1);
            System.out.println("CARRERA | vuelta " + vuelta + " confirmar=" + c + " liberacion=" + l + " final=" + fin
                    + " stock devuelto=" + devuelto);
        }
    }

    @Test
    @DisplayName(
            "compensa: el comprador cancela una compra RETENIDA, queda LIBERADA y el stock vuelve; otra persona recibe 404")
    void cancelar() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThatThrownBy(() ->
                        cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(fixtura.usuario())))
                .isInstanceOf(CompraNoEncontrada.class);
        String clave = UUID.randomUUID().toString();
        assertThat(cu139.cancelar(compra.compraId(), clave, contextoDe(comprador))
                        .estado())
                .isEqualTo("LIBERADA");
        assertThat(cu139.cancelar(compra.compraId(), clave, contextoDe(comprador))
                        .estado())
                .isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();
        assertThat(nucleo.liberaciones).hasSize(1);
    }

    @Test
    @DisplayName("rechaza que el negocio confirme sin el código de quien compró (R-PUB-21), y no paga nada")
    void sinCodigoNoSeConfirma() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThatThrownBy(() -> cu139.confirmarEntrega(
                        compra.compraId(), null, UUID.randomUUID().toString(), contextoDe(representante)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU167-03"));
        assertThat(estado(compra.compraId())).isEqualTo("RETENIDA");
        assertThat(nucleo.pagos).isEmpty();
    }
}
