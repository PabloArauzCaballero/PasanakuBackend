package bo.aportaya.identidad.socios.infraestructura;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * MKT Ola 2 (CU-145): el token {@code INVITACION_SOCIO} en {@code identidad.token_verificacion}.
 *
 * <p>Mismo secreto, misma firma HMAC con pimienta y mismas condiciones de vigencia que el token del operador
 * ({@link TokensDeCuentaRepositorio}); el valor plano solo viaja en {@link TokensDeCuentaRepositorio.Emitido} y se
 * descarta (regla 90.2.9). Existe aparte porque la lectura del operador filtra sus tres propositos en el SQL y ese
 * archivo no es del lote L3 (brecha L3-A2 del plan: el cambio exacto es sumar {@code 'INVITACION_SOCIO'} a su
 * {@code IN (...)}).
 *
 * <p>La clave de idempotencia del pedido de publicidad queda en {@code clave_idempotencia} con el prefijo
 * {@value #PREFIJO_CLAVE}: es lo que permite devolver el mismo usuario sin mandar otro correo.
 */
@Repository
public class TokensDeInvitacionDeSocio {

    public static final String PROPOSITO = "INVITACION_SOCIO";
    static final String PREFIJO_CLAVE = "SOCIO:";
    private static final String FIRMA = "cuenta-token";
    private static final String VIGENTE =
            """
            SELECT id, usuario_id, expira_en, intentos_fallidos FROM identidad.token_verificacion
            WHERE hash_token = ? AND proposito = 'INVITACION_SOCIO'
              AND estado IN ('EMITIDO','ENVIADO') AND expira_en > ?::timestamptz
              AND intentos_fallidos < max_intentos
            """;

    private final SecretoDeInvitacion secretos;
    private final SecureRandom azar = new SecureRandom();

    public TokensDeInvitacionDeSocio(SecretoDeInvitacion secretos) {
        this.secretos = secretos;
    }

    /**
     * R0-H3 · motivo de la fila que solo registra la clave: la persona ya tenia TOTP y no se le emitio credencial. Esa
     * fila nace INVALIDADA (nunca sirve como enlace) y existe para que la clave quede tomada.
     */
    static final String SIN_CREDENCIAL = "NO_REQUERIDA_TOTP_CONFIRMADO";

    /**
     * Lo que ya hizo una clave: el usuario, cuando, y si se emitio credencial ({@code false}: la persona ya tenia TOTP
     * y solo se registro la clave).
     */
    public record Previa(UUID tokenId, UUID usuarioId, OffsetDateTime emitidoEn, boolean credencialEmitida) {}

    public Optional<Previa> porClave(DSLContext dsl, UUID clave) {
        return dsl.fetchOptional(
                        """
                        SELECT id, usuario_id, emitido_en, motivo_invalidacion FROM identidad.token_verificacion
                        WHERE proposito = 'INVITACION_SOCIO' AND clave_idempotencia = ?
                        """,
                        PREFIJO_CLAVE + clave)
                .map(f -> new Previa(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("emitido_en", OffsetDateTime.class),
                        !SIN_CREDENCIAL.equals(f.get("motivo_invalidacion", String.class))));
    }

    /**
     * R0-H3 · toma la clave de idempotencia aunque no haga falta credencial (la persona ya tiene TOTP): una fila
     * {@code INVITACION_SOCIO} que nace {@code INVALIDADO} con motivo {@value #SIN_CREDENCIAL}. El valor del token se
     * descarta en el acto: nunca viaja ni sirve. Sin esta fila, reusar la clave con otro correo invitaba a otra persona.
     */
    public void registrarSinCredencial(
            DSLContext dsl,
            UUID usuarioId,
            String destinoEnmascarado,
            UUID clave,
            OffsetDateTime ahora,
            String ip,
            String agente,
            UUID correlacion) {
        UUID id = emitir(dsl, usuarioId, destinoEnmascarado, clave, ahora, ip, agente, correlacion)
                .tokenId();
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = ?
                WHERE id = ?
                """,
                ahora,
                SIN_CREDENCIAL,
                id);
    }

    /** Si hoy ya se le emitieron las credenciales que permite {@code politica_token.max_emisiones_por_dia}. */
    public boolean llegoAlTopeDiario(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchOne(
                        """
                        SELECT (SELECT count(*) FROM identidad.token_verificacion
                                 WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO' AND emitido_en > ?::timestamptz
                                   AND motivo_invalidacion IS DISTINCT FROM ?)
                               >= COALESCE((SELECT max_emisiones_por_dia FROM identidad.politica_token
                                             WHERE proposito = 'INVITACION_SOCIO' AND vigente_desde <= ?::timestamptz
                                             ORDER BY vigente_desde DESC LIMIT 1), 0)
                        """,
                        usuarioId,
                        ahora.minusDays(1),
                        SIN_CREDENCIAL,
                        ahora)
                .get(0, Boolean.class);
    }

    /**
     * Emite un token nuevo e invalida los vivos del mismo usuario (una sola invitacion viva por persona). La politica
     * es la sembrada para {@code INVITACION_SOCIO} (13-politicas-de-token): sin politica no se emite nada.
     */
    public TokensDeCuentaRepositorio.Emitido emitir(
            DSLContext dsl,
            UUID usuarioId,
            String destinoEnmascarado,
            UUID clave,
            OffsetDateTime ahora,
            String ip,
            String agente,
            UUID correlacion) {
        var politica = dsl.fetchOne(
                """
                SELECT id, ttl_segundos, max_intentos_validacion FROM identidad.politica_token
                WHERE proposito = ? AND vigente_desde <= ?::timestamptz
                ORDER BY vigente_desde DESC LIMIT 1
                """,
                PROPOSITO,
                ahora);
        if (politica == null) {
            throw new IllegalStateException(
                    "Falta la politica de token " + PROPOSITO + " (sembrar 13-politicas-de-token)");
        }
        dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'REEMITIDA_POR_NUEVA_EMISION'
                WHERE usuario_id = ? AND proposito = ? AND estado IN ('EMITIDO','ENVIADO')
                """,
                ahora,
                usuarioId,
                PROPOSITO);
        byte[] bytes = new byte[32];
        azar.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        UUID id = UUID.randomUUID();
        OffsetDateTime expira = ahora.plusSeconds(politica.get("ttl_segundos", Integer.class));
        dsl.execute(
                """
                INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito,
                hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en,
                expira_en, intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario,
                correlation_id, clave_idempotencia, uso_unico, clicks)
                VALUES (?, ?, ?, 'ENLACE', ?, ?, 'HMAC-SHA256', 'CORREO', ?, 'EMITIDO', ?::timestamptz,
                ?::timestamptz, 0, ?, 0, ?::inet, ?, ?, ?, true, 0)
                """,
                id,
                usuarioId,
                politica.get("id", UUID.class),
                PROPOSITO,
                secretos.firmar(FIRMA, token),
                destinoEnmascarado,
                ahora,
                expira,
                politica.get("max_intentos_validacion", Short.class),
                ip,
                agente.length() > 255 ? agente.substring(0, 255) : agente,
                correlacion,
                PREFIJO_CLAVE + clave);
        return new TokensDeCuentaRepositorio.Emitido(id, token, expira);
    }

    /**
     * El token vivo de socio que corresponde a ese valor. Se devuelve con el alcance {@link AlcanceDeCuenta#ALTA}:
     * pide clave nueva y TOTP, exactamente como el primer acceso del operador; el proposito sigue siendo el suyo.
     */
    public Optional<TokensDeCuentaRepositorio.Vigente> vigente(
            DSLContext dsl, String token, OffsetDateTime ahora, boolean paraActualizar) {
        if (token == null || token.length() < 20 || token.length() > 200) {
            return Optional.empty();
        }
        var fila =
                dsl.fetchOne(paraActualizar ? VIGENTE + "FOR UPDATE" : VIGENTE, secretos.firmar(FIRMA, token), ahora);
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(new TokensDeCuentaRepositorio.Vigente(
                fila.get("id", UUID.class),
                fila.get("usuario_id", UUID.class),
                AlcanceDeCuenta.deInvitacionDeSocio(),
                fila.get("expira_en", OffsetDateTime.class),
                fila.get("intentos_fallidos", Short.class)));
    }

    /** Si ese token vivo es de socio (para no anotarlo como acto del personal interno). */
    public boolean esDeSocio(DSLContext dsl, UUID tokenId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("identidad.token_verificacion")
                .where("id = ? AND proposito = 'INVITACION_SOCIO'", tokenId));
    }

    /** Al revocar el acceso, la invitacion que todavia no se uso deja de servir. */
    public int invalidarVivas(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,
                motivo_invalidacion = 'ACCESO_REVOCADO'
                WHERE usuario_id = ? AND proposito = 'INVITACION_SOCIO' AND estado IN ('EMITIDO','ENVIADO')
                """,
                ahora,
                usuarioId);
    }
}
