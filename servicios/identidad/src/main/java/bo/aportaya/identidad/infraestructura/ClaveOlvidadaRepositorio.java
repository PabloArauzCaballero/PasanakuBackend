package bo.aportaya.identidad.infraestructura;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los codigos con que una persona recupera su clave (CU-09 §4): {@code token_verificacion} con proposito
 * {@code RECUPERACION_CONTRASENA}. Solo se guarda el hash con pepper, ligado al pedido y a la persona.
 *
 * <p>El identificador del pedido ES el del token: lo genera el cliente, asi un reintento es el mismo pedido y ningun
 * identificador que devuelva el servidor dice si la cuenta existe.
 */
@Component
public class ClaveOlvidadaRepositorio {

    public static final String PROPOSITO = "RECUPERACION_CONTRASENA";

    private static final String CANAL_NO_ENTREGO = "CANAL_NO_ENTREGO";

    private final SecretoDeInvitacion secretos;

    public ClaveOlvidadaRepositorio(SecretoDeInvitacion secretos) {
        this.secretos = secretos;
    }

    /** La politica sembrada: de ella sale todo numero que esta recuperacion usa. */
    public record Politica(
            UUID id,
            int vigenciaSegundos,
            int digitos,
            int intentos,
            int porHora,
            int esperaEntrePedidosSegundos,
            int porDia) {}

    /** Un codigo ya emitido, con su candado tomado. */
    public record Emitido(
            UUID id,
            UUID usuarioId,
            String hash,
            String estado,
            OffsetDateTime expiraEn,
            OffsetDateTime consumidoEn,
            int intentosFallidos,
            int maxIntentos) {

        /** Consumido tambien admite: es la repeticion de una confirmacion cuya respuesta se perdio. */
        public boolean admiteIntentos() {
            return intentosFallidos < maxIntentos
                    && (consumido() || "EMITIDO".equals(estado) || "ENVIADO".equals(estado));
        }

        public boolean consumido() {
            return "CONSUMIDO".equals(estado);
        }
    }

    /** Un codigo por emitir. El plano no sale de este valor: a la base va su hash. */
    public record Nuevo(
            UUID pedidoId,
            UUID usuarioId,
            UUID dispositivoId,
            String codigo,
            String correo,
            String ip,
            String agente,
            UUID correlacion) {
        @Override
        public String toString() {
            return "Nuevo[pedidoId=" + pedidoId + "]";
        }
    }

    public Politica politica(DSLContext dsl, OffsetDateTime ahora) {
        var fila = dsl.fetchOne(
                """
                SELECT id, ttl_segundos, longitud_codigo::int AS digitos, max_intentos_validacion::int AS intentos,
                       max_reenvios_por_hora::int + 1 AS por_hora, cooldown_reenvio_segundos::int AS espera,
                       max_emisiones_por_dia::int AS por_dia
                  FROM identidad.politica_token
                 WHERE proposito = ? AND vigente_desde <= ?::timestamptz
                 ORDER BY vigente_desde DESC LIMIT 1
                """,
                PROPOSITO,
                ahora);
        if (fila == null) {
            throw new IllegalStateException(
                    "Falta la politica de token " + PROPOSITO + " (sembrar 13-politicas-de-token)");
        }
        return new Politica(
                fila.get("id", UUID.class),
                fila.get("ttl_segundos", Integer.class),
                fila.get("digitos", Integer.class),
                fila.get("intentos", Integer.class),
                fila.get("por_hora", Integer.class),
                fila.get("espera", Integer.class),
                fila.get("por_dia", Integer.class));
    }

    /** ¿Entra un pedido mas en el cupo de la persona (espera, hora y dia)? */
    public boolean hayCupo(DSLContext dsl, UUID usuarioId, Politica politica, OffsetDateTime ahora) {
        var cuenta = dsl.fetchOne(
                """
                SELECT count(*)::int AS dia,
                       count(*) FILTER (WHERE emitido_en > ?::timestamptz)::int AS hora,
                       count(*) FILTER (WHERE emitido_en > ?::timestamptz)::int AS recien
                  FROM identidad.token_verificacion
                 WHERE usuario_id = ? AND proposito = ? AND emitido_en > ?::timestamptz
                   AND motivo_invalidacion IS DISTINCT FROM ?
                """,
                ahora.minusHours(1),
                ahora.minusSeconds(politica.esperaEntrePedidosSegundos()),
                usuarioId,
                PROPOSITO,
                ahora.minusDays(1),
                CANAL_NO_ENTREGO);
        return cuenta.get("dia", Integer.class) < politica.porDia()
                && cuenta.get("hora", Integer.class) < politica.porHora()
                && cuenta.get("recien", Integer.class) == 0;
    }

    /** {@code false} si ese pedido ya existia: un reintento no emite otro codigo ni cambia el que hay. */
    public boolean emitir(DSLContext dsl, Nuevo nuevo, Politica politica, OffsetDateTime ahora) {
        UUID pedidoId = nuevo.pedidoId();
        UUID usuarioId = nuevo.usuarioId();
        return dsl.execute(
                        """
                        INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, dispositivo_id, tipo_token,
                        proposito, hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en,
                        expira_en, intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario, correlation_id,
                        clave_idempotencia, longitud, uso_unico, clicks)
                        VALUES (?, ?, ?, ?, 'OTP', ?, ?, 'HMAC-SHA256', 'CORREO', ?, 'EMITIDO', ?::timestamptz,
                        ?::timestamptz, 0, ?, 0, ?::inet, ?, ?, ?, ?, true, 0)
                        ON CONFLICT DO NOTHING
                        """,
                        pedidoId,
                        usuarioId,
                        politica.id(),
                        nuevo.dispositivoId(),
                        PROPOSITO,
                        huella(pedidoId, usuarioId, nuevo.codigo()),
                        TextoDeVerificacion.enmascarar(nuevo.correo()),
                        ahora,
                        ahora.plusSeconds(politica.vigenciaSegundos()),
                        politica.intentos(),
                        nuevo.ip(),
                        TextoDeVerificacion.limitar(nuevo.agente(), 255),
                        nuevo.correlacion(),
                        "CLAVE:" + pedidoId,
                        politica.digitos())
                == 1;
    }

