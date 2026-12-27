package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaOrden;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero.EntradaTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-103 · R-CTB-15 y R-CTB-16, con el rol del servicio y contra la base. */
class CU103AprobacionYComprobanteTest extends EscenarioDeFactura {

    private static final String APROBACION =
            "INSERT INTO erp.aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en) VALUES (?, ?, now())";

    private SalidaFactura cargada(EntradaFactura entrada) {
        return transaccion.execute(t -> facturaCU.registrar(entrada, cargador));
    }

    private SalidaFactura aprobar(UUID facturaId, ContextoSesion quien) {
        return transaccion.execute(t -> aprobacionCU.aprobar(facturaId, quien));
    }

    private SalidaFactura pagar(UUID facturaId, String forma, String comprobante, ContextoSesion quien) {
        var pago = new EntradaPago(facturaId, new BigDecimal("10.00"), "BOB", forma, comprobante, UUID.randomUUID());
        return transaccion.execute(t -> facturaCU.pagar(pago, quien));
    }

    private int aprobacionesDe(UUID facturaId) {
        return contar(
                "SELECT count(*)::int FROM erp.aprobacion_factura_proveedor WHERE factura_proveedor_id = ?", facturaId);
    }

    @Test
    @DisplayName(
            "Dada una factura cargada por Ana · Cuando Ana intenta aprobarla · Entonces el sistema devuelve APROBACION_NO_ADMITIDA y la factura sigue sin aprobar")
    void quienCargaNoAprueba() {
        var factura = cargada(factura("100.00", enPeriodo(1)));
        assertThat(factura.estado()).isEqualTo("REGISTRADA");

        assertThatThrownBy(() -> aprobar(factura.facturaId(), cargador)).hasMessageContaining("otra persona");
        assertThat(rechazaLaBase(APROBACION, factura.facturaId(), cargador.usuarioId()))
                .contains("R-CTB-15");
        assertThat(aprobacionesDe(factura.facturaId())).isZero();

        assertThat(aprobar(factura.facturaId(), aprobador).estado()).isEqualTo("APROBADA");
    }

