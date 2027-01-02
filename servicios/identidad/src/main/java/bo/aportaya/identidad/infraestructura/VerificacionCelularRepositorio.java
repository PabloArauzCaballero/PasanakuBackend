package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * La fila de {@code token_verificacion} de un codigo por WhatsApp. El codigo lo genera y lo comprueba la pasarela
 * (ADR-100): aca no se guarda ni su hash, solo a que numero (como huella), cuantos intentos y en que quedo.
 */
@Repository
public class VerificacionCelularRepositorio {

    static final String PROPOSITO = "VERIFICACION_TELEFONO";

    private final Datos datos;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final LimitesDelCodigoDeCelular limites;
    private final Ids ids;

    public VerificacionCelularRepositorio(
            Datos datos, ProteccionDeVerificacionCorreo proteccion, LimitesDelCodigoDeCelular limites, Ids ids) {
        this.datos = datos;
        this.proteccion = proteccion;
        this.limites = limites;
        this.ids = ids;
    }

    /** @param nueva false si la misma clave de idempotencia ya la habia pedido: no se vuelve a mandar */
    public record Preparada(UUID id, String destino, OffsetDateTime expiraEn, long reenviarEnSegundos, boolean nueva) {}

    public Preparada preparar(
            String telefono,
            UUID claveIdempotencia,
            String ip,
            String agente,
            OffsetDateTime ahora,
            boolean deIngreso,
            ContextoSesion ctx) {
        // La marca del codigo de ingreso: los topes le guardan su parte.
        String clave = (deIngreso ? LimitesDelCodigoDeCelular.DE_INGRESO : "") + claveIdempotencia;
        return datos.conContexto(ctx, dsl -> {
            String huella = proteccion.huellaDestino(telefono);
            // Un turno para todos los envios: los topes por red y total solo son exactos si se cuentan de a uno.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('identidad.codigo-por-whatsapp', 0))");
            Record pol = dsl.fetchOne(
                    """
                        SELECT id, ttl_segundos, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos,\
                         max_emisiones_por_dia FROM identidad.politica_token WHERE proposito = ?\
                         AND vigente_desde <= ?::timestamptz ORDER BY vigente_desde DESC LIMIT 1""",
                    PROPOSITO,
                    ahora);
            if (pol == null) {
                throw new ErrorDeNegocio(CodigoError.de(1, 23), "No podemos usar WhatsApp ahora. Usa tu correo.");
            }
            long reenviarEn = pol.get("cooldown_reenvio_segundos", Integer.class);
            Record previa = dsl.fetchOne(
                    """
                        SELECT id, destino_enmascarado, expira_en, estado, firma_hmac FROM identidad.token_verificacion\
                         WHERE proposito = ? AND clave_idempotencia = ?""",
                    PROPOSITO,
                    clave);
            if (previa != null) {
                String estado = previa.get("estado", String.class);
                boolean util = "EMITIDO".equals(estado) || "ENVIADO".equals(estado);
                if (!util || !huella.equals(previa.get("firma_hmac", String.class))) {
                    throw new ErrorDeNegocio(CodigoError.de(1, 27), "Ese pedido ya no sirve. Pedi un codigo nuevo.");
                }
                return new Preparada(
                        previa.get("id", UUID.class),
                        previa.get("destino_enmascarado", String.class),
                        previa.get("expira_en", OffsetDateTime.class),
                        reenviarEn,
                        false);
            }
            limites.verificar(dsl, huella, ip, ahora, pol, deIngreso);
            UUID id = ids.nuevo();
            OffsetDateTime expira = ahora.plusSeconds(pol.get("ttl_segundos", Integer.class));
            String destino = enmascarar(telefono);
            // `hash_token` es obligatorio y unico: va una huella del identificador de la fila, no de un codigo.
            dsl.execute(
                    """
                        INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito,\
                         hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en,\
                         expira_en, intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario,\
                         correlation_id, clave_idempotencia, longitud, firma_hmac, uso_unico) VALUES (?, NULL, ?,\
                         'OTP', ?, ?, 'PASARELA', 'WHATSAPP', ?, 'EMITIDO', ?::timestamptz, ?::timestamptz, 0, ?, 0,\
                         ?::inet, ?, ?, ?, 6, ?, true)""",
                    id,
                    pol.get("id", UUID.class),
                    PROPOSITO,
                    proteccion.hashCodigo(telefono, id.toString()),
                    destino,
                    ahora,
                    expira,
                    pol.get("max_intentos_validacion", Short.class),
                    ip,
                    TextoDeVerificacion.limitar(agente, 255),
                    UUID.fromString(ctx.traza().id()),
                    clave,
                    huella);
            return new Preparada(id, destino, expira, reenviarEn, true);
        });
    }

