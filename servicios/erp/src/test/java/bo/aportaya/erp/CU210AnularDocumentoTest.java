package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Caso;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.EntradaAnulacion;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Resultado;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-210 · Anular una factura, un pago o una cuenta por cobrar (R-CTB-18), con el rol real del servicio. */
class CU210AnularDocumentoTest extends EscenarioDeAnulacion {

    @Test
    @DisplayName(
            "Dado un pago que nunca salió · Cuando una persona pide anularlo y otra lo confirma · Entonces la factura"
                    + " recupera su saldo, el pago sigue registrado y el libro recibe un solo hecho para revertir")
    void anularUnPago() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        var original = pago(factura.facturaId(), "100.00");
        pagar(original);
        UUID pago = pagoDe(factura.facturaId());

        pedir(Tipo.PAGO, pago, pide);
        // Mientras espera sigue contando como pagado: no se puede pagar otra vez.
        assertThatThrownBy(() -> pagar(pago(factura.facturaId(), "100.00"))).hasMessageContaining("excede el saldo");
        assertThat(anulados(pago)).isZero();

        resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma);

        assertThat(anulados(pago)).isEqualTo(1);
        var pagos = transaccion.execute(t -> cu210.pagosDe(factura.facturaId(), pide));
        assertThat(pagos).singleElement().satisfies(p -> assertThat(p.estado()).isEqualTo("ANULADO"));
        // Repetir el pedido del pago anulado no responde «pagado», y su comprobante sigue ocupado.
        rechaza(7, () -> pagar(original));
        var mismoComprobante = new EntradaPago(
                original.facturaId(),
                original.monto(),
                "BOB",
                "TRANSFERENCIA",
                original.numeroComprobante(),
                UUID.randomUUID());
        assertThatThrownBy(() -> pagar(mismoComprobante)).hasMessageContaining("ya respalda otro pago");
        assertThat(pagar(pago(factura.facturaId(), "100.00"))).isEqualTo("PAGADA");
    }

    @Test
    @DisplayName(
            "Dada una anulación pedida por Ana · Cuando la confirma Ana, quien hizo el pago o quien cargó la factura ·"
                    + " Entonces el sistema devuelve MISMA_PERSONA y el pago sigue vigente")
    void confirmaOtraPersona() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        pagar(pago(factura.facturaId(), "100.00"));
        UUID pago = pagoDe(factura.facturaId());
        pedir(Tipo.PAGO, pago, pide);

        for (var persona : List.of(pide, tesoreria, cargador)) {
            rechaza(4, () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, persona));
            assertThat(rechazaLaBase(
                            """
                            INSERT INTO erp.resolucion_de_anulacion
                                (anulacion_de_documento_id, resultado, resuelta_por, resuelta_en)
                            SELECT id, 'CONFIRMADA', ?, now() FROM erp.anulacion_de_documento WHERE documento_id = ?
                            """,
                            persona.usuarioId(),
                            pago))
                    .contains("R-CTB-18");
        }
        // Quien se equivoco al pedirla la retira, y se puede volver a pedir.
        resolver(Tipo.PAGO, pago, Resultado.DESCARTADA, pide);
        assertThat(anulados(pago)).isZero();
        anular(Tipo.PAGO, pago);
        assertThat(anulados(pago)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una factura con un pago vigente · Cuando se pide anularla · Entonces el sistema devuelve"
            + " DOCUMENTO_CON_MOVIMIENTOS hasta que se anule el pago")
    void facturaConPagos() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        pagar(pago(factura.facturaId(), "40.00"));
        UUID pago = pagoDe(factura.facturaId());
        rechaza(3, () -> pedir(Tipo.FACTURA, factura.facturaId(), pide));
        pedir(Tipo.PAGO, pago, pide);
        rechaza(3, () -> pedir(Tipo.FACTURA, factura.facturaId(), pide));
        resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma);

        pedir(Tipo.FACTURA, factura.facturaId(), pide);
        rechaza(7, () -> pagar(pago(factura.facturaId(), "40.00")));
        rechaza(2, () -> pedir(Tipo.FACTURA, factura.facturaId(), confirma));
        resolver(Tipo.FACTURA, factura.facturaId(), Resultado.CONFIRMADA, confirma);

        assertThat(anulados(factura.facturaId())).isEqualTo(1);
        rechaza(7, () -> pagar(pago(factura.facturaId(), "40.00")));
        rechaza(6, () -> resolver(Tipo.FACTURA, factura.facturaId(), Resultado.CONFIRMADA, confirma));
    }

    @Test
    @DisplayName(
            "Dada una factura anulada · Cuando se carga otra con el mismo número · Entonces entra como su corrección,"
                    + " una sola vez, y la anulada no se toca")
    void corregirUnaAnulada() {
        var entrada = factura("100.00", enPeriodo(1));
        var primera = transaccion.execute(t -> facturaCU.registrar(entrada, cargador));
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.registrar(entrada, cargador)))
                .hasMessageContaining("ya tiene registrada");
        anular(Tipo.FACTURA, primera.facturaId());
        rechaza(7, () -> transaccion.execute(t -> aprobacionCU.aprobar(primera.facturaId(), aprobador)));
        // Nunca se aprobo: no hay asiento que revertir.
        assertThat(anulados(primera.facturaId())).isZero();

        var segunda = transaccion.execute(t -> facturaCU.registrar(entrada, cargador));

        assertThat(dslFixtura
                        .fetchOne("SELECT correccion_de FROM erp.factura_proveedor WHERE id = ?", segunda.facturaId())
                        .get(0, UUID.class))
                .isEqualTo(primera.facturaId());
        assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.registrar(entrada, cargador)))
                .hasMessageContaining("ya tiene registrada");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda,
                             monto_pagado, estado, registrada_por, correccion_de)
                        SELECT tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda, 0,
                               'REGISTRADA', registrada_por, id FROM erp.factura_proveedor WHERE id = ?
                        """,
                        segunda.facturaId()))
                .contains("R-CTB-18");
    }

    @Test
    @DisplayName(
            "Dada una cuenta por cobrar mal abierta · Cuando una persona pide anularla y otra lo confirma · Entonces no"
                    + " se cobra más, y con cobros registrados no se anula")
    void anularUnaCuentaPorCobrar() {
        UUID mala = cuentaPorCobrar();
        pedir(Tipo.CUENTA_POR_COBRAR, mala, pide);
        rechaza(7, () -> cobrar(mala));
        rechaza(4, () -> resolver(Tipo.CUENTA_POR_COBRAR, mala, Resultado.CONFIRMADA, pide));
        resolver(Tipo.CUENTA_POR_COBRAR, mala, Resultado.CONFIRMADA, confirma);
        rechaza(7, () -> cobrar(mala));
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.cobro_cuenta_por_cobrar
                            (cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro, registrado_por)
                        VALUES (?, 10, 'BOB', now(), 'TRANSFERENCIA', gen_random_uuid())
                        """,
                        mala))
                .contains("R-CTB-18");
        assertThat(contar("SELECT count(*)::int FROM erp.cuenta_por_cobrar WHERE id = ?", mala))
                .isEqualTo(1);

        UUID cobrada = cuentaPorCobrar();
        cobrar(cobrada);
        rechaza(3, () -> pedir(Tipo.CUENTA_POR_COBRAR, cobrada, pide));
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-18: sin motivo, un pago sin caso, una devolucion sin su numero o un documento que no"
                    + " existe")
    void faltanDatos() {
        var factura = aprobada(factura("100.00", enPeriodo(1)));
        pagar(pago(factura.facturaId(), "100.00"));
        UUID pago = pagoDe(factura.facturaId());
        var malas = List.of(
                new EntradaAnulacion(Tipo.PAGO, pago, "  ", Optional.of(Caso.NUNCA_SALIO), Optional.empty()),
                new EntradaAnulacion(Tipo.PAGO, pago, "Error", Optional.empty(), Optional.empty()),
                new EntradaAnulacion(Tipo.PAGO, pago, "Error", Optional.of(Caso.DINERO_VOLVIO), Optional.of(" ")),
                new EntradaAnulacion(Tipo.PAGO, pago, "Error", Optional.of(Caso.NUNCA_SALIO), Optional.of("D-1")));
        for (var mala : malas) {
            rechaza(5, () -> transaccion.execute(t -> cu210.pedir(mala, pide)));
        }
        rechaza(1, () -> pedir(Tipo.PAGO, UUID.randomUUID(), pide));
        rechaza(1, () -> pedir(Tipo.FACTURA, UUID.randomUUID(), pide));
        rechaza(6, () -> resolver(Tipo.PAGO, pago, Resultado.CONFIRMADA, confirma));
        var devuelto = new EntradaAnulacion(
                Tipo.PAGO, pago, "Lo devolvio el banco", Optional.of(Caso.DINERO_VOLVIO), Optional.of("DEV-1"));
        transaccion.execute(t -> cu210.pedir(devuelto, pide));

        var cola = transaccion.execute(t -> cu210.pendientes(Optional.empty(), Optional.empty(), 100, pide));
        assertThat(cola.items())
                .filteredOn(a -> a.documentoId().equals(pago))
                .singleElement()
                .satisfies(a -> {
                    assertThat(a.pedidaPorLaSesion()).isTrue();
                    assertThat(a.monto().toString()).isEqualTo("100.00");
                    assertThat(a.caso()).contains(Caso.DINERO_VOLVIO);
                });
    }

    private UUID cuentaPorCobrar() {
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta("OTRO", UUID.randomUUID(), proveedor, new BigDecimal("100.00"), "BOB", enPeriodo(2)),
                pide));
    }

    private void cobrar(UUID cuenta) {
        transaccion.execute(t -> cobroCU.cobrar(
                new EntradaCobro(cuenta, new BigDecimal("10.00"), "TRANSFERENCIA", UUID.randomUUID()),
                contextoDe(fixtura.usuario())));
    }
}
