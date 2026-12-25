package bo.aportaya.identidad.socios.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * MKT Ola 2 (CU-145, R0-H5 de #639): el rastro de la cuenta del usuario de un socio en {@code comun.bitacora_evento}
 * (append-only, encadenada por hash en la base; regla 90.2.7 y 96.8.3). No es la bitacora del personal interno
 * ({@code BitacoraDeCuenta}: eventos {@code usuario_interno_*} y aviso a los oficiales): el socio es externo.
 *
 * <p>Queda quien (el titular), desde donde (ip y agente del pedido) y con que correlacion. Nunca el token, la clave ni
 * el correo (regla 90.2.1). Patron nativo: {@code aportes/.../AuditoriaRepositorio}; los hashes los pone el disparador.
 */
@Component
public class BitacoraDeSocio {

    static final String ROL_DEL_TITULAR = "TITULAR_DE_LA_CUENTA";

    /** La persona acepto la invitacion de socio: eligio su clave y enrolo su TOTP. */
    public void invitacionAceptada(
            DSLContext dsl,
            UUID usuarioId,
            int sesionesCerradas,
            String ip,
            String agente,
            UUID correlacion,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, ip_origen, agente_usuario,
                     correlation_id, valor_nuevo, motivo, fecha_hora)
                VALUES (?, 'usuario', ?, 'ACTUALIZACION', ?, ?, 'API_PUBLICA', ?::inet, ?, ?,
                        jsonb_build_object('evento', 'INVITACION_SOCIO_ACEPTADA', 'sesionesCerradas', ?::int),
                        'CU-145: el usuario del socio acepto su invitacion (clave y TOTP)', ?::timestamptz)
                """,
                UUID.randomUUID(),
                usuarioId,
                usuarioId,
                ROL_DEL_TITULAR,
                ip == null || ip.isBlank() ? null : ip,
                agente == null ? null : agente.length() > 255 ? agente.substring(0, 255) : agente,
                correlacion,
                sesionesCerradas,
                ahora);
    }
}
