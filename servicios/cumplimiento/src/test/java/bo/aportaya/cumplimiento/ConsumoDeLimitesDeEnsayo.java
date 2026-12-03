package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.dominio.ConsumoDeLimites;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * DOBLE de prueba de {@link ConsumoDeLimites} (regla 65): responde lo que {@code nucleo-financiero} responderia por su
 * contrato {@code consultarConsumoDeLimites}, leyendo las tablas de la base de PRUEBA donde las fixturas de estas
 * pruebas escriben el consumo. Solo existe en {@code src/test}: el codigo de produccion de cumplimiento no lee el
 * esquema ajeno (H4.S5.M2). Replica la semantica del productor: filas cuya ventana contiene el instante, la moneda de
 * la cuenta, 404 si la cuenta no existe. Lo que el productor real hace esta probado en
 * {@code ConsumoDeLimitesRepositorioTest} de nucleo-financiero.
 */
final class ConsumoDeLimitesDeEnsayo implements ConsumoDeLimites {

    private final DSLContext dsl;

    ConsumoDeLimitesDeEnsayo(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Respuesta de(UUID cuentaBilleteraId) {
        var cuenta = dsl.fetchOne(
                "SELECT nivel_debida_diligencia, moneda FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                cuentaBilleteraId);
        if (cuenta == null) {
            return Respuesta.inexistente();
        }
        String moneda = cuenta.get("moneda", String.class);
        var consumos = dsl.fetch(
                        """
                        SELECT limite_id, monto_acumulado, cantidad_acumulada
                          FROM nucleo_financiero.consumo_limite
                         WHERE cuenta_billetera_id = ? AND now() BETWEEN ventana_inicio AND ventana_fin
                         ORDER BY limite_id, ventana_inicio
                        """,
                        cuentaBilleteraId)
                .map(f -> new Consumo(
                        f.get("limite_id", UUID.class),
                        f.get("monto_acumulado", BigDecimal.class),
                        moneda,
                        f.get("cantidad_acumulada", Integer.class)));
        return Respuesta.leida(
                new Lectura(cuentaBilleteraId, cuenta.get("nivel_debida_diligencia", String.class), consumos));
    }
}
