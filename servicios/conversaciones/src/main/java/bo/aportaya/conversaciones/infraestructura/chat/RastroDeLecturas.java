package bo.aportaya.conversaciones.infraestructura.chat;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * Regla 90.2.7 · quien leyo contenido de chat de quien, cuantas filas, cuando y desde donde, en
 * {@code comun.registro_acceso_datos} y en la misma transaccion que la lectura. Brecha L1-A2: el catalogo
 * {@code tipo_dato} no tiene un valor de chat, asi que se usa {@code FICHA_PARTICIPANTE} y la justificacion nombra el
 * recurso por su id (nunca su contenido). Cambio pedido: sumar {@code MENSAJE_CHAT} y {@code ADJUNTO_CHAT} (modelo 09).
 */
@Repository
public class RastroDeLecturas {

    public void registrar(
            DSLContext dsl,
            UUID consultor,
            UUID afectado,
            String justificacion,
            int filas,
            String ip,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.registro_acceso_datos
                    (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion, cantidad_registros,
                     ip_origen, fecha_hora)
                VALUES (?, ?, 'FICHA_PARTICIPANTE', 'LECTURA', ?, ?, CAST(? AS inet), CAST(? AS timestamptz))""",
                consultor,
                afectado,
                justificacion,
                filas,
                ip,
                ahora);
    }
}
