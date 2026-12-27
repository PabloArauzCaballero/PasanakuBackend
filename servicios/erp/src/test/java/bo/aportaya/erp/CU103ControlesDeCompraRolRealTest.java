package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaOrden;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-102 y CU-103 · Los controles de una compra, con el ROL REAL del servicio ({@code svc_erp}): la moneda del pago, el
 * tope de la orden y las dos personas. Cada control se prueba por el caso de uso y salteandolo, contra la base.
 */
class CU103ControlesDeCompraRolRealTest extends EscenarioDeFactura {

    private ContextoSesion solicitante;

    @BeforeEach
    void quienPide() {
        solicitante = contextoDe(fixtura.usuario());
    }

    /** {@code transaccion} ya entra con el rol del servicio (BaseDeErp, ADR-093). */
    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> casoDeUso.get());
    }

    private UUID ordenAprobada(String monto, String moneda) {
        var orden = comoServicio(() -> terceroCU.crearOrden(pedido(monto, moneda), solicitante));
        comoServicio(() -> terceroCU.aprobarOrden(orden.ordenId(), aprobador));
        return orden.ordenId();
    }

    private EntradaOrden pedido(String monto, String moneda) {
        String numero = "OC-" + UUID.randomUUID().toString().substring(0, 8);
        return new EntradaOrden(proveedor, null, numero, "Compra sintetica", new BigDecimal(monto), moneda);
    }

    private EntradaFactura contraOrden(UUID ordenId, String monto, String moneda) {
        var base = factura(monto, enPeriodo(1));
        return new EntradaFactura(
                proveedor,
                ordenId,
                null,
                base.numeroFactura(),
                base.emision(),
                base.vencimiento(),
                base.monto(),
                moneda,
                null,
                false);
    }

    private SalidaFactura registrar(EntradaFactura entrada) {
        return aprobada(entrada);
    }

    private int facturasDe(UUID ordenId) {
        return contar("SELECT count(*)::int FROM erp.factura_proveedor WHERE orden_compra_id = ?", ordenId);
    }

    @Test
    @DisplayName("rechaza por R-CTB-12: el pago va en la moneda de la factura")
    void rechazaPagoEnOtraMoneda() {
        UUID enDolares = facturaVieja("USD", cargador.usuarioId(), aprobador.usuarioId());
        var enBolivianos = new EntradaPago(
                enDolares, new BigDecimal("100.00"), "BOB", "TRANSFERENCIA", comprobante(), UUID.randomUUID());

        assertThatThrownBy(() -> comoServicio(() -> facturaCU.pagar(enBolivianos, tesoreria)))
                .hasMessageContaining("USD");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor
                            (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por)
                        VALUES (?, 100, 'BOB', 'TRANSFERENCIA', gen_random_uuid()::text, now(), ?)
                        """,
                        enDolares,
                        tesoreria.usuarioId()))
                .contains("R-CTB-12");
        assertThat(contar("SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?", enDolares))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dada una factura de antes en dólares, cuando Tesorería la paga en dólares, entonces se registra el pago aunque hoy se cargue solo en bolivianos")
    void unaViejaSePagaEnSuMoneda() {
        UUID enDolares = facturaVieja("USD", cargador.usuarioId(), aprobador.usuarioId());
        var pago = new EntradaPago(
                enDolares, new BigDecimal("40.00"), "USD", "TRANSFERENCIA", comprobante(), UUID.randomUUID());

        var salida = comoServicio(() -> facturaCU.pagar(pago, tesoreria));

        assertThat(salida.montoPagado()).isEqualByComparingTo("40.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ? AND moneda = 'USD' AND monto = 40",
                        enDolares))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND payload->>'moneda' = 'USD' AND agregado_id IN (SELECT id FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?)",
                        enDolares))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-CTB-12: una factura en otra moneda que la de su orden no se compara ni se registra")
    void rechazaFacturaEnOtraMonedaQueLaOrden() {
        UUID orden = ordenAprobada("100.00", "BOB");

        assertThatThrownBy(() -> registrar(contraOrden(orden, "100.00", "USD"))).hasMessageContaining("BOB");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, orden_compra_id, numero_factura, fecha_emision, fecha_vencimiento,
                             monto, moneda, monto_pagado, estado, registrada_por)
                        VALUES (?, ?, ?, current_date, current_date, 100, 'USD', 0, 'REGISTRADA', ?)
                        """,
                        proveedor,
                        orden,
                        "F-12-" + anio,
                        cargador.usuarioId()))
                .contains("R-CTB-12");
        assertThat(facturasDe(orden)).isZero();
    }

    @Test
    @DisplayName("rechaza por R-CTB-13: varias facturas contra una orden no superan juntas lo aprobado")
    void rechazaFacturasQueJuntasSuperanLaOrden() {
        UUID orden = ordenAprobada("1000.00", "BOB");
        registrar(contraOrden(orden, "600.00", "BOB"));

        assertThatThrownBy(() -> registrar(contraOrden(orden, "400.01", "BOB"))).hasMessageContaining("400.00");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, orden_compra_id, numero_factura, fecha_emision, fecha_vencimiento,
                             monto, moneda, monto_pagado, estado, registrada_por)
                        VALUES (?, ?, ?, current_date, current_date, 400.01, 'BOB', 0, 'REGISTRADA', ?)
                        """,
                        proveedor,
                        orden,
                        "F-13-" + anio,
                        aprobador.usuarioId()))
                .contains("R-CTB-13");

        // Limite: justo lo que queda, entra.
        registrar(contraOrden(orden, "400.00", "BOB"));
        assertThat(facturasDe(orden)).isEqualTo(2);
    }

    @Test
    @DisplayName("concurrencia: dos facturas simultaneas que juntas superan la orden, entra una sola (x10)")
    void dosFacturasSimultaneas() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 10; i++) {
                UUID orden = ordenAprobada("1000.00", "BOB");
                var entradas = List.of(contraOrden(orden, "700.00", "BOB"), contraOrden(orden, "700.00", "BOB"));
                var barrera = new CyclicBarrier(2);
                var entraron = new AtomicInteger();
                List<Future<?>> tareas = entradas.stream()
                        .<Future<?>>map(entrada -> hilos.submit(() -> {
                            barrera.await(30, TimeUnit.SECONDS);
                            registrar(entrada);
                            return entraron.incrementAndGet();
                        }))
                        .toList();
                for (Future<?> tarea : tareas) {
                    try {
                        tarea.get(30, TimeUnit.SECONDS);
                    } catch (java.util.concurrent.ExecutionException rechazo) {
                        assertThat(raizDe(rechazo)).as("repeticion %d", i).contains("300.00");
                    }
                }
                assertThat(entraron.get()).as("repeticion %d", i).isEqualTo(1);
                assertThat(facturasDe(orden)).as("repeticion %d", i).isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("rechaza por R-CTB-14: quien crea una orden de compra no la aprueba")
    void rechazaAprobarLaPropiaOrden() {
        var orden = comoServicio(() -> terceroCU.crearOrden(pedido("500.00", "BOB"), solicitante));

        assertThatThrownBy(() -> comoServicio(() -> terceroCU.aprobarOrden(orden.ordenId(), solicitante)))
                .hasMessageContaining("otra persona");
        assertThat(rechazaLaBase(
                        "UPDATE erp.orden_compra SET estado = 'APROBADA', aprobada_por = ? WHERE id = ?",
                        solicitante.usuarioId(),
                        orden.ordenId()))
                .contains("R-CTB-14");
        assertThat(comoServicio(() -> terceroCU.aprobarOrden(orden.ordenId(), aprobador))
                        .estado())
                .isEqualTo("APROBADA");
        // Aprobada, su importe es el tope de las facturas: no se mueve.
        assertThat(rechazaLaBase("UPDATE erp.orden_compra SET monto_total = 900 WHERE id = ?", orden.ordenId()))
                .contains("R-CTB-14");
        assertThat(rechazaLaBase("UPDATE erp.orden_compra SET moneda = 'USD' WHERE id = ?", orden.ordenId()))
                .contains("R-CTB-14");
    }

    @Test
    @DisplayName("rechaza por R-CTB-12: la base no admite una compra nueva en otra moneda que bolivianos")
    void compraNuevaEnOtraMoneda() {
        String orden =
                """
                INSERT INTO erp.orden_compra
                    (tercero_comercial_id, numero, descripcion, monto_total, moneda, estado, creada_por)
                VALUES (?, ?, 'Compra sintetica', 100, 'USD', 'BORRADOR', ?)
                """;
        assertThat(rechazaLaBase(
                        orden,
                        proveedor,
                        "OC-USD-" + UUID.randomUUID().toString().substring(0, 8),
                        solicitante.usuarioId()))
                .contains("R-CTB-12");
        String factura =
                """
                INSERT INTO erp.factura_proveedor
                    (tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda, monto_pagado,
                     estado, registrada_por)
                VALUES (?, ?, current_date, current_date, 100, 'USD', 0, 'REGISTRADA', ?)
                """;
        assertThat(rechazaLaBase(
                        factura,
                        proveedor,
                        "F-USD-" + UUID.randomUUID().toString().substring(0, 8),
                        cargador.usuarioId()))
                .contains("R-CTB-12");
    }
}
