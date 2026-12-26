package bo.aportaya.cumplimiento;

import java.util.List;
import java.util.UUID;

/** Lo comun a las pruebas de volver a medir (R-UIF-23): corregir una cotizacion y leer que quedo. */
abstract class EscenarioDeCorreccion extends EscenarioDeUmbrales {
    /** Lo que hace tarifas al autorizar la correccion: la vieja deja de regir y entra la nueva, juntas. */
    protected static void corregir(String fecha, String bolivianosPorDolar) {
        dslFixtura.transaction(t -> {
            t.dsl()
                    .execute(
                            """
                            UPDATE catalogo.tipo_cambio SET reemplazado_en = now()
                             WHERE fecha = ?::date AND fuente = 'MANUAL' AND reemplazado_en IS NULL
                            """,
                            fecha);
            t.dsl()
                    .execute(
                            """
                            INSERT INTO catalogo.tipo_cambio
                                (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en)
                            VALUES (gen_random_uuid(), 'USD', 'BOB', ?::date, ?::numeric, 'MANUAL', 'https://ejemplo.invalid/', now())
                            """,
                            fecha,
                            bolivianosPorDolar);
        });
    }

    protected UUID cargar(String monto, String moneda, int dia) {
        UUID id = confirmar("RECARGA", monto, moneda, mediodia(dia));
        avisar(id);
        return id;
    }

    /** Las medidas viejas y nuevas de una operacion, de la primera correccion a la ultima. */
    protected List<String> medidas(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT usd_anterior || ' -> ' || usd_nuevo FROM cumplimiento.medicion_corregida_uif
                         WHERE transaccion_id = ? ORDER BY corregida_en
                        """,
                        id)
                .getValues(0, String.class);
    }

    /** Lo que da ahora el formulario de esa operacion, de la primera vez que se lo midio de nuevo a la ultima. */
    protected List<String> deNuevo(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT v.usd_medido || ' ' || v.alcanza FROM cumplimiento.formulario_medido_de_nuevo_uif v
                          JOIN cumplimiento.registro_operacion_relevante r ON r.id = v.registro_operacion_id
                         WHERE r.transaccion_id = ? ORDER BY v.medido_en
                        """,
                        id)
                .getValues(0, String.class);
    }

    protected static String formulario(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT concat_ws(' ', id, monto_equivalente_usd, tipo_cambio_aplicado, cotizacion_id, monto_acumulado_ventana)
                          FROM cumplimiento.registro_operacion_relevante WHERE transaccion_id = ?
                        """,
                        id)
                .getValues(0, String.class)
                .toString();
    }
}
