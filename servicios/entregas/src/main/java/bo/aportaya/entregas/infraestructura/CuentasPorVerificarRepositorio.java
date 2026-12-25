package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.CuentaEnEspera;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-18 · la cola de cuentas destino que esperan a un operador. No selecciona el numero cifrado, el hash ni el documento:
 * lo que sale es el enmascarado y el titular, que es lo que hay que cotejar.
 */
@Component
public class CuentasPorVerificarRepositorio {

    /**
     * Las PENDIENTE y EN_REVISION, la que mas espera primero; sin fecha (anteriores a guardarla) antes que todas. El cursor
     * es (fecha, id) y la fecha puede ser nula: la pagina anterior termino entre las que no la tienen.
     */
    public List<CuentaEnEspera> pagina(
            DSLContext dsl, UUID operador, OffsetDateTime despuesDeFecha, UUID despuesDeId, int filas) {
        return dsl.fetch(
                        """
                        SELECT c.id, c.usuario_id, c.estado_verificacion, c.entidad_financiera, c.tipo_cuenta, c.moneda,
                               c.numero_enmascarado, c.titular_nombre, c.en_espera_desde,
                               CASE WHEN c.usuario_id = ?::uuid THEN 'TITULAR'
                                    WHEN c.estado_verificacion = 'EN_REVISION' AND d.verificada_por = ?::uuid THEN 'LA_RECHAZO'
                               END AS motivo_no_puede
                          FROM entregas.cuenta_bancaria_beneficiario c
                          LEFT JOIN entregas.verificacion_cuenta_destino d ON d.id::text = c.verificacion_ref
                         WHERE c.estado_verificacion IN ('PENDIENTE', 'EN_REVISION')
                           AND (?::uuid IS NULL
                                OR (?::timestamptz IS NULL AND (c.en_espera_desde IS NOT NULL OR c.id > ?::uuid))
                                OR (c.en_espera_desde, c.id) > (?::timestamptz, ?::uuid))
                         ORDER BY c.en_espera_desde NULLS FIRST, c.id
                         LIMIT ?""",
                        operador,
                        operador,
                        despuesDeId,
                        despuesDeFecha,
                        despuesDeId,
                        despuesDeFecha,
                        despuesDeId,
                        filas)
                .map(r -> new CuentaEnEspera(
                        r.get("id", UUID.class),
                        r.get("usuario_id", UUID.class),
                        r.get("estado_verificacion", String.class),
                        r.get("entidad_financiera", String.class),
                        r.get("tipo_cuenta", String.class),
                        r.get("moneda", String.class).strip(),
                        r.get("numero_enmascarado", String.class),
                        r.get("titular_nombre", String.class),
                        r.get("en_espera_desde", OffsetDateTime.class),
                        r.get("motivo_no_puede", String.class)));
    }

    /** Regla 90.2.7 · una fila por persona mostrada: quien la leyo, cuando y desde donde. Nunca el dato en si. */
    public void registrarLectura(
            DSLContext dsl, UUID consultor, List<UUID> titulares, String ip, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.registro_acceso_datos
                    (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion, cantidad_registros,
                     ip_origen, fecha_hora)
                SELECT ?::uuid, t.titular, 'CUENTA_BANCARIA', 'BUSQUEDA', 'CU-18: cola de cuentas destino por verificar', 1,
                       CAST(? AS inet), ?::timestamptz
                  FROM unnest(?::uuid[]) AS t(titular)""",
                consultor,
                ip,
                ahora,
                titulares.toArray(UUID[]::new));
    }
}
