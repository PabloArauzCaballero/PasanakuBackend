package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.EntradaPresupuesto;
import bo.aportaya.erp.aplicacion.CU101Presupuestar.Partida;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaFactura;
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

/** CU-210 · Lo que una anulacion devuelve al presupuesto, y lo que no se anula por tener dinero de antes. */
class CU210PresupuestoTest extends EscenarioDeAnulacion {

    private UUID cuenta;
    private UUID centro;

    private void partidaDeEnero(String monto) {
        cuenta = fixtura.cuenta("5101-" + anio, "EGRESO", "DEUDORA");
        centro = fixtura.centroDeCosto("CC-210-" + anio, "AREA");
        transaccion.execute(t -> presupuestoCU.crear(
                new EntradaPresupuesto(
                        centro,
                        ejercicioId,
                        "Ensayo",
                        "BOB",
                        List.of(new Partida(cuenta, idDelPeriodo(1), new BigDecimal(monto)))),
                aprobador));
    }

    private UUID contraLaPartida(String numero, String monto) {
        var b = factura(numero, monto, enPeriodo(1));
        var entrada = new EntradaFactura(
                b.terceroId(),
                b.ordenCompraId(),
                centro,
                b.numeroFactura(),
                b.emision(),
                b.vencimiento(),
                b.monto(),
                b.moneda(),
                cuenta,
                false);
        return transaccion.execute(t -> facturaCU.registrar(entrada, cargador)).facturaId();
    }

    private BigDecimal ejecutado() {
        return dslFixtura
                .fetchOne("SELECT monto_ejecutado FROM erp.partida_presupuestaria WHERE cuenta_contable_id = ?", cuenta)
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "Dada una factura que gastó su partida · Cuando se anula y se carga su corrección · Entonces la partida"
                    + " queda con un solo gasto")
    void corregirNoGastaDosVeces() {
        partidaDeEnero("150.00");
        UUID mala = contraLaPartida("F-1", "100.00");
        UUID otra = contraLaPartida("F-2", "10.00");
        assertThat(ejecutado()).isEqualByComparingTo("110.00");

        pedir(Tipo.FACTURA, mala, pide);
        assertThat(ejecutado()).isEqualByComparingTo("110.00");
        resolver(Tipo.FACTURA, mala, Resultado.CONFIRMADA, confirma);
        assertThat(ejecutado()).isEqualByComparingTo("10.00");

        contraLaPartida("F-1", "90.00");
        assertThat(ejecutado()).isEqualByComparingTo("100.00");
        anular(Tipo.FACTURA, otra);
        assertThat(ejecutado()).isEqualByComparingTo("90.00");
    }

    @Test
    @DisplayName(
            "Dada una factura de un mes que ya cerró · Cuando se anula · Entonces su partida recupera lo gastado una"
                    + " sola vez")
    void devuelveConElMesCerrado() {
        partidaDeEnero("150.00");
        UUID mala = contraLaPartida("F-1", "100.00");
        periodoCU.cerrarPeriodo(new EntradaCierre(idDelPeriodo(1), "Cierre"), aprobador);

        anular(Tipo.FACTURA, mala);

        assertThat(ejecutado()).isEqualByComparingTo("0.00");
        rechaza(2, () -> pedir(Tipo.FACTURA, mala, pide));
        rechaza(6, () -> resolver(Tipo.FACTURA, mala, Resultado.CONFIRMADA, confirma));
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO erp.ejecucion_presupuestaria
                            (factura_proveedor_id, partida_presupuestaria_id, movimiento, monto, moneda, registrada_en)
                        SELECT factura_proveedor_id, partida_presupuestaria_id, 'DEVOLUCION', monto, moneda, now()
                          FROM erp.ejecucion_presupuestaria WHERE factura_proveedor_id = ? AND movimiento = 'IMPUTACION'
                        """,
                        mala))
                .contains("uq_ejecucion_presupuestaria");
        assertThat(ejecutado()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("Dada una anulación descartada · Cuando se mira el presupuesto · Entonces el gasto sigue")
    void descartarNoDevuelve() {
        partidaDeEnero("150.00");
        UUID buena = contraLaPartida("F-1", "100.00");
        pedir(Tipo.FACTURA, buena, pide);
        resolver(Tipo.FACTURA, buena, Resultado.DESCARTADA, confirma);
        assertThat(ejecutado()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-18 respaldar dos pagos con la misma devolucion del banco, salvo que se haya descartado")
    void devolucionRepetida() {
        UUID uno = pagada("100.00");
        UUID dos = pagada("200.00");
        String numero = "DEV-" + anio;
        volvio(uno, numero);
        rechaza(10, () -> volvio(dos, " dev " + anio));
        resolver(Tipo.PAGO, uno, Resultado.DESCARTADA, confirma);
        volvio(dos, numero);
    }

    private UUID pagada(String monto) {
        UUID id = aprobada(factura(monto, enPeriodo(1))).facturaId();
        pagar(pago(id, monto));
        return pagoDe(id);
    }

    private void volvio(UUID pago, String numero) {
        transaccion.execute(t -> cu210.pedir(
                new EntradaAnulacion(
                        Tipo.PAGO, pago, "El banco la devolvio", Optional.of(Caso.DINERO_VOLVIO), Optional.of(numero)),
                pide));
    }

    @Test
    @DisplayName("rechaza por R-CTB-18 anular una factura o una cuenta de antes con dinero anotado y sin su movimiento")
    void dineroDeAntes() {
        UUID factura = facturaVieja("BOB", cargador.usuarioId(), aprobador.usuarioId());
        UUID cuentaVieja = UUID.randomUUID();
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("ALTER TABLE erp.factura_proveedor DISABLE TRIGGER USER");
            dslFixtura.execute("UPDATE erp.factura_proveedor SET monto_pagado = 60 WHERE id = ?", factura);
            dslFixtura.execute("ALTER TABLE erp.factura_proveedor ENABLE TRIGGER USER");
            dslFixtura.execute(
                    """
                    INSERT INTO erp.cuenta_por_cobrar
                        (id, origen_tipo, origen_id, tercero_comercial_id, monto, moneda, monto_cobrado,
                         fecha_vencimiento, estado, abierta_por)
                    VALUES (?, 'VENTA_SERVICIO', gen_random_uuid(), ?, 100, 'BOB', 60, CURRENT_DATE, 'COBRADA_PARCIAL',
                            gen_random_uuid())
                    """,
                    cuentaVieja,
                    proveedor);
        });

        rechaza(3, () -> pedir(Tipo.FACTURA, factura, pide));
        rechaza(3, () -> pedir(Tipo.CUENTA_POR_COBRAR, cuentaVieja, pide));
    }
}
