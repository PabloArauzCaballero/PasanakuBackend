package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.BilleteraNoDisponible;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.trabajos.ReintentoDePagos;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 y CU-167 · lo que queda a medias se termina solo, y una compra trabada no frena a las demas. PostgreSQL real. */
class CU139ComprasAMediasTest extends BaseDeCompras {

    private static String clave() {
        return UUID.randomUUID().toString();
    }

    private UUID retencionDe(Vista compra) {
        return dslFixtura
                .fetchOne("SELECT retencion_id FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, UUID.class);
    }

    private String motivo(UUID compraId) {
        return dslFixtura
                .fetchOne("SELECT motivo_cierre FROM publicidad.compra_a_aliado WHERE id = ?", compraId)
                .get(0, String.class);
    }

    private UUID idPorClave(String clave) {
        return dslFixtura
                .fetchOne("SELECT id FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave)
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("compensa: una entrega que nunca se puede pagar no frena a las que siguen y espera cada vez más")
    void unaTrabadaNoFrenaALasDemas() {
        nucleo.alPagar = Resultado.NO_DISPONIBLE;
        Vista trabada = comprar(clave(), oferta, "120.00");
        Vista sana = comprar(clave(), oferta, "120.00");
        for (Vista v : new Vista[] {trabada, sana}) {
            assertThatThrownBy(() -> confirmar(v, clave(), representante)).isInstanceOf(BilleteraNoDisponible.class);
        }
        nucleo.noSePaga.add(retencionDe(trabada)); // revienta con una excepcion que nadie espera
        nucleo.alPagar = Resultado.HECHO;
        adelanto = Duration.ofMinutes(2);
        cu139.retomar(500);
        assertThat(estado(sana.compraId())).isEqualTo("PAGADA");
        assertThat(estado(trabada.compraId())).isEqualTo("ENTREGA_CONFIRMADA");

        // Con intentos fallidos la espera crece: 1, 2, 4... minutos.
        int[] esperas = new int[3];
        for (int i = 0; i < 3; i++) {
            esperas[i] = contar(
                            "SELECT round(extract(epoch FROM proximo_intento_en - now()) / 60)::int FROM publicidad.compra_a_aliado WHERE id = ?",
                            trabada.compraId())
                    - (int) adelanto.toMinutes();
            adelanto = adelanto.plusMinutes(esperas[i] + 1);
            cu139.retomar(500);
        }
        assertThat(esperas).containsExactly(1, 2, 4);
        assertThat(contar("SELECT intentos_de_cierre FROM publicidad.compra_a_aliado WHERE id = ?", trabada.compraId()))
                .isEqualTo(4);
    }

    @Test
    @DisplayName("compensa: una compra que nunca supo si su saldo se apartó se cierra y devuelve la unidad")
    void pendienteSinRespuesta() {
        nucleo.alRetener = Resultado.NO_DISPONIBLE;
        String clave = clave();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        adelanto = Duration.ofDays(7);
        cu139.retomar(500);
        assertThat(estadoPorClave(clave))
                .as("la retencion todavia podria existir")
                .isEqualTo("PENDIENTE_RETENCION");
        adelanto = Duration.ofDays(9);
        cu139.retomar(500);
        assertThat(estadoPorClave(clave)).isEqualTo("RECHAZADA");
        assertThat(stockReservado(oferta)).isZero();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
    }

    @Test
    @DisplayName(
            "evento duplicado de liberación sobre una compra que nunca conoció su retención: la cierra una sola vez")
    void liberacionDeUnaPendiente() {
        nucleo.alRetener = Resultado.NO_DISPONIBLE;
        String clave = clave();
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(BilleteraNoDisponible.class);
        UUID id = idPorClave(clave);
        String evento = "{\"retencionId\":\"" + UUID.randomUUID() + "\",\"referenciaTipo\":\"COMPRA_A_ALIADO\","
                + "\"referenciaId\":\"" + id + "\"}";
        assertThat(consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento))
                .isTrue();
        assertThat(consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento))
                .isFalse();
        assertThat(estado(id)).isEqualTo("LIBERADA");
        assertThat(motivo(id)).isEqualTo("VENCIDA");
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: dos avisos de liberación a la vez, mientras núcleo contesta la compra: el stock vuelve una vez")
    void liberadaMientrasSeCompra() {
        String clave = clave();
        nucleo.enElMedio = () -> {
            UUID retencion = UUID.randomUUID();
            nucleo.retenciones.put(nucleo.clavesDeRetencion.getLast(), retencion);
            String aviso = "{\"retencionId\":\"" + retencion + "\",\"referenciaTipo\":\"COMPRA_A_ALIADO\","
                    + "\"referenciaId\":\"" + idPorClave(clave) + "\"}";
            var cerraron = java.util.stream.Stream.generate(() -> java.util.concurrent.CompletableFuture.supplyAsync(
                            () -> consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), aviso)))
                    .limit(2)
                    .toList();
            assertThat(cerraron.stream().filter(java.util.concurrent.CompletableFuture::join))
                    .hasSize(1);
        };
        assertThat(comprar(clave, oferta, "120.00").estado()).isEqualTo("LIBERADA");
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName("compensa: si el saldo se aparta cuando la compra ya se cerró, se devuelve en el momento")
    void apartadaTarde() {
        String clave = clave();
        nucleo.enElMedio = () -> dslFixtura.execute(
                "UPDATE publicidad.compra_a_aliado SET estado = 'RECHAZADA', motivo_cierre = 'SIN_RESPUESTA' WHERE clave_idempotencia = ? AND estado = 'PENDIENTE_RETENCION'",
                clave);
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00"))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThat(nucleo.liberaciones).containsExactlyElementsOf(nucleo.retenciones.values());
    }

    @Test
    @DisplayName(
            "concurrencia: con la cancelación pedida nadie confirma la entrega, y el motivo que queda es CANCELADA")
    void cancelarContraConfirmar() {
        Vista compra = comprar(clave(), oferta, "120.00");
        String codigo = codigoDe(compra);
        AtomicReference<Throwable> alConfirmar = new AtomicReference<>();
        nucleo.enElMedio = () -> {
            nucleo.enElMedio = () -> {};
            try {
                cu139.confirmarEntrega(compra.compraId(), codigo, clave(), contextoDe(representante));
            } catch (RuntimeException e) {
                alConfirmar.set(e);
            }
            consumidor.procesar(UUID.randomUUID(), UUID.randomUUID(), evento(compra)); // el aviso llega antes
        };
        assertThat(cu139.cancelar(compra.compraId(), clave(), contextoDe(comprador))
                        .estado())
                .isEqualTo("LIBERADA");
        assertThat(codigo(alConfirmar.get())).isEqualTo("AP-CU139-06");
        assertThat(motivo(compra.compraId())).isEqualTo("CANCELADA");
        assertThat(nucleo.pagos).isEmpty();
        assertThat(stockReservado(oferta)).isZero();
    }

    @Test
    @DisplayName("compensa: una cancelación pedida con núcleo caído la termina el trabajo programado")
    void cancelacionPendiente() {
        Vista compra = comprar(clave(), oferta, "120.00");
        nucleo.alLiberar = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() -> cu139.cancelar(compra.compraId(), clave(), contextoDe(comprador)))
                .isInstanceOf(BilleteraNoDisponible.class);
        assertThatThrownBy(() -> codigoDe(compra))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-06"));
        nucleo.alLiberar = Resultado.HECHO;
        adelanto = Duration.ofMinutes(2);
        cu139.retomar(500);
        assertThat(estado(compra.compraId())).isEqualTo("LIBERADA");
        assertThat(motivo(compra.compraId())).isEqualTo("CANCELADA");
    }

