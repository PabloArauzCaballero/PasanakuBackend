package bo.aportaya.identidad;

import org.jooq.DSLContext;

/**
 * La politica de token {@code SEGUNDO_FACTOR} (sembrada en produccion por {@code 13-politicas-de-token}): sin ella el
 * codigo de segundo factor no puede emitirse (F1.L4.M16, fail-closed). Mismos valores que la semilla.
 */
final class PoliticaDeSegundoFactor {

    private PoliticaDeSegundoFactor() {}

    static void sembrar(DSLContext dsl) {
        dsl.execute(
                """
                INSERT INTO identidad.politica_token
                    (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora,
                     cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido,
                     invalida_anteriores, vigente_desde)
                VALUES ('SEGUNDO_FACTOR', 300, 6, 3, 3, 60, 10, 'SMS,WHATSAPP,APP_AUTENTICADORA', FALSE, TRUE,
                        '2026-01-01T00:00:00-04:00'::timestamptz)
                ON CONFLICT (proposito, vigente_desde) DO NOTHING
                """);
    }
}
