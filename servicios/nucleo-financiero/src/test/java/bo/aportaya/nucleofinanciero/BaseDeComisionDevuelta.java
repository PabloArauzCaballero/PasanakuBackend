package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.ComisionDevueltaEvento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeComisionDevuelta;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Record;
import org.junit.jupiter.api.BeforeAll;

/**
 * El armado comun de las pruebas del contra-asiento de {@code tarifas.comision_devuelta} (regla 91.6.4), contra
 * PostgreSQL real. El devengo entra al mayor por el camino REAL ({@link ConsumoDeAsientos} con
 * {@code tarifas.comision_devengada}); el productor de los dos eventos (tarifas) es un doble de CONTRATO: las cargas
 * tienen la forma exacta de {@code AsientoDeComision.comoCarga} y de {@code CU33DevolverComision.autorizar} (regla 65).
 * Importes, cuentas e ids sinteticos. Las lineas {@code EVIDENCIA} son la evidencia 91.6 del reporte.
 */
abstract class BaseDeComisionDevuelta extends BaseDeEventosDeAsientos {

    protected static ConsumoDeComisionDevuelta devolucion;
    protected static String cxc;
    protected static String ingreso;
    protected static String impuesto;

    @BeforeAll
    static void armarDevolucion() {
        String s = SufijoUnico.nuevo();
        cxc = "L.DCX.BOB." + s;
        ingreso = "L.DIN.BOB." + s;
        impuesto = "L.DIM.BOB." + s;
        fixtura.cuentaDeMovimiento(cxc, "ACTIVO", "DEUDORA", "BOB");
        fixtura.cuentaDeMovimiento(ingreso, "INGRESO", "ACREEDORA", "BOB");
        fixtura.cuentaDeMovimiento(impuesto, "PASIVO", "ACREEDORA", "BOB");
        MAPEO.put("COMISIONES_POR_COBRAR.BOB", cxc);
        MAPEO.put("INGRESO_COMISIONES.BOB", ingreso);
        MAPEO.put("IMPUESTO_POR_PAGAR.BOB", impuesto);
        devolucion = new ConsumoDeComisionDevuelta(
                new Datos(dsl), registrar, new AsientoRepositorio(), new CuentaContableRepositorio());
    }

    // ---------------------------------------------------------------- armado

    /** El devengo, por el camino real: {@code tarifas.comision_devengada} con la carga de AsientoDeComision. */
    protected UUID devengoAsentado(String total, String imp) {
        UUID devengo = UUID.randomUUID();
        var asiento = JSON.createObjectNode().put("origenTipo", "COMISION").put("origenId", devengo.toString());
        var ps = asiento.putArray("partidas");
        ps.addObject()
                .put("cuenta", "COMISIONES_POR_COBRAR")
                .put("debe", total)
                .put("haber", "0.00")
                .put("moneda", "BOB");
        BigDecimal neto = new BigDecimal(total).subtract(new BigDecimal(imp));
        if (neto.signum() > 0) {
            ps.addObject()
                    .put("cuenta", "INGRESO_COMISIONES")
                    .put("debe", "0.00")
                    .put("haber", neto.toPlainString())
                    .put("moneda", "BOB");
        }
        if (new BigDecimal(imp).signum() > 0) {
            ps.addObject()
                    .put("cuenta", "IMPUESTO_POR_PAGAR")
                    .put("debe", "0.00")
                    .put("haber", imp)
                    .put("moneda", "BOB");
        }
        JsonNode carga = JSON.createObjectNode().put("moneda", "BOB").set("asiento", asiento);
        var r = procesar(evento(UUID.randomUUID(), "tarifas.comision_devengada", carga));
        assertThat(r.resultado()).isEqualTo(ConsumoDeAsientos.Resultado.REGISTRADO);
        return devengo;
    }

    /** La carga de CU33DevolverComision.autorizar: devengoId, monto, moneda, motivo, total (clave = devolucion). */
    protected static ComisionDevueltaEvento devuelta(UUID devengo, String monto, boolean total) {
        return new ComisionDevueltaEvento(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                devengo,
                new BigDecimal(monto),
                Optional.of(Moneda.BOB),
                total);
    }

    protected ConsumoDeComisionDevuelta.Salida devolver(ComisionDevueltaEvento e) {
        return transaccion.execute(t -> devolucion.procesar(e));
    }

    /** Saldo (debe - haber) del devengo en una cuenta, sumando TODOS sus asientos: el original y sus correcciones. */
    protected BigDecimal saldo(UUID devengo, String codigo) {
        return (BigDecimal) dsl.fetchValue(
                """
                SELECT COALESCE(SUM(m.debe - m.haber), 0)
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE a.origen_tipo = 'COMISION' AND a.origen_id = ? AND c.codigo = ?
                """,
                devengo,
                codigo);
    }

    protected List<Record> lineas(UUID asiento) {
        return new ArrayList<>(dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber, m.moneda
                  FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE m.asiento_id = ? ORDER BY c.codigo
                """,
                asiento));
    }

    /** Suma del debe ({@code debe = true}) o del haber de un asiento: la columna sale de una lista cerrada, sin concatenar. */
    protected BigDecimal suma(UUID asiento, String columna) {
        boolean debe =
                switch (columna) {
                    case "debe" -> true;
                    case "haber" -> false;
                    default -> throw new IllegalArgumentException("columna no admitida: " + columna);
                };
        return (BigDecimal) dsl.fetchValue(
                """
                SELECT SUM(CASE WHEN ? THEN debe ELSE haber END)
                  FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?
                """,
                debe,
                asiento);
    }

    protected void evidencia(String caso, UUID asiento) {
        for (Record l : lineas(asiento)) {
            String rol =
                    l.get(0).equals(cxc) ? "1.2.01 CxC" : l.get(0).equals(ingreso) ? "4.1 ingreso" : "2.2.01 impuesto";
            System.out.printf("EVIDENCIA %s · %s debe=%s haber=%s %s%n", caso, rol, l.get(1), l.get(2), l.get(3));
        }
        System.out.printf(
                "EVIDENCIA %s · SUMA debe=%s haber=%s%n", caso, suma(asiento, "debe"), suma(asiento, "haber"));
    }
}