    @Test
    @DisplayName("rechaza núcleo la cancelación: la compra sigue RETENIDA y se puede entregar")
    void cancelacionRechazada() {
        Vista compra = comprar(clave(), oferta, "120.00");
        nucleo.alLiberar = Resultado.RECHAZADA;
        assertThatThrownBy(() -> cu139.cancelar(compra.compraId(), clave(), contextoDe(comprador)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        assertThat(confirmar(compra, clave(), representante).estado()).isEqualTo("PAGADA");
    }

    /** Entregada, con el pago como lo dejaba la version anterior ante cualquier rechazo de nucleo. */
    private Vista trabada() {
        Vista compra = comprar(clave(), oferta, "120.00");
        nucleo.alPagar = Resultado.RECHAZADA;
        assertThatThrownBy(() -> confirmar(compra, clave(), representante))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU139-10"));
        dslFixtura.execute(
                "UPDATE publicidad.compra_a_aliado SET motivo_cierre = 'RECHAZADA' WHERE id = ?", compra.compraId());
        adelanto = Duration.ofMinutes(2);
        return compra;
    }

    @Test
    @DisplayName(
            "concurrencia: una compra trabada en PAGO_FALLIDO se paga una sola vez aunque la retomen varios a la vez")
    void pagoFallidoSeCompletaUnaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            adelanto = Duration.ZERO;
            Vista compra = trabada();
            nucleo.alPagar = Resultado.HECHO;
            int stock = stockReservado(oferta);
            var listo = new java.util.concurrent.CountDownLatch(1);
            var hilos = java.util.concurrent.Executors.newFixedThreadPool(4);
            var tareas = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 3; i++) {
                tareas.add(hilos.submit(() -> {
                    listo.await();
                    return cu139.retomar(500);
                }));
            }
            tareas.add(hilos.submit(() -> {
                listo.await();
                return cu139.confirmarEntrega(compra.compraId(), null, clave(), contextoDe(representante));
            }));
            listo.countDown();
            for (var t : tareas) {
                t.get();
            }
            hilos.shutdown();
            UUID retencion = retencionDe(compra);
            assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
            assertThat(dslFixtura
                            .fetchOne(
                                    "SELECT transaccion_pago_id FROM publicidad.compra_a_aliado WHERE id = ?",
                                    compra.compraId())
                            .get(0, UUID.class))
                    .isEqualTo(nucleo.pagos.get(retencion));
            assertThat(stockReservado(oferta)).isEqualTo(stock);
        }
        assertThat(nucleo.pagos).hasSize(5);
    }

    @Test
    @DisplayName(
            "reintento de un pago que núcleo hizo y cuya respuesta se perdió: queda PAGADA con la transacción original")
    void respuestaPerdida() {
        Vista compra = comprar(clave(), oferta, "120.00");
        nucleo.pagaYSePierdeLaRespuesta = true;
        assertThatThrownBy(() -> confirmar(compra, clave(), representante)).isInstanceOf(BilleteraNoDisponible.class);
        UUID original = nucleo.pagos.get(retencionDe(compra));
        nucleo.pagaYSePierdeLaRespuesta = false;
        adelanto = Duration.ofMinutes(2);
        cu139.retomar(500);
        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(nucleo.pagos.get(retencionDe(compra))).isEqualTo(original);
    }

    @Test
    @DisplayName("rechaza reintentar solo un pago que núcleo negó por una regla: queda para una persona")
    void rechazoDefinitivo() {
        Vista compra = trabada();
        cu139.retomar(500); // la de antes se prueba una vez, y nucleo la vuelve a negar
        assertThat(motivo(compra.compraId())).isEqualTo("PAGO_RECHAZADO");
        var metricas = new SimpleMeterRegistry();
        new ReintentoDePagos(cu139, metricas).medir();
        assertThat(metricas.get("aportaya.publicidad.compras.trabadas").gauge().value())
                .isEqualTo(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE estado = 'PAGO_FALLIDO' OR (estado = 'ENTREGA_CONFIRMADA' AND COALESCE(entregada_en, actualizada_en) <= now() + make_interval(secs => ?) - interval '10 minutes') OR (estado = 'RETENIDA' AND cancelacion_pedida_en <= now() + make_interval(secs => ?) - interval '10 minutes') OR (estado = 'PENDIENTE_RETENCION' AND intentos_de_cierre >= 3)",
                        (double) adelanto.toSeconds(),
                        (double) adelanto.toSeconds()))
                .isPositive();
        int pedidos = nucleo.clavesDePago.size();
        adelanto = Duration.ofHours(5);
        cu139.retomar(500);
        assertThat(nucleo.clavesDePago).hasSize(pedidos);
        assertThat(estado(compra.compraId())).isEqualTo("PAGO_FALLIDO");
    }
}
