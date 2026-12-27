package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;

/**
 * El escenario que comparten las pruebas de CU-103: un ejercicio abierto, un proveedor
 * y tres personas distintas: quien carga, quien aprueba y quien paga.
 *
 * <p>Son tres a proposito: R-CTB-05 y R-CTB-15 exigen que no sean la misma.
 */
abstract class EscenarioDeFactura extends BaseDeErp {

    // Libres de 1584 (calendario gregoriano) a 1699 de 1890 a 1939 y de 1970 a 1999: 196 casos.
    private static final AtomicInteger ANIO = new AtomicInteger(1583);

    protected int anio;
    protected UUID ejercicioId;
    protected UUID proveedor;
    protected ContextoSesion cargador;
    protected ContextoSesion aprobador;
    protected ContextoSesion tesoreria;

    @BeforeEach
    void escenario() {
        int siguiente = ANIO.incrementAndGet();
        anio = siguiente < 1700 ? siguiente : siguiente < 1750 ? siguiente + 190 : siguiente + 220;
        assertThat(anio).as("sin años libres para esta clase").isLessThan(2000);
        cargador = contextoDe(fixtura.usuario());
        aprobador = contextoDe(fixtura.usuario());
        tesoreria = contextoDe(fixtura.usuario());
        ejercicioId = transaccion
                .execute(t -> periodoCU.abrirEjercicio(anio, aprobador))
                .ejercicioId();
        proveedor = fixtura.tercero("PROVEEDOR", "NIT-103-" + anio);
    }

    protected LocalDate enPeriodo(int mes) {
        return dslFixtura
                .fetchOne(
                        "SELECT fecha_inicio FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = ?",
                        ejercicioId,
                        (short) mes)
                .get(0, LocalDate.class);
    }

    protected UUID idDelPeriodo(int mes) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = ?",
                        ejercicioId,
                        (short) mes)
                .get(0, UUID.class);
    }

    protected EntradaFactura factura(String monto, LocalDate emision) {
        return factura("F-" + SufijoUnico.nuevo(), monto, emision);
    }

    /** La carga una persona y la aprueba otra (R-CTB-15). */
    protected SalidaFactura aprobada(EntradaFactura entrada) {
        var cargada = transaccion.execute(t -> facturaCU.registrar(entrada, cargador));
        return transaccion.execute(t -> aprobacionCU.aprobar(cargada.facturaId(), aprobador));
    }

    /**
     * Una factura de 100 cargada ANTES de R-CTB-15, como las que ya hay en una base: la fixtura apaga el disparador de la
     * alta, que hoy no la dejaria entrar.
     */
    protected UUID facturaVieja(String moneda, UUID registradaPor, UUID aprobadaPor) {
        UUID id = UUID.randomUUID();
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute(
                    "ALTER TABLE erp.factura_proveedor DISABLE TRIGGER tg_factura_proveedor_nace_sin_aprobar");
            dslFixtura.execute(
                    "ALTER TABLE erp.factura_proveedor DISABLE TRIGGER tg_factura_proveedor_solo_bolivianos");
            dslFixtura.execute(
                    """
                    INSERT INTO erp.factura_proveedor
                        (id, tercero_comercial_id, numero_factura, fecha_emision, fecha_vencimiento, monto, moneda,
                         monto_pagado, estado, registrada_por, aprobada_por)
                    VALUES (?, ?, ?, current_date, current_date, 100, ?, 0, ?, ?, ?)
                    """,
                    id,
                    proveedor,
                    "VIEJA-" + SufijoUnico.nuevo(),
                    moneda,
                    aprobadaPor == null ? "REGISTRADA" : "APROBADA",
                    registradaPor,
                    aprobadaPor);
            dslFixtura.execute(
                    "ALTER TABLE erp.factura_proveedor ENABLE TRIGGER tg_factura_proveedor_nace_sin_aprobar");
            dslFixtura.execute("ALTER TABLE erp.factura_proveedor ENABLE TRIGGER tg_factura_proveedor_solo_bolivianos");
        });
        return id;
    }

    protected static String comprobante() {
        return "TRF-" + UUID.randomUUID();
    }

    protected EntradaFactura factura(String numero, String monto, LocalDate emision) {
        return new EntradaFactura(
                proveedor,
                null,
                null,
                numero,
                emision,
                emision.plusDays(30),
                new BigDecimal(monto),
                "BOB",
                null,
                false);
    }
}
