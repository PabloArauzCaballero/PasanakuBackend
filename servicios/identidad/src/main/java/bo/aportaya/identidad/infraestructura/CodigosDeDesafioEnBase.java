package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.dominio.puertos.CodigosDeDesafio;
import bo.aportaya.plataforma.datos.Datos;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * F1.L4.M16 · los codigos de segundo factor en {@code identidad.token_verificacion} (proposito {@code SEGUNDO_FACTOR}, tipo
 * {@code OTP}): hash con pepper, vencimiento, intentos y estado, en la base y no en un mapa del proceso. Dos replicas (o un
 * reinicio) comparten lo mismo.
 *
 * <p>Las filas son de la persona pero las escribe el proceso de identidad, igual que el resto de los tokens: se usa el rol de
 * sistema solo lo que dura cada sentencia ({@link Datos#comoSistema}), y exige una transaccion abierta (la del ingreso o del
 * step-up que lo llama), asi un codigo emitido en una peticion que revierte no queda vivo.
 *
 * <p>Con el codigo van el proposito y la huella de la operacion, en sus columnas y tambien DENTRO del hash: una fila sin ellas
 * (las de una version anterior) no coincide con ninguna operacion, y una version anterior no acepta las que las llevan.
 */
@Repository
public class CodigosDeDesafioEnBase implements CodigosDeDesafio {

    private static final String PROPOSITO = "SEGUNDO_FACTOR";
    private static final String CANAL = "CORREO";
    /** Los de entrar por un lado y los de confirmar por otro. Uno sin proposito (version anterior) cuenta en los dos. */
    private static final String DEL_MISMO_LADO =
            " AND (proposito_operacion IS NULL OR (proposito_operacion = 'INGRESO') = ?)";

    private static final String VIVO_CON_LOCK =
            """
            SELECT id, hash_token FROM identidad.token_verificacion
            WHERE usuario_id = ? AND proposito = ? AND proposito_operacion = ? AND huella_operacion = ?
              AND estado IN ('EMITIDO','ENVIADO') AND expira_en > ?::timestamptz
            ORDER BY emitido_en DESC LIMIT 1 FOR UPDATE
            """;
    private static final String CONSUMIR =
            """
            UPDATE identidad.token_verificacion SET estado = 'CONSUMIDO', consumido_en = ?::timestamptz
            WHERE id = ? AND estado IN ('EMITIDO','ENVIADO')
            """;
    private static final String BLOQUEAR =
            """
            UPDATE identidad.token_verificacion SET estado = 'BLOQUEADO_POR_INTENTOS', intentos_fallidos = 1,
            invalidado_en = ?::timestamptz
            WHERE id = ? AND estado IN ('EMITIDO','ENVIADO')
            """;

    private final DSLContext dsl;
    private final SecretoDeInvitacion secretos;

    public CodigosDeDesafioEnBase(DSLContext dsl, SecretoDeInvitacion secretos) {
        this.dsl = dsl;
        this.secretos = secretos;
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    private String huella(UUID usuarioId, OperacionAConfirmar operacion, String codigo) {
        return secretos.firmar(
                "desafio-factor",
                String.join(":", usuarioId.toString(), operacion.proposito(), operacion.huella(), codigo));
    }

    @Override
    public UUID guardar(
            UUID usuarioId, OperacionAConfirmar operacion, String codigo, Instant ahora, Duration vigencia) {
        return Datos.comoSistema(dsl, () -> {
            var politica = dsl.fetchOne(
                    """
                    SELECT id, max_intentos_validacion FROM identidad.politica_token
                    WHERE proposito = ? AND vigente_desde <= ?::timestamptz
                    ORDER BY vigente_desde DESC LIMIT 1
                    """,
                    PROPOSITO,
                    utc(ahora));
            if (politica == null) {
                throw new IllegalStateException(
                        "Falta la politica de token " + PROPOSITO + " (sembrar 13-politicas-de-token)");
            }
            dsl.execute(
                    """
                    UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                    motivo_invalidacion = 'REEMITIDO_POR_NUEVO_DESAFIO'
                    WHERE usuario_id = ? AND proposito = ? AND estado IN ('EMITIDO','ENVIADO')
                    """
                            + DEL_MISMO_LADO,
                    utc(ahora),
                    usuarioId,
                    PROPOSITO,
                    operacion.esIngreso());
            UUID id = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito,
                    hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en, expira_en,
                    intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario, correlation_id,
                    clave_idempotencia, uso_unico, clicks, proposito_operacion, huella_operacion)
                    VALUES (?, ?, ?, 'OTP', ?, ?, 'HMAC-SHA256', ?, 'desafio', 'EMITIDO', ?::timestamptz,
                    ?::timestamptz, 0, ?, 0, '0.0.0.0'::inet, 'identidad', ?, ?, true, 0, ?, ?)
                    """,
                    id,
                    usuarioId,
                    politica.get("id", UUID.class),
                    PROPOSITO,
                    huella(usuarioId, operacion, codigo),
                    CANAL,
                    utc(ahora),
                    utc(ahora.plus(vigencia)),
                    politica.get("max_intentos_validacion", Short.class),
                    UUID.randomUUID(),
                    "FACTOR:" + id,
                    operacion.proposito(),
                    operacion.huella());
            return id;
        });
    }

    @Override
    public void marcarEntregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                UPDATE identidad.token_verificacion SET estado = 'ENVIADO', enviado_en = ?::timestamptz
                WHERE usuario_id = ? AND proposito = ? AND estado = 'EMITIDO' AND expira_en > ?::timestamptz
                """
                                + DEL_MISMO_LADO,
                        utc(ahora),
                        usuarioId,
                        PROPOSITO,
                        utc(ahora),
                        operacion.esIngreso()));
    }

    @Override
    public void descartar(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                        """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'CANAL_NO_ENTREGO'
                WHERE usuario_id = ? AND proposito = ? AND estado IN ('EMITIDO','ENVIADO')
                """
                                + DEL_MISMO_LADO,
                        utc(ahora),
                        usuarioId,
                        PROPOSITO,
                        operacion.esIngreso()));
    }

    @Override
    public boolean entregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchExists(dsl.selectOne()
                        .from("identidad.token_verificacion")
                        .where(
                                """
                                usuario_id = ? AND proposito = ? AND proposito_operacion = ? AND huella_operacion = ?
                                AND estado = 'ENVIADO' AND expira_en > ?::timestamptz
                                """,
                                usuarioId,
                                PROPOSITO,
                                operacion.proposito(),
                                operacion.huella(),
                                utc(ahora))));
    }

    @Override
    public Optional<Instant> ultimoSinUsar(UUID usuarioId, OperacionAConfirmar operacion) {
        return Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                        """
                                SELECT max(enviado_en) FROM identidad.token_verificacion
                                 WHERE usuario_id = ? AND proposito = ? AND estado <> 'CONSUMIDO'
                                """
                                + DEL_MISMO_LADO,
                        usuarioId,
                        PROPOSITO,
                        operacion.esIngreso())
                .map(fila -> fila.get(0, OffsetDateTime.class))
                .map(OffsetDateTime::toInstant));
    }

    @Override
    public boolean consumir(UUID usuarioId, OperacionAConfirmar operacion, String presentado, Instant ahora) {
        return Datos.comoSistema(dsl, () -> {
            var fila = dsl.fetchOne(
                    VIVO_CON_LOCK, usuarioId, PROPOSITO, operacion.proposito(), operacion.huella(), utc(ahora));
            if (fila == null) {
                return false;
            }
            boolean coincide = MessageDigest.isEqual(
                    fila.get("hash_token", String.class).getBytes(StandardCharsets.UTF_8),
                    huella(usuarioId, operacion, presentado == null ? "" : presentado)
                            .getBytes(StandardCharsets.UTF_8));
            // Un solo uso, acierte o no: el intento fallido tambien mata el codigo (BLOQUEADO_POR_INTENTOS).
            dsl.execute(coincide ? CONSUMIR : BLOQUEAR, utc(ahora), fila.get("id", UUID.class));
            return coincide;
        });
    }
}
