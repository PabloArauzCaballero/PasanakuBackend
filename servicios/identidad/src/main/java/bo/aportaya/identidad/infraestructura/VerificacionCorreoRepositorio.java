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
import org.springframework.stereotype.Component;

/** Persistencia y reglas atomicas del OTP que confirma el correo del alta. */
@Component
public class VerificacionCorreoRepositorio {

    static final String PROPOSITO = "VERIFICACION_CORREO";

    private final Datos datos;
    private final Ids ids;
    private final ProteccionDeVerificacionCorreo proteccion;
    private final RegistroRepositorio registros;
    private final BorradorOnboardingRepositorio borradores;
    private final GeneradorDeCodigoDeCorreo codigos;

    public VerificacionCorreoRepositorio(
            Datos datos,
            Ids ids,
            ProteccionDeVerificacionCorreo proteccion,
            RegistroRepositorio registros,
            BorradorOnboardingRepositorio borradores,
            GeneradorDeCodigoDeCorreo codigos) {
        this.datos = datos;
        this.ids = ids;
        this.proteccion = proteccion;
        this.registros = registros;
        this.borradores = borradores;
        this.codigos = codigos;
    }

    /** La misma pregunta que CU-01 hace al final del alta, en su propia transaccion corta. */
    public boolean correoConCuenta(String correo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> registros.correoYaRegistrado(dsl, correo));
    }

    public boolean correoConCuentaActiva(String correo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> registros.correoConCuentaActiva(dsl, correo));
    }

    public Preparada preparar(
            String correo, UUID claveIdempotencia, String ip, String agente, OffsetDateTime ahora, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            String huella = proteccion.huellaDestino(correo);
            Record existente = dsl.fetchOne(
                    "SELECT id, destino_enmascarado, expira_en, estado, firma_hmac FROM identidad.token_verificacion WHERE usuario_id IS NULL AND clave_idempotencia = ?",
                    claveIdempotencia.toString());
            if (existente != null) {
                if (!proteccion.coincideDestino(existente.get("firma_hmac", String.class), correo)) {
                    throw new ErrorDeNegocio(CodigoError.de(1, 7), "La solicitud anterior corresponde a otro correo.");
                }
                String est = existente.get("estado", String.class);
                if (!"EMITIDO".equals(est) && !"ENVIADO".equals(est)) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(1, 7), "La solicitud anterior ya no es util. Pedi un codigo nuevo.");
                }
                return new Preparada(
                        new Solicitada(
                                existente.get("id", UUID.class),
                                existente.get("destino_enmascarado", String.class),
                                existente.get("expira_en", OffsetDateTime.class)),
                        null,
                        false);
            }
            dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", huella);
            Record pol = dsl.fetchOne(
                    "SELECT id, ttl_segundos, longitud_codigo::int AS longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia FROM identidad.politica_token WHERE proposito = ? AND vigente_desde <= ?::timestamptz ORDER BY vigente_desde DESC LIMIT 1",
                    PROPOSITO,
                    ahora);
            if (pol == null || pol.get("longitud_codigo", Integer.class) != 6) {
                throw new ErrorDeNegocio(CodigoError.de(1, 7), "No hay una politica vigente para el codigo de correo.");
            }
            verificarLimites(dsl, huella, ahora, pol);
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz, motivo_invalidacion = 'Reemplazado por un codigo nuevo' WHERE proposito = ? AND firma_hmac = ? AND estado IN ('EMITIDO', 'ENVIADO')",
                    ahora,
                    PROPOSITO,
                    huella);
            String codigo = codigos.nuevo();
            UUID id = ids.nuevo();
            OffsetDateTime expira = ahora.plusSeconds(pol.get("ttl_segundos", Integer.class));
            dsl.execute(
                    "INSERT INTO identidad.token_verificacion (id, usuario_id, politica_id, tipo_token, proposito, hash_token, algoritmo_hash, canal_entrega, destino_enmascarado, estado, emitido_en, expira_en, intentos_fallidos, max_intentos, reenvios, ip_origen, agente_usuario, correlation_id, clave_idempotencia, longitud, firma_hmac, uso_unico) VALUES (?, NULL, ?, 'OTP', ?, ?, 'HMAC-SHA256', 'CORREO', ?, 'EMITIDO', ?::timestamptz, ?::timestamptz, 0, ?, 0, ?::inet, ?, ?, ?, 6, ?, true)",
                    id,
                    pol.get("id", UUID.class),
                    PROPOSITO,
                    proteccion.hashCodigo(correo, codigo),
                    TextoDeVerificacion.enmascarar(correo),
                    ahora,
                    expira,
                    pol.get("max_intentos_validacion", Short.class),
                    ip,
                    TextoDeVerificacion.limitar(agente, 255),
                    UUID.fromString(ctx.traza().id()),
                    claveIdempotencia.toString(),
                    huella);
            return new Preparada(new Solicitada(id, TextoDeVerificacion.enmascarar(correo), expira), codigo, true);
        });
    }

    private void verificarLimites(DSLContext dsl, String huella, OffsetDateTime ahora, Record pol) {
        Integer dia = (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ? AND emitido_en >= ?::timestamptz",
                PROPOSITO,
                huella,
                ahora.minusDays(1));
        if (dia != null && dia >= pol.get("max_emisiones_por_dia", Short.class)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 8), "Alcanzaste el limite diario de codigos para este correo.");
        }
        Integer hora = (Integer) dsl.fetchValue(
                "SELECT count(*)::int FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ? AND emitido_en >= ?::timestamptz",
                PROPOSITO,
                huella,
                ahora.minusHours(1));
        if (hora != null && hora >= pol.get("max_reenvios_por_hora", Short.class) + 1) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 8), "Alcanzaste el limite de codigos por hora para este correo.");
        }
        OffsetDateTime ultima = (OffsetDateTime) dsl.fetchValue(
                "SELECT max(emitido_en) FROM identidad.token_verificacion WHERE proposito = ? AND firma_hmac = ?",
                PROPOSITO,
                huella);
        if (ultima != null
                && ultima.plusSeconds(pol.get("cooldown_reenvio_segundos", Integer.class))
                        .isAfter(ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 8), "Espera un momento antes de pedir otra combinacion.");
        }
    }

    public void marcarEnviada(UUID id, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET estado = 'ENVIADO', enviado_en = ?::timestamptz WHERE id = ? AND estado = 'EMITIDO'",
                    ahora,
                    id);
            return null;
        });
    }

    public void invalidarPorFalloDeEnvio(UUID id, OffsetDateTime ahora, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET estado = 'INVALIDADO', invalidado_en = ?::timestamptz, motivo_invalidacion = 'Fallo el proveedor de correo' WHERE id = ? AND estado = 'EMITIDO'",
                    ahora,
                    id);
            return null;
        });
    }

    /**
     * Consume el codigo y devuelve la cuenta incompleta con ese correo, si la hay. H4.S3.M4 (AMB-F5): el borrador ya no
     * se arma aca adentro: vive en kyc, y pedirselo dentro de esta transaccion la dejaria abierta esperando a otro
     * servicio. Quien llama lo pide despues del commit.
     */
    public Confirmacion confirmar(
            UUID id, String correo, String codigo, String ip, String agente, OffsetDateTime ahora, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> confirmarEnDsl(dsl, id, correo, codigo, ip, agente, ahora));
    }

    /**
     * F1.L4.M12 · resultado de confirmar. {@code reintento} es el reenvio del codigo correcto sobre un token ya
     * consumido: no trae el borrador (PII), que se entrega una sola vez, en la primera confirmacion.
     */
    public record Confirmacion(
            Optional<BorradorOnboardingRepositorio.UsuarioIncompleto> incompleto, boolean reintento) {}

    /**
     * H4.S3.M4 · lo que kyc pregunta antes de guardar un borrador (comprobarVerificacionDeCorreo): que el codigo de ESE
     * correo ya se confirmo. Un id que no existe, un codigo sin confirmar y otro correo dan el mismo AP-CU01-09.
     */
    public void comprobar(UUID id, String correo, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            // Como sistema y acotado a un si/no: quien pregunta es la cuenta de servicio de kyc, no el titular del
            // token, y la politica de fila no se lo dejaria ver. Quien llega hasta aca lo decide la guardia de la ruta.
            Record token = Datos.comoSistema(
                    dsl,
                    () -> dsl.fetchOne(
                            "SELECT firma_hmac, estado FROM identidad.token_verificacion WHERE id = ? AND proposito = ?",
                            id,
                            PROPOSITO));
            boolean confirmado = token != null
                    && BorradorOnboardingRepositorio.SOLO_CORREO_CONFIRMADO.equals(token.get("estado", String.class))
                    && java.security.MessageDigest.isEqual(
                            token.get("firma_hmac", String.class).getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                            proteccion.huellaDestino(correo).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            if (!confirmado) {
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 9), "La verificacion no corresponde a un correo confirmado.");
            }
            return null;
        });
    }

    private Confirmacion confirmarEnDsl(
            DSLContext dsl, UUID id, String correo, String codigo, String ip, String agente, OffsetDateTime ahora) {
        Record token = dsl.fetchOne(
                "SELECT hash_token, firma_hmac, estado, expira_en, intentos_fallidos, max_intentos FROM identidad.token_verificacion WHERE id = ? AND proposito = ? FOR UPDATE",
                id,
                PROPOSITO);
        if (token == null) {
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo no existe.");
        }
        String huella = proteccion.huellaDestino(correo);
        if (!java.security.MessageDigest.isEqual(
                token.get("firma_hmac", String.class).getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                huella.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
            intento(dsl, id, "CANAL_NO_COINCIDE", ip, agente, ahora);
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo no corresponde a este correo.");
        }
        boolean coincide = proteccion.coincide(token.get("hash_token", String.class), correo, codigo);
        if ("CONSUMIDO".equals(token.get("estado", String.class))) {
            // F1.L4.M12: el consumido tambien cuenta intentos y, agotados, bloquea aun con el codigo correcto.
            int previos = token.get("intentos_fallidos", Short.class);
            int tope = token.get("max_intentos", Short.class);
            if (previos >= tope) {
                intento(dsl, id, "BLOQUEADO_POR_INTENTOS", ip, agente, ahora);
                throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo ya fue utilizado.");
            }
            if (coincide) return new Confirmacion(Optional.empty(), true);
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET intentos_fallidos = intentos_fallidos + 1 WHERE id = ? AND estado = 'CONSUMIDO'",
                    id);
            intento(dsl, id, "CODIGO_INCORRECTO", ip, agente, ahora);
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo ya fue utilizado.");
        }
        if (!"ENVIADO".equals(token.get("estado", String.class))) {
            throw new ErrorDeNegocio(CodigoError.de(1, 9), "El codigo ya no esta disponible.");
        }
        if (!token.get("expira_en", OffsetDateTime.class).isAfter(ahora)) {
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET estado = 'EXPIRADO', invalidado_en = ?::timestamptz WHERE id = ?",
                    ahora,
                    id);
            intento(dsl, id, "EXPIRADO", ip, agente, ahora);
            throw new ErrorDeNegocio(CodigoError.de(1, 10), "El codigo vencio. Pedi uno nuevo.");
        }
        int fallidos = token.get("intentos_fallidos", Short.class);
        int maximos = token.get("max_intentos", Short.class);
        if (!coincide) {
            int nuevos = fallidos + 1;
            dsl.execute(
                    "UPDATE identidad.token_verificacion SET intentos_fallidos = ?, estado = CASE WHEN ? >= max_intentos THEN 'INVALIDADO' ELSE estado END, invalidado_en = CASE WHEN ? >= max_intentos THEN ?::timestamptz ELSE invalidado_en END, motivo_invalidacion = CASE WHEN ? >= max_intentos THEN 'Demasiados intentos fallidos' ELSE motivo_invalidacion END WHERE id = ?",
                    nuevos,
                    nuevos,
                    nuevos,
                    ahora,
                    nuevos,
                    id);
            intento(dsl, id, nuevos >= maximos ? "BLOQUEADO_POR_INTENTOS" : "CODIGO_INCORRECTO", ip, agente, ahora);
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 9),
                    nuevos >= maximos ? "El codigo fue bloqueado. Pedi uno nuevo." : "El codigo no es correcto.");
        }
        dsl.execute(
                "UPDATE identidad.token_verificacion SET estado = 'CONSUMIDO', consumido_en = ?::timestamptz WHERE id = ?",
                ahora,
                id);
        intento(dsl, id, "VALIDO", ip, agente, ahora);
        return new Confirmacion(borradores.usuarioIncompleto(dsl, correo), false);
    }

    /** Se ejecuta dentro de la misma transaccion que crea al usuario. */
    public void vincularAlAlta(
            DSLContext dsl, UUID verificacionId, String correo, UUID usuarioId, OffsetDateTime ahora) {
        int filas = dsl.execute(
                "UPDATE identidad.token_verificacion SET usuario_id = ? WHERE id = ? AND proposito = ? AND estado = 'CONSUMIDO' AND usuario_id IS NULL AND expira_en > ?::timestamptz AND firma_hmac = ?",
                usuarioId,
                verificacionId,
                PROPOSITO,
                ahora,
                proteccion.huellaDestino(correo));
        if (filas != 1) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 11), "Confirma el codigo correcto de este correo antes de crear la cuenta.");
        }
    }

    /**
     * F1.L4.M13: la MISMA comprobacion de {@link #vincularAlAlta}, sin vincular. La usa el alta que no se hace (el
     * senuelo): si el codigo no fue confirmado, el rechazo es el mismo que el de un alta de verdad.
     */
    public void exigirConfirmadaSinVincular(DSLContext dsl, UUID verificacionId, String correo, OffsetDateTime ahora) {
        boolean vigente = dsl.fetchExists(
                dsl.select(org.jooq.impl.DSL.val(1))
                        .from(org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("identidad", "token_verificacion")))
                        .where("id = ? AND proposito = ? AND estado = 'CONSUMIDO' AND usuario_id IS NULL AND expira_en > ?::timestamptz AND firma_hmac = ?",
                                verificacionId, PROPOSITO, ahora, proteccion.huellaDestino(correo)));
        if (!vigente) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 11), "Confirma el codigo correcto de este correo antes de crear la cuenta.");
        }
    }

    private void intento(
            DSLContext dsl, UUID tokenId, String resultado, String ip, String agente, OffsetDateTime ahora) {
        TextoDeVerificacion.registrarIntento(dsl, ids.nuevo(), tokenId, resultado, ip, agente, ahora);
    }

    public record Solicitada(UUID verificacionId, String destinoEnmascarado, OffsetDateTime expiraEn) {}

    public record Preparada(Solicitada salida, String codigo, boolean nueva) {}
}
