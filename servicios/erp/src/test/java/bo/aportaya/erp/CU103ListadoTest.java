package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp.Filtro;
import bo.aportaya.erp.aplicacion.FilasDeErp;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Backoffice carril A · A6 · el listado de cuentas por pagar, contra PostgreSQL real.
 *
 * <p>Cada prueba tiene su propio ejercicio (rango 2300 de {@link EscenarioDeFactura}) y arranca el cursor en el
 * primer dia del anio siguiente: las facturas de otros anios quedan fuera de la primera pagina. Lo que se prueba
 * es que lo pagado, el saldo y el estado salen de los PAGOS, no de las columnas congeladas de la factura.
 */
class CU103ListadoTest extends EscenarioDeFactura {

    private static final UUID MAXIMO = UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");

    private Filtro<LocalDate> desdeMiAnio(List<String> estados) {
        return new Filtro<>(estados, Optional.of(LocalDate.of(anio + 1, 1, 1)), Optional.of(MAXIMO), 10);
    }

    private List<FilasDeErp.Factura> listarComo(ContextoSesion quien, List<String> estados) {
        return transaccion.execute(t -> listadosCU.facturas(desdeMiAnio(estados), quien)).items().stream()
                .filter(f -> f.fechaEmision().getYear() == anio)
                .toList();
    }

    @Test
    @DisplayName("Dada una factura aprobada y pagada en parte · Cuando Tesoreria lista las cuentas por pagar ·"
            + " Entonces la ve PAGADA_PARCIAL con lo pagado y el saldo derivados de sus pagos, y no aprobada por ella")
    void pagadaEnParte() {
        var factura = aprobada(factura("1000.00", enPeriodo(2)));
        transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(
                        factura.facturaId(),
                        new BigDecimal("400.25"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante(),
                        UUID.randomUUID()),
                tesoreria));

        var filas = listarComo(tesoreria, List.of());

        assertThat(filas).hasSize(1);
        var fila = filas.get(0);
        assertThat(fila.facturaProveedorId()).isEqualTo(factura.facturaId());
        assertThat(fila.estado()).isEqualTo("PAGADA_PARCIAL");
        assertThat(fila.monto().toString()).isEqualTo("1000.00");
        assertThat(fila.pagado().toString()).isEqualTo("400.25");
        assertThat(fila.saldoPendiente().toString()).isEqualTo("599.75");
        assertThat(fila.aprobadaPorLaSesion()).isFalse();
    }

    private CU103FacturaDeProveedor.EntradaFactura conIva(String iva) {
        var f = factura("100.00", enPeriodo(2));
        return new CU103FacturaDeProveedor.EntradaFactura(
                f.terceroId(),
                f.ordenCompraId(),
                f.centroCostoId(),
                f.numeroFactura(),
                f.emision(),
                f.vencimiento(),
                f.monto(),
                f.moneda(),
                f.cuentaGastoId(),
                false,
                iva == null ? null : new BigDecimal(iva));
    }

    @Test
    @DisplayName("cuadre · el IVA se guarda como lo dice la factura, sin calcularlo; sin cargarlo, no se inventa")
    void ivaDeclarado() {
        for (String iva : java.util.Arrays.asList("11.50", "0.00", "99.99", null)) {
            var id = transaccion
                    .execute(t -> facturaCU.registrar(conIva(iva), cargador))
                    .facturaId();
            assertThat(listarComo(tesoreria, List.of()))
                    .filteredOn(f -> f.facturaProveedorId().equals(id))
                    .singleElement()
                    .satisfies(f ->
                            assertThat(f.ivaDeclarado().map(Object::toString)).isEqualTo(Optional.ofNullable(iva)));
        }
        for (String mala : List.of("100.00", "-0.01", "1.005")) {
            assertThatThrownBy(() -> transaccion.execute(t -> facturaCU.registrar(conIva(mala), cargador)))
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU103-13"));
        }
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.factura_proveedor
                            (tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda,
                             monto_pagado, estado, registrada_por, iva_declarado)
                        VALUES (?, ?, now(), now(), 10, 'BOB', 0, 'REGISTRADA', ?, 10)
                        """,
                        proveedor,
                        "IVA-" + anio,
                        cargador.usuarioId()))
                .contains("ck_factura_proveedor_iva");
    }

    @Test
    @DisplayName("Dada una factura aprobada por quien consulta · Cuando lista las cuentas por pagar · Entonces la fila"
            + " dice que la aprobo la sesion, para que no se le ofrezca pagarla")
    void aprobadaPorLaSesion() {
        aprobada(factura("80.00", enPeriodo(3)));

        assertThat(listarComo(aprobador, List.of())).singleElement().satisfies(f -> assertThat(f.aprobadaPorLaSesion())
                .isTrue());
        assertThat(listarComo(tesoreria, List.of())).singleElement().satisfies(f -> assertThat(f.aprobadaPorLaSesion())
                .isFalse());
    }

    @Test
    @DisplayName("Dadas dos facturas del mismo dia y una de ellas pagada entera · Cuando Tesoreria las recorre de a"
            + " una o filtra por PAGADA · Entonces no se repiten y la pagada figura PAGADA con saldo cero")
    void pagadaEnteraYEmpate() {
        LocalDate dia = enPeriodo(4);
        var pagada = aprobada(factura("10.00", dia));
        aprobada(factura("20.00", dia));
        transaccion.execute(t -> facturaCU.pagar(
                new EntradaPago(
                        pagada.facturaId(),
                        new BigDecimal("10.00"),
                        "BOB",
                        "TRANSFERENCIA",
                        comprobante(),
                        UUID.randomUUID()),
                tesoreria));

        var soloPagadas = listarComo(tesoreria, List.of("PAGADA"));
        var primera = transaccion.execute(t -> listadosCU.facturas(
                new Filtro<>(List.of(), Optional.of(LocalDate.of(anio + 1, 1, 1)), Optional.of(MAXIMO), 1), tesoreria));
        var segunda = transaccion.execute(t -> listadosCU.facturas(
                new Filtro<>(List.of(), primera.proximoAntesDe(), primera.proximoAntesDeId(), 1), tesoreria));

        assertThat(soloPagadas).singleElement().satisfies(f -> {
            assertThat(f.facturaProveedorId()).isEqualTo(pagada.facturaId());
            assertThat(f.saldoPendiente().toString()).isEqualTo("0.00");
        });
        assertThat(primera.items().get(0).facturaProveedorId())
                .isNotEqualTo(segunda.items().get(0).facturaProveedorId());
        assertThat(segunda.items().get(0).fechaEmision()).isEqualTo(dia);
    }

    @Test
    @DisplayName("rechaza el listado de facturas con cursor a medias o estado desconocido: AP-CU103-06")
    void rechazaFiltroInvalido() {
        assertThatThrownBy(() -> transaccion.execute(t -> listadosCU.facturas(
                        new Filtro<>(List.of(), Optional.of(LocalDate.of(anio, 1, 1)), Optional.empty(), 5),
                        tesoreria)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU103-06"));
        assertThatThrownBy(() -> transaccion.execute(t -> listadosCU.facturas(
                        new Filtro<>(List.of("VENCIDA"), Optional.empty(), Optional.empty(), 5), tesoreria)))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU103-06"));
    }
}
