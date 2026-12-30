package bo.aportaya.identidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-04 §2a · los fallos de una cuenta separados por de donde vienen. Un telefono es CONOCIDO si esa persona ya abrio una sesion
 * en el y no se lo revoco. Quien no tiene cuenta se cuenta igual, por lo que escribio: la respuesta no puede ser distinta.
 */
@Component
public class IntentosDeIngresoRepositorio {

    /**
     * @param conocido el telefono de este intento es de la persona
     * @param propios los fallos del mismo telefono conocido; si no lo es, los del mismo telefono o la misma red
     * @param ultimo cuando fue el ultimo de los propios
     * @param ajenos todos los fallos desde telefonos no conocidos, vengan de donde vengan
     * @param conEsteDato los ajenos que se escribieron con este mismo telefono o correo
     * @param codigosMalos los ajenos con la clave buena y un codigo que no servia
     */
    public record Fallos(
            boolean conocido,
            int propios,
            Optional<OffsetDateTime> ultimo,
            int ajenos,
            int conEsteDato,
            int codigosMalos) {}

    public Fallos contar(
            DSLContext dsl,
            Optional<UUID> usuarioId,
            String identificador,
            String huella,
            String ip,
            OffsetDateTime desde) {
        UUID usuario = usuarioId.orElse(null);
        return dsl.fetchOptional(
                        """
                        WITH conocidos AS (
                          SELECT d.huella FROM identidad.dispositivo d
                           WHERE d.usuario_id = ?::uuid AND d.revocado_en IS NULL
                             AND EXISTS (SELECT 1 FROM identidad.sesion s WHERE s.dispositivo_id = d.id)
                        ), este AS (
                          SELECT EXISTS (SELECT 1 FROM conocidos c WHERE c.huella = ?) AS conocido, ?::inet AS ip, ?::varchar AS huella
                        ), intentos AS (
                          SELECT i.fecha_hora, i.exitoso, i.motivo_fallo, i.ip_origen, i.huella_dispositivo,
                                 i.identificador_usado = ? AS este_dato,
                                 EXISTS (SELECT 1 FROM conocidos c WHERE c.huella = i.huella_dispositivo) AS conocido
                            FROM identidad.intento_autenticacion i
                           WHERE (i.usuario_id = ?::uuid
                                  OR (?::uuid IS NULL AND i.usuario_id IS NULL AND i.identificador_usado = ?))
                             AND i.fecha_hora > ?::timestamptz
                        ), fallos AS (
                          SELECT i.fecha_hora, i.conocido, i.este_dato, i.motivo_fallo,
                                 CASE WHEN e.conocido
                                      THEN i.huella_dispositivo = e.huella
                                           AND i.fecha_hora > COALESCE(
                                             (SELECT max(b.fecha_hora) FROM intentos b
                                               WHERE b.exitoso AND b.huella_dispositivo = e.huella), '-infinity')
                                      ELSE NOT i.conocido
                                           AND (i.huella_dispositivo = e.huella
                                                OR CASE WHEN family(e.ip) = 6 AND family(i.ip_origen) = 6
                                                        THEN i.ip_origen << network(set_masklen(e.ip, 64))
                                                        ELSE host(i.ip_origen) = host(e.ip) END)
                                 END AS propio
                            FROM intentos i CROSS JOIN este e
                           WHERE NOT i.exitoso AND i.motivo_fallo IN ('CREDENCIAL_INVALIDA', 'TOKEN_VENCIDO')
                        )
                        SELECT (SELECT conocido FROM este) AS conocido,
                               count(*) FILTER (WHERE propio) AS propios,
                               max(fecha_hora) FILTER (WHERE propio) AS ultimo,
                               count(*) FILTER (WHERE NOT conocido) AS ajenos,
                               count(*) FILTER (WHERE NOT conocido AND este_dato) AS con_este_dato,
                               count(*) FILTER (WHERE NOT conocido AND motivo_fallo = 'TOKEN_VENCIDO') AS codigos_malos
                          FROM fallos
                        """,
                        usuario,
                        huella,
                        ip,
                        huella,
                        identificador,
                        usuario,
                        usuario,
                        identificador,
                        desde)
                .map(f -> new Fallos(
                        Boolean.TRUE.equals(f.get("conocido", Boolean.class)),
                        f.get("propios", Integer.class),
                        Optional.ofNullable(f.get("ultimo", OffsetDateTime.class)),
                        f.get("ajenos", Integer.class),
                        f.get("con_este_dato", Integer.class),
                        f.get("codigos_malos", Integer.class)))
                .orElseThrow();
    }

    /**
     * Los fallos que salieron de una red, contra CUALQUIER cuenta, exista o no: una misma red IPv6 (/64) o la misma direccion
     * IPv4. Es el freno para quien prueba una clave en muchas cuentas, que el conteo por cuenta no ve.
     */
    public int fallosDeLaRed(DSLContext dsl, String ip, OffsetDateTime desde) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*)::int FROM identidad.intento_autenticacion i
                         WHERE i.ip_origen <<= network(set_masklen(?::inet, CASE family(?::inet) WHEN 6 THEN 64 ELSE 32 END))
                           AND i.fecha_hora > ?::timestamptz
                           AND NOT i.exitoso AND i.motivo_fallo IN ('CREDENCIAL_INVALIDA', 'TOKEN_VENCIDO')
                        """,
                        ip,
                        ip,
                        desde)
                .get(0, Integer.class);
    }

    /** Las veces que la clave actual no coincidio al querer cambiarla, desde el ultimo cambio de clave. */
    public record FallosDelCambio(int cuantos, Optional<OffsetDateTime> ultimo) {}

    public FallosDelCambio fallosAlCambiarLaClave(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchOptional(
                        """
                        SELECT count(*) AS cuantos, max(i.fecha_hora) AS ultimo
                          FROM identidad.intento_autenticacion i
                         WHERE i.usuario_id = ? AND i.motivo_fallo = ?
                           AND i.fecha_hora > GREATEST(?::timestamptz,
                                 (SELECT c.cambiada_en FROM identidad.credencial_acceso c WHERE c.usuario_id = i.usuario_id))
                        """,
                        usuarioId,
                        AccesoRepositorio.CLAVE_ACTUAL_INVALIDA,
                        desde)
                .map(f -> new FallosDelCambio(
                        f.get("cuantos", Integer.class), Optional.ofNullable(f.get("ultimo", OffsetDateTime.class))))
                .orElseThrow();
    }
}
