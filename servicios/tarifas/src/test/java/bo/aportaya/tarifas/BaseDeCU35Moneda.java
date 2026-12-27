package bo.aportaya.tarifas;

import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/**
 * Ayudantes de las pruebas de la moneda del cierre mensual de CU-35 (EJEC-7b, B-10, regla 91.1.2): devengos cobrados y
 * costos en una moneda dada, periodos propios ({@code 2200-nn}, append-only, no se limpian entre pruebas: cada prueba
 * usa el suyo) y lecturas de las liquidaciones y eventos del periodo.
 */
abstract class BaseDeCU35Moneda extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected String corto() {
        return SufijoUnico.nuevo();
    }

    protected String periodoDe(int indice) {
        return "22%02d-%02d".formatted(indice / 12, indice % 12 + 1);
    }

    /** Devenga y cobra `cuantos` por 18.00 en la moneda dada. Devuelve lo cobrado. */
    protected BigDecimal cobrados(String periodo, int cuantos, String moneda) {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto(), moneda);
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        for (int i = 0; i < cuantos; i++) {
            facturacion.devengoCobrado(concepto, tarifario, fixtura.usuario(), "18.00", periodo, moneda);
        }
        return new BigDecimal("18.00").multiply(BigDecimal.valueOf(cuantos));
    }

    /** Un costo de proveedor del periodo; {@code proveedor_id} tiene FK a {@code aportes.proveedor_pago}. */
    protected void costoDeProveedor(String periodo, String total, String moneda) {
        UUID proveedor = UUID.randomUUID();
        dslFixtura.execute(
                """
                insert into aportes.proveedor_pago
                  (id, codigo, nombre, tipo, url_base, referencia_credenciales, comision_fija, comision_porcentual,
                   soporta_webhook, soporta_consulta_estado, activo, prioridad)
                values (?, ?, 'sintetico', 'PASARELA', 'https://pasarela.test', 'vault://x', 0, 0, false, false, true, 99)
                """,
                proveedor,
                "C" + SufijoUnico.nuevo());
        dslFixtura.execute(
                """
                insert into tarifas.costo_proveedor_operacion (proveedor_id, tipo_operacion, costo_total, moneda, periodo)
                values (?, 'COBRO_QR', ?::numeric, ?, ?)
                """,
                proveedor,
                total,
                moneda,
                periodo);
    }

    protected int liquidacionesDe(String periodo) {
        return contar("SELECT count(*)::int FROM tarifas.liquidacion_ingresos WHERE periodo = ?", periodo);
    }

    /** Los dos eventos del cierre (cerrada y descuadrada) cuelgan del periodo o de la liquidacion. */
    protected int eventosDelPeriodo(String periodo) {
        return contar(
                "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? OR payload->>'periodo' = ?",
                UUID.nameUUIDFromBytes(periodo.getBytes(StandardCharsets.UTF_8)),
                periodo);
    }

    /** Las liquidaciones del periodo, una linea por moneda: moneda, cobrado, costo, neto (sin datos de personas). */
    protected List<String> filasDe(String periodo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT coalesce(moneda, '-') AS m, total_cobrado, total_costo_proveedores, ingreso_neto
                          FROM tarifas.liquidacion_ingresos WHERE periodo = ? ORDER BY moneda NULLS FIRST
                        """,
                        periodo)
                .map(f -> f.get("m", String.class).trim() + " cobrado=" + f.get(1) + " costo=" + f.get(2) + " neto="
                        + f.get(3));
    }

    protected int cerradasEn(String periodo, String moneda) {
        return contar(
                """
                SELECT count(*)::int FROM tarifas.evento_dominio
                 WHERE tipo = 'tarifas.liquidacion_cerrada' AND payload->>'periodo' = ? AND payload->>'moneda' = ?
                """,
                periodo,
                moneda);
    }
}