    /** Uno nuevo invalida los anteriores: hay un solo codigo vivo por persona. */
    public void invalidarAnteriores(DSLContext dsl, UUID usuarioId, UUID salvoEste, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'REEMPLAZADO_POR_UNO_NUEVO'
                WHERE usuario_id = ? AND proposito = ? AND id <> ? AND estado IN ('EMITIDO','ENVIADO')
                """,
                ahora,
                usuarioId,
                PROPOSITO,
                salvoEste);
    }

    /** Los errores de la persona en las ultimas 24 horas, sumando TODOS sus codigos: pedir otro no los borra. */
    public int erroresDelDia(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return ((Number) dsl.fetchValue(
                        """
                        SELECT COALESCE(sum(intentos_fallidos), 0) FROM identidad.token_verificacion
                        WHERE usuario_id = ? AND proposito = ? AND emitido_en > ?::timestamptz
                        """,
                        usuarioId,
                        PROPOSITO,
                        ahora.minusDays(1)))
                .intValue();
    }

    public void marcarEntregado(DSLContext dsl, UUID pedidoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'ENVIADO', enviado_en = ?::timestamptz
                WHERE id = ? AND proposito = ? AND estado = 'EMITIDO'
                """,
                ahora,
                pedidoId,
                PROPOSITO);
    }

    /** El correo no salio: el codigo muere y no gasta el cupo de la persona. */
    public void descartar(DSLContext dsl, UUID pedidoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = ? WHERE id = ? AND proposito = ? AND estado = 'EMITIDO'
                """,
                ahora,
                CANAL_NO_ENTREGO,
                pedidoId,
                PROPOSITO);
    }

    /** De quien es el pedido, SIN candado: primero se serializa por persona y recien despues se toma la fila. */
    public Optional<UUID> personaDe(DSLContext dsl, UUID pedidoId) {
        return dsl.fetchOptional(
                        "SELECT usuario_id FROM identidad.token_verificacion WHERE id = ? AND proposito = ?",
                        pedidoId,
                        PROPOSITO)
                .map(fila -> fila.get("usuario_id", UUID.class));
    }

    public Emitido paraConfirmar(DSLContext dsl, UUID pedidoId) {
        var fila = dsl.fetchSingle(
                """
                SELECT id, usuario_id, hash_token, estado, expira_en, consumido_en, intentos_fallidos::int AS fallidos,
                       max_intentos::int AS maximo
                  FROM identidad.token_verificacion WHERE id = ? AND proposito = ? FOR UPDATE
                """,
                pedidoId,
                PROPOSITO);
        return new Emitido(
                pedidoId,
                fila.get("usuario_id", UUID.class),
                fila.get("hash_token", String.class),
                fila.get("estado", String.class),
                fila.get("expira_en", OffsetDateTime.class),
                fila.get("consumido_en", OffsetDateTime.class),
                fila.get("fallidos", Integer.class),
                fila.get("maximo", Integer.class));
    }

    public boolean coincide(Emitido emitido, String codigo) {
        return MessageDigest.isEqual(
                emitido.hash().getBytes(StandardCharsets.US_ASCII),
                huella(emitido.id(), emitido.usuarioId(), codigo).getBytes(StandardCharsets.US_ASCII));
    }

    /** Un intento errado. Al llegar al tope el codigo muere, salvo que ya estuviera consumido. */
    public void contarFallo(DSLContext dsl, UUID pedidoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET intentos_fallidos = intentos_fallidos + 1,
                invalidado_en = CASE WHEN estado <> 'CONSUMIDO' AND intentos_fallidos + 1 >= max_intentos
                                     THEN ?::timestamptz ELSE invalidado_en END,
                estado = CASE WHEN estado <> 'CONSUMIDO' AND intentos_fallidos + 1 >= max_intentos
                              THEN 'BLOQUEADO_POR_INTENTOS' ELSE estado END
                WHERE id = ?
                """,
                ahora,
                pedidoId);
    }

    /** Consume el codigo y mata los demas codigos vivos de esa persona, de cualquier proposito que abra algo. */
    public void consumir(DSLContext dsl, Emitido emitido, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'CONSUMIDO', consumido_en = ?::timestamptz
                WHERE id = ? AND estado IN ('EMITIDO','ENVIADO')
                """,
                ahora,
                emitido.id());
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'LA_CLAVE_SE_RECUPERO'
                WHERE usuario_id = ? AND id <> ? AND estado IN ('EMITIDO','ENVIADO')
                  AND proposito IN ('RECUPERACION_CONTRASENA','SEGUNDO_FACTOR','REFRESCO_SESION')
                """,
                ahora,
                emitido.usuarioId(),
                emitido.id());
    }

    /** Cada intento sobre un codigo queda escrito (append-only). */
    public void anotarIntento(
            DSLContext dsl, UUID id, UUID pedidoId, String resultado, String ip, String agente, OffsetDateTime ahora) {
        TextoDeVerificacion.registrarIntento(dsl, id, pedidoId, resultado, ip, agente, ahora);
    }

    private String huella(UUID pedidoId, UUID usuarioId, String codigo) {
        return secretos.firmar("clave-olvidada", pedidoId + ":" + usuarioId + ":" + codigo);
    }
}