    /** Salio: recien aca se invalidan los anteriores, porque la pasarela recien ahora piso su codigo. */
    public void enviada(UUID id, String telefono, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            dsl.execute(
                    """
                        UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,\
                         motivo_invalidacion = 'Reemplazado por un codigo nuevo' WHERE proposito = ?\
                         AND firma_hmac = ? AND id <> ? AND estado = 'ENVIADO'""",
                    ahora,
                    PROPOSITO,
                    proteccion.huellaDestino(telefono),
                    id);
            return dsl.execute(
                    """
                        UPDATE identidad.token_verificacion SET estado = 'ENVIADO', enviado_en = ?::timestamptz\
                         WHERE id = ? AND estado = 'EMITIDO'""",
                    ahora,
                    id);
        });
    }

    /** La pasarela no contesto a tiempo: queda para confirmar, sin tocar los anteriores. */
    public void quizasEnviada(UUID id, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(
                ctx,
                dsl -> dsl.execute(
                        """
                        UPDATE identidad.token_verificacion SET estado = 'ENVIADO', enviado_en = ?::timestamptz\
                         WHERE id = ? AND estado = 'EMITIDO'""",
                        ahora,
                        id));
    }

    public void noEnviada(UUID id, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(
                ctx,
                dsl -> dsl.execute(
                        """
                        UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz,\
                         motivo_invalidacion = 'La pasarela no lo envio' WHERE id = ? AND estado = 'EMITIDO'""",
                        ahora,
                        id));
    }

    /**
     * El intento se gasta ANTES de preguntar, en una sola escritura: veinte pedidos a la vez no compran veinte intentos.
     * False: no hay codigo que probar (otro numero, vencido, usado o sin intentos).
     */
    public boolean gastarIntento(UUID id, String telefono, OffsetDateTime ahora, ContextoSesion ctx) {
        return gastar(id, telefono, ahora, false, ctx);
    }

    public boolean gastarIntentoDeIngreso(UUID id, String telefono, OffsetDateTime ahora, ContextoSesion ctx) {
        return gastar(id, telefono, ahora, true, ctx);
    }

    private boolean gastar(UUID id, String telefono, OffsetDateTime ahora, boolean deIngreso, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // De a uno: los topes de confirmaciones solo son exactos si cada intento ve los anteriores.
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended('identidad.confirmacion-por-whatsapp', 0))");
            limites.verificarConfirmacion(dsl, id, ahora, deIngreso);
            return dsl.execute(
                            """
                        UPDATE identidad.token_verificacion SET intentos_fallidos = intentos_fallidos + 1\
                         WHERE id = ? AND proposito = ? AND canal_entrega = 'WHATSAPP' AND firma_hmac = ?\
                         AND estado = 'ENVIADO' AND expira_en > ?::timestamptz AND intentos_fallidos < max_intentos""",
                            id,
                            PROPOSITO,
                            proteccion.huellaDestino(telefono),
                            ahora)
                    == 1;
        });
    }

    /** La pasarela no contesto: el intento se devuelve. */
    public void devolverIntento(UUID id, ContextoSesion ctx) {
        datos.conContexto(
                ctx,
                dsl -> dsl.execute(
                        """
                        UPDATE identidad.token_verificacion SET intentos_fallidos = intentos_fallidos - 1\
                         WHERE id = ? AND estado = 'ENVIADO' AND intentos_fallidos > 0""",
                        id));
    }

    public void registrarFallo(
            UUID id, String resultado, String ip, String agente, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            TextoDeVerificacion.registrarIntento(dsl, ids.nuevo(), id, resultado, ip, agente, ahora);
            return null;
        });
    }

    /** @return false si entre tanto se pidio otro codigo y este quedo reemplazado */
    public boolean consumir(UUID id, String ip, String agente, OffsetDateTime ahora, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            int filas = dsl.execute(
                    """
                        UPDATE identidad.token_verificacion SET estado = 'CONSUMIDO', consumido_en = ?::timestamptz,\
                         intentos_fallidos = greatest(intentos_fallidos - 1, 0) WHERE id = ? AND estado = 'ENVIADO'""",
                    ahora,
                    id);
            if (filas == 1) {
                TextoDeVerificacion.registrarIntento(dsl, ids.nuevo(), id, "VALIDO", ip, agente, ahora);
            }
            return filas == 1;
        });
    }

    /**
     * En la transaccion del alta: el codigo confirmado para ESE numero pasa a ser de la persona y su telefono queda
     * confirmado. Con {@code usuario} nulo (el senuelo) hace la misma comprobacion sin vincular a nadie.
     */
    public void vincularAlAlta(DSLContext dsl, UUID id, String telefono, UUID usuario, OffsetDateTime ahora) {
        int filas = dsl.execute(
                """
                        UPDATE identidad.token_verificacion SET usuario_id = ? WHERE id = ? AND proposito = ?\
                         AND canal_entrega = 'WHATSAPP' AND estado = 'CONSUMIDO' AND usuario_id IS NULL\
                         AND expira_en > ?::timestamptz AND firma_hmac = ?""",
                usuario,
                id,
                PROPOSITO,
                ahora,
                proteccion.huellaDestino(telefono));
        if (filas != 1) {
            throw new ErrorDeNegocio(CodigoError.de(1, 28), "Confirma tu celular antes de crear la cuenta.");
        }
        if (usuario != null) {
            dsl.execute(
                    "UPDATE identidad.usuario SET telefono_verificado_en = ?::timestamptz WHERE id = ?",
                    ahora,
                    usuario);
        }
    }

    /** El numero de la persona, solo si ella lo confirmo con un codigo. */
    public Optional<String> telefonoConfirmado(DSLContext dsl, UUID usuario) {
        return Optional.ofNullable((String) dsl.fetchValue(
                "SELECT telefono_e164 FROM identidad.usuario WHERE id = ? AND telefono_verificado_en IS NOT NULL",
                usuario));
    }

    /** El codigo vigente mas reciente de ese numero. */
    public Optional<UUID> ultimoEnviado(String telefono, OffsetDateTime ahora, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Optional.ofNullable((UUID) dsl.fetchValue(
                        """
                        SELECT id FROM identidad.token_verificacion WHERE proposito = ? AND canal_entrega = 'WHATSAPP'\
                         AND firma_hmac = ? AND estado = 'ENVIADO' AND expira_en > ?::timestamptz\
                         ORDER BY emitido_en DESC LIMIT 1""",
                        PROPOSITO,
                        proteccion.huellaDestino(telefono),
                        ahora)));
    }

    /** Solo el prefijo y los dos ultimos digitos. */
    private static String enmascarar(String telefono) {
        return "+591 ******" + telefono.substring(telefono.length() - 2);
    }
}
