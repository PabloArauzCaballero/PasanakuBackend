package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.IndicadoresDeVencidos;
import bo.aportaya.erp.infraestructura.IndicadoresDeVencidosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · lo vencido sin cobrar ni pagar, contra la consulta directa y con el rol del servicio. El contenedor es de toda la
 * suite, asi que lo propio se afirma como diferencia entre antes y despues de crear los documentos.
 */
class CUIndicadoresDeVencidosTest extends BaseDeErp {

    private static final LocalDate CIERRE = LocalDate.of(1905, 6, 30);

    private List<Calculado> calcular(LocalDate cierre, LocalDate hoy) {
        Reloj reloj = Reloj.fijo(hoy.atTime(3, 0).atZone(Reloj.ZONA).toInstant());
        var calculador = new IndicadoresDeVencidos(new IndicadoresDeVencidosRepositorio(), reloj);
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.dia(cierre))));
    }

    private static Calculado de(List<Calculado> c, String codigo) {
        return c.stream()
                .filter(k ->
                        k.indicador().codigo().equals(codigo) && k.indicador().moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow();
    }

    private UUID cuenta(UUID tercero, String monto, String vence) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.cuenta_por_cobrar
                    (id, origen_tipo, origen_id, tercero_comercial_id, monto, moneda, monto_cobrado, fecha_vencimiento,
                     estado, abierta_por)
                VALUES (?, 'OTRO', gen_random_uuid(), ?, ?::numeric, 'BOB', 0, ?::date, 'PENDIENTE', ?)
                """,
                id,
                tercero,
                monto,
                vence,
                fixtura.usuario());
        return id;
    }

    private void cobro(UUID cuenta, String monto, String cuando) {
        dslFixtura.execute(
                """
                INSERT INTO erp.cobro_cuenta_por_cobrar
                    (cuenta_por_cobrar_id, monto, moneda, fecha_cobro, forma_cobro, registrado_por)
                VALUES (?, ?::numeric, 'BOB', ?::timestamptz, 'TRANSFERENCIA', ?)
                """,
                cuenta,
                monto,
                cuando,
                fixtura.usuario());
    }

    private UUID factura(UUID proveedor, String monto, String vence) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.factura_proveedor
                    (id, tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda, estado,
                     registrada_por)
                VALUES (?, ?, ?, ?::date - 10, ?::date, ?::numeric, 'BOB', 'REGISTRADA', ?)
                """,
                id,
                proveedor,
                "TAB-" + id.toString().substring(0, 12),
                vence,
                vence,
                monto,
                fixtura.usuario());
        return id;
    }

    private void pago(UUID factura, String monto, String cuando) {
        dslFixtura.execute(
                """
                INSERT INTO erp.aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en)
                VALUES (?, ?, ?::timestamptz)
                """,
                factura,
                fixtura.usuario(),
                cuando);
        dslFixtura.execute(
                """
                INSERT INTO erp.pago_a_proveedor
                    (factura_proveedor_id, monto, moneda, fecha_pago, forma_pago, numero_comprobante, autorizado_por)
                VALUES (?, ?::numeric, 'BOB', ?::timestamptz, 'TRANSFERENCIA', ?, ?)
                """,
                factura,
                monto,
                cuando,
                "REC-" + UUID.randomUUID().toString().substring(0, 12),
                fixtura.usuario());
    }

    /** Sin lo anulado ni lo incobrable, escrito aparte de la consulta del servicio. */
    private BigDecimal directo(String documento, String movimiento, String enlace, String fecha, String tipos) {
        String sinAnular =
                """
                NOT EXISTS (SELECT 1 FROM erp.anulacion_de_documento a
                              JOIN erp.resolucion_de_anulacion r ON r.anulacion_de_documento_id = a.id
                             WHERE r.resultado = 'CONFIRMADA' AND a.documento_tipo = '%s' AND a.documento_id = %s.id)
                """;
        String[] t = tipos.split(",");
        String inicial = documento.endsWith("cobrar") ? "d.monto_cobrado" : "d.monto_pagado";
        String fuera = documento.endsWith("cobrar") ? "INCOBRABLE" : "ANULADA";
        String consulta =
                """
                SELECT COALESCE(SUM(f.falta), 0)
                  FROM (SELECT d.monto - %1$s
                               - COALESCE((SELECT SUM(m.monto) FROM %2$s m
                                            WHERE m.%3$s = d.id
                                              AND m.%4$s < timestamptz '1905-07-01 00:00:00-04'
                                              AND %5$s), 0) AS falta
                          FROM %6$s d
                         WHERE d.moneda = 'BOB' AND d.fecha_vencimiento <= DATE '1905-06-30'
                           AND d.estado <> '%7$s' AND %8$s) f
                 WHERE f.falta > 0
                """
                        .formatted(
                                inicial,
                                movimiento,
                                enlace,
                                fecha,
                                sinAnular.formatted(t[1], "m"),
                                documento,
                                fuera,
                                sinAnular.formatted(t[0], "d"));
        return dslFixtura.fetchOne(consulta).get(0, BigDecimal.class);
    }

    private static BigDecimal monto(List<Calculado> c, String codigo) {
        BigDecimal valor = de(c, codigo).indicador().valor();
        return valor == null ? BigDecimal.ZERO : valor;
    }

    @Test
    @DisplayName("cuadre: vencido sin cobrar y sin pagar al cierre; lo cobrado o pagado después no resta")
    void vencidos() {
        var antes = calcular(CIERRE, CIERRE.plusDays(1));
        UUID cliente = fixtura.tercero(
                "CLIENTE", "TAB-C-" + UUID.randomUUID().toString().substring(0, 8));
        UUID proveedor = fixtura.tercero(
                "PROVEEDOR", "TAB-P-" + UUID.randomUUID().toString().substring(0, 8));
        UUID parcial = cuenta(cliente, "100.00", "1905-06-10");
        cobro(parcial, "30.00", "1905-06-20T10:00:00-04:00");
        cobro(parcial, "20.00", "1905-07-05T10:00:00-04:00");
        UUID saldada = cuenta(cliente, "40.00", "1905-06-12");
        cobro(saldada, "40.00", "1905-06-12T10:00:00-04:00");
        cuenta(cliente, "500.00", "1905-07-15");
        UUID deuda = factura(proveedor, "200.00", "1905-06-05");
        pago(deuda, "50.00", "1905-06-25T10:00:00-04:00");
        factura(proveedor, "900.00", "1905-08-01");

        var c = calcular(CIERRE, CIERRE.plusDays(1));

        BigDecimal porCobrar = directo(
                "erp.cuenta_por_cobrar",
                "erp.cobro_cuenta_por_cobrar",
                "cuenta_por_cobrar_id",
                "fecha_cobro",
                "CUENTA_POR_COBRAR,COBRO");
        BigDecimal porPagar = directo(
                "erp.factura_proveedor", "erp.pago_a_proveedor", "factura_proveedor_id", "fecha_pago", "FACTURA,PAGO");
        var cobrar = de(c, "POR_COBRAR_VENCIDO");
        var pagar = de(c, "POR_PAGAR_VENCIDO");
        assertThat(cobrar.indicador().valor()).isEqualByComparingTo(porCobrar);
        assertThat(pagar.indicador().valor()).isEqualByComparingTo(porPagar);
        assertThat(monto(c, "POR_COBRAR_VENCIDO").subtract(monto(antes, "POR_COBRAR_VENCIDO")))
                .isEqualByComparingTo("70.00");
        assertThat(monto(c, "POR_PAGAR_VENCIDO").subtract(monto(antes, "POR_PAGAR_VENCIDO")))
                .isEqualByComparingTo("150.00");
        assertThat(cobrar.soloLibro()).isTrue();
        assertThat(pagar.soloLibro()).isTrue();
        assertThat(cobrar.personas().esSaldo()).isTrue();
    }

    @Test
    @DisplayName(
            "límite: un cierre viejo no se reconstruye (SIN_HISTORIA); inválido: sin documentos en una moneda no hay 0")
    void sinHistoriaYSinDatos() {
        var viejo = calcular(LocalDate.of(1906, 1, 1), LocalDate.of(1906, 3, 1));
        assertThat(viejo).allSatisfy(k -> assertThat(k.indicador().motivo()).isEqualTo(Motivo.SIN_HISTORIA));

        // Las facturas de proveedor son solo en bolivianos (lo impone la base): en dolares no hay documentos.
        var usd = calcular(CIERRE, CIERRE.plusDays(1)).stream()
                .filter(k -> k.indicador().codigo().equals("POR_PAGAR_VENCIDO"))
                .filter(k -> k.indicador().moneda() == Moneda.USD)
                .findFirst()
                .orElseThrow();
        assertThat(usd.indicador().valor()).isNull();
        assertThat(usd.indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}