    @Test
    @DisplayName("rechaza por R-CTB-15: cargar y aprobar en el mismo acto")
    void aprobarAlCargar() {
        var base = factura("100.00", enPeriodo(1));
        var conAprobacion = new EntradaFactura(
                proveedor,
                null,
                null,
                base.numeroFactura(),
                base.emision(),
                base.vencimiento(),
                base.monto(),
                "BOB",
                null,
                true);
        assertThatThrownBy(() -> cargada(conAprobacion)).hasMessageContaining("otra persona");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda,
                             monto_pagado, estado, registrada_por, aprobada_por)
                        VALUES (?, 'F-15', current_date, current_date, 1, 'BOB', 0, 'APROBADA', ?, ?)
                        """,
                        proveedor,
                        cargador.usuarioId(),
                        aprobador.usuarioId()))
                .contains("R-CTB-15");
    }

    @Test
    @DisplayName("rechaza por R-CTB-15: quien pidio la orden o dio de alta al proveedor no aprueba su factura")
    void quienPidioODioDeAlta() {
        var alta = contextoDe(fixtura.usuario());
        var solicitante = contextoDe(fixtura.usuario());
        UUID nuevo = transaccion.execute(t -> terceroCU
                .darDeAlta(new EntradaTercero("PROVEEDOR", "Proveedor sintetico", "NIT-15-" + anio, null, null), alta)
                .id());
        var orden = transaccion.execute(t -> terceroCU.crearOrden(
                new EntradaOrden(nuevo, null, "OC-15-" + anio, "Compra sintetica", new BigDecimal("100.00"), "BOB"),
                solicitante));
        transaccion.execute(t -> terceroCU.aprobarOrden(orden.ordenId(), aprobador));
        var base = factura("100.00", enPeriodo(1));
        var factura = cargada(new EntradaFactura(
                nuevo,
                orden.ordenId(),
                null,
                base.numeroFactura(),
                base.emision(),
                base.vencimiento(),
                base.monto(),
                "BOB",
                null,
                false));

        for (var persona : List.of(alta, solicitante)) {
            assertThatThrownBy(() -> aprobar(factura.facturaId(), persona)).hasMessageContaining("otra persona");
            assertThat(rechazaLaBase(APROBACION, factura.facturaId(), persona.usuarioId()))
                    .contains("R-CTB-15");
        }
        aprobar(factura.facturaId(), aprobador);

        // Tampoco le paga quien lo dio de alta (R-CTB-05).
        assertThatThrownBy(() -> pagar(factura.facturaId(), "CHEQUE", comprobante(), alta))
                .hasMessageContaining("R-CTB-05");
    }

    @Test
    @DisplayName("rechaza por R-CTB-05: quien cargo la factura no la paga, aunque la haya aprobado otra persona")
    void quienCargaNoPaga() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        assertThatThrownBy(() -> pagar(factura.facturaId(), "CHEQUE", comprobante(), cargador))
                .hasMessageContaining("R-CTB-05");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor
                            (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por)
                        VALUES (?, 10, 'BOB', 'CHEQUE', gen_random_uuid()::text, now(), ?)
                        """,
                        factura.facturaId(),
                        cargador.usuarioId()))
                .contains("R-CTB-05");
    }

    @Test
    @DisplayName("concurrencia: dos aprobaciones a la vez dejan una sola, con un solo hecho contable (x10)")
    void dosAprobacionesALaVez() throws Exception {
        var otra = contextoDe(fixtura.usuario());
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 10; i++) {
                UUID id = cargada(factura("100.00", enPeriodo(1))).facturaId();
                var barrera = new CyclicBarrier(2);
                var tareas = List.of(aprobador, otra).stream()
                        .map(quien -> hilos.submit(() -> {
                            barrera.await(30, TimeUnit.SECONDS);
                            return aprobar(id, quien);
                        }))
                        .toList();
                int rechazos = 0;
                for (var tarea : tareas) {
                    try {
                        tarea.get(30, TimeUnit.SECONDS);
                    } catch (ExecutionException rechazo) {
                        assertThat(raizDe(rechazo)).contains("ya no espera aprobacion");
                        rechazos++;
                    }
                }
                assertThat(rechazos).as("repeticion %d", i).isEqualTo(1);
                assertThat(aprobacionesDe(id)).isEqualTo(1);
                assertThat(contar(
                                "SELECT count(*)::int FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?",
                                id))
                        .isEqualTo(1);
            }
        }
    }

    @Test
    @DisplayName("rechaza por R-CTB-16: el pago en efectivo, y el que no trae comprobante")
    void sinEfectivoNiPagosSinComprobante() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        assertThatThrownBy(() -> pagar(factura.facturaId(), "EFECTIVO", "R-1", tesoreria))
                .hasMessageContaining("efectivo");
        for (String vacio : new String[] {null, "", "  ", "--"}) {
            assertThatThrownBy(() -> pagar(factura.facturaId(), "TRANSFERENCIA", vacio, tesoreria))
                    .hasMessageContaining("Falta el numero");
        }
        String directo =
                """
                INSERT INTO erp.pago_a_proveedor
                    (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por)
                VALUES (?, 10, 'BOB', ?, ?, now(), ?)
                """;
        assertThat(rechazaLaBase(directo, factura.facturaId(), "EFECTIVO", "R-1", tesoreria.usuarioId()))
                .contains("R-CTB-16");
        assertThat(rechazaLaBase(directo, factura.facturaId(), "CHEQUE", " - ", tesoreria.usuarioId()))
                .contains("R-CTB-16");
    }

    @ParameterizedTest(name = "«{0}» y «{1}»: repetido = {2}")
    @DisplayName("rechaza por R-CTB-16: el mismo comprobante, aunque se escriba distinto, no respalda dos pagos")
    @CsvSource({
        "ab-120, AB 120, true",
        "00120, 120, true",
        "A0120, A120, false",
        "120, 1200, false",
    })
    void comprobanteRepetido(String primero, String segundo, boolean repetido) {
        // El sufijo separa los casos entre si sin tocar lo que se compara: los ceros van adelante.
        String cola = String.valueOf(anio);
        var una = aprobada(factura("100.00", enPeriodo(1)));
        var otra = aprobada(factura("100.00", enPeriodo(1)));
        pagar(una.facturaId(), "TRANSFERENCIA", primero + cola, tesoreria);
        if (repetido) {
            assertThatThrownBy(() -> pagar(otra.facturaId(), "TRANSFERENCIA", segundo + cola, tesoreria))
                    .hasMessageContaining("ya respalda otro pago");
            // Un cheque con ese numero es otro comprobante.
            pagar(otra.facturaId(), "CHEQUE", segundo + cola, tesoreria);
        } else {
            pagar(otra.facturaId(), "TRANSFERENCIA", segundo + cola, tesoreria);
        }
    }

    @Test
    @DisplayName("rechaza por R-CTB-57: un pago vigente no se reemplaza, ni libera su comprobante")
    void unVigenteNoSeReemplaza() {
        UUID factura = aprobada(factura("100.00", enPeriodo(1))).facturaId();
        String numero = comprobante();
        pagar(factura, "TRANSFERENCIA", numero, tesoreria);

        var correccion = new EntradaPago(
                factura, new BigDecimal("10.00"), "BOB", "TRANSFERENCIA", numero, UUID.randomUUID(), true);
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.pagar(correccion, tesoreria)))
                .hasMessageContaining("no tiene un pago que falte");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.pago_a_proveedor
                            (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por,
                             reemplaza_a)
                        SELECT factura_proveedor_id, 10, 'BOB', forma_pago, numero_comprobante, now(), autorizado_por, id
                          FROM erp.pago_a_proveedor WHERE factura_proveedor_id = ?
                        """,
                        factura))
                .contains("R-CTB-57");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("rechaza: por ahora las compras van solo en bolivianos y con hasta dos decimales")
    @ValueSource(strings = {"100.00 USD", "99.996 BOB", "0.00 BOB"})
    void importeNoAdmitido(String caso) {
        var monto = new BigDecimal(caso.split(" ")[0]);
        String moneda = caso.split(" ")[1];
        var emision = enPeriodo(1);
        assertThatThrownBy(() -> cargada(new EntradaFactura(
                        proveedor, null, null, "F-IMP", emision, emision, monto, moneda, null, false)))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
        assertThatThrownBy(() -> transaccion.execute(t -> terceroCU.crearOrden(
                        new EntradaOrden(proveedor, null, "OC-IMP", "Compra", monto, moneda), cargador)))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
    }
}
