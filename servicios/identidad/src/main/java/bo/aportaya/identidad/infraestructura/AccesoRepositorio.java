package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.BLOQUEO_CUENTA;
import static bo.aportaya.identidad.generado.Tables.DISPOSITIVO;
import static bo.aportaya.identidad.generado.Tables.FACTOR_MFA;
import static bo.aportaya.identidad.generado.Tables.INTENTO_AUTENTICACION;
import static bo.aportaya.identidad.generado.Tables.SESION;
import static bo.aportaya.identidad.generado.Tables.SOLICITUD_RECUPERACION_ACCESO;
import static bo.aportaya.identidad.generado.Tables.USUARIO;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Escrituras del ingreso: intento, dispositivo, sesion y bloqueo. */
@Component
public class AccesoRepositorio {

    /** CU-09 §1: la clave actual equivocada al cambiarla. Tiene su propia cuenta y no suma en la del ingreso. */
    public static final String CLAVE_ACTUAL_INVALIDA = "CLAVE_ACTUAL_INVALIDA";

    /**
     * El intento se escribe ANTES de conocer el resultado, y por eso lleva su propio
     * campo de exito que se completa al cerrar: si se escribiera al final, un fallo
     * que revierte se llevaria consigo la evidencia del fallo.
     */
    public UUID registrarIntento(
            DSLContext dsl,
            Optional<UUID> usuarioId,
            String identificadorUsado,
            String ip,
            String agente,
            String huella,
            OffsetDateTime ahora) {
        // Con columns()/values() y no con set(): `inet` obliga a un casteo explicito,
        // y un Field<Object> vuelve ambiguo el set(campo, valor) de jOOQ.
        return dsl.insertInto(
                        INTENTO_AUTENTICACION,
                        INTENTO_AUTENTICACION.USUARIO_ID,
                        INTENTO_AUTENTICACION.IDENTIFICADOR_USADO,
                        INTENTO_AUTENTICACION.FECHA_HORA,
                        INTENTO_AUTENTICACION.EXITOSO,
                        INTENTO_AUTENTICACION.IP_ORIGEN,
                        INTENTO_AUTENTICACION.AGENTE_USUARIO,
                        INTENTO_AUTENTICACION.HUELLA_DISPOSITIVO,
                        INTENTO_AUTENTICACION.PUNTAJE_RIESGO)
                .values(
                        DSL.val(usuarioId.orElse(null), UUID.class),
                        DSL.val(identificadorUsado),
                        DSL.val(ahora),
                        DSL.val(false),
                        comoInet(ip),
                        DSL.val(agente),
                        DSL.val(huella),
                        DSL.val(java.math.BigDecimal.ZERO))
                .returning(INTENTO_AUTENTICACION.ID)
                .fetchOne(INTENTO_AUTENTICACION.ID);
    }

    public void cerrarIntento(DSLContext dsl, UUID intentoId, boolean exitoso, String motivoFallo) {
        dsl.update(INTENTO_AUTENTICACION)
                .set(INTENTO_AUTENTICACION.EXITOSO, exitoso)
                .set(INTENTO_AUTENTICACION.MOTIVO_FALLO, motivoFallo)
                .where(INTENTO_AUTENTICACION.ID.eq(intentoId))
                .execute();
    }

    /**
     * IDCU-FRAGIL-101 (F1.L4.M14): serializa los ingresos de UN usuario hasta el fin de la
     * transaccion. El conteo de fallidos lee lo confirmado; sin este candado N peticiones
     * paralelas ven cada una solo su propio intento y la cuenta nunca llega al tope.
     * Advisory lock y no {@code FOR UPDATE}: no pide permiso de escritura sobre {@code usuario}
     * al rol del servicio, y la clave es el id, asi que no frena a los demas usuarios.
     */
    public void serializarPorUsuario(DSLContext dsl, UUID usuarioId) {
        CandadoDePersona.tomar(dsl, usuarioId);
    }

    /**
     * Fallos consecutivos de verdad: los posteriores al ultimo ingreso exitoso (si cae en la
     * ventana), sin contar {@code FACTOR_REQUERIDO}. Ese no es un fallo: es el primer paso
     * de todo ingreso con segundo factor. Contarlo —y no cortar en el exito— bloqueaba 30
     * minutos al operador que entraba varias veces seguidas y despues tipeaba mal una vez.
     * La contrasena equivocada y el codigo equivocado ({@code TOKEN_VENCIDO}) siguen sumando.
     */
    public int fallidosConsecutivos(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        OffsetDateTime ultimoExito = dsl.select(DSL.max(INTENTO_AUTENTICACION.FECHA_HORA))
                .from(INTENTO_AUTENTICACION)
                .where(INTENTO_AUTENTICACION.USUARIO_ID.eq(usuarioId).and(INTENTO_AUTENTICACION.EXITOSO.isTrue()))
                .fetchOne(0, OffsetDateTime.class);
        // Recuperar la clave prueba quien es: los errores con la clave vieja dejan de contar.
        OffsetDateTime recuperada =
                ultimaRecuperacionDeClaveDesde(dsl, usuarioId, desde).orElse(null);
        if (recuperada != null && (ultimoExito == null || recuperada.isAfter(ultimoExito))) {
            ultimoExito = recuperada;
        }
        var desdeCuando = ultimoExito != null && ultimoExito.isAfter(desde)
                ? INTENTO_AUTENTICACION.FECHA_HORA.gt(ultimoExito)
                : INTENTO_AUTENTICACION.FECHA_HORA.ge(desde);
        return dsl.fetchCount(
                INTENTO_AUTENTICACION,
                INTENTO_AUTENTICACION
                        .USUARIO_ID
                        .eq(usuarioId)
                        .and(INTENTO_AUTENTICACION.EXITOSO.isFalse())
                        .and(INTENTO_AUTENTICACION.MOTIVO_FALLO.isDistinctFrom("FACTOR_REQUERIDO"))
                        .and(INTENTO_AUTENTICACION.MOTIVO_FALLO.isDistinctFrom(CLAVE_ACTUAL_INVALIDA))
                        .and(desdeCuando));
    }

    /** El dispositivo nuevo nace con {@code es_confiable = false}. Sin excepciones. */
    public Dispositivo dispositivoPorHuella(
            DSLContext dsl, UUID usuarioId, String huella, String plataforma, OffsetDateTime ahora) {
        var existente = dsl.select(DISPOSITIVO.ID, DISPOSITIVO.ES_CONFIABLE)
                .from(DISPOSITIVO)
                .where(DISPOSITIVO.USUARIO_ID.eq(usuarioId))
                .and(DISPOSITIVO.HUELLA.eq(huella))
                .and(DISPOSITIVO.REVOCADO_EN.isNull())
                .fetchOne();

        if (existente != null) {
            dsl.update(DISPOSITIVO)
                    .set(DISPOSITIVO.ULTIMO_USO_EN, ahora)
                    .where(DISPOSITIVO.ID.eq(existente.value1()))
                    .execute();
            return new Dispositivo(existente.value1(), Boolean.TRUE.equals(existente.value2()));
        }

        UUID nuevo = dsl.insertInto(DISPOSITIVO)
                .set(DISPOSITIVO.USUARIO_ID, usuarioId)
                .set(DISPOSITIVO.HUELLA, huella)
                .set(DISPOSITIVO.PLATAFORMA, plataforma)
                .set(DISPOSITIVO.MODELO, "desconocido")
                .set(DISPOSITIVO.VERSION_APP, "desconocida")
                .set(DISPOSITIVO.ES_CONFIABLE, false)
                .set(DISPOSITIVO.ULTIMO_USO_EN, ahora)
                .returning(DISPOSITIVO.ID)
                .fetchOne(DISPOSITIVO.ID);
        return new Dispositivo(nuevo, false);
    }

    public Optional<String> factorActivo(DSLContext dsl, UUID usuarioId) {
        return dsl.select(FACTOR_MFA.TIPO)
                .from(FACTOR_MFA)
                .where(FACTOR_MFA.USUARIO_ID.eq(usuarioId))
                .and(FACTOR_MFA.ACTIVO.isTrue())
                .and(FACTOR_MFA.CONFIRMADO_EN.isNotNull())
                // CU-195: un codigo de respaldo acompana al factor, no es el factor de la cuenta.
                .and(FACTOR_MFA.TIPO.ne("RESPALDO"))
                .orderBy(FACTOR_MFA.ES_PRINCIPAL.desc())
                .limit(1)
                .fetchOptional(FACTOR_MFA.TIPO);
    }

    /** R-SEG-11 / ADR-038 §5: ¿se reinscribio el factor de esta persona por recuperacion asistida desde {@code desde}? */
    public boolean factorReinscritoDesde(DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchExists(dsl.selectOne()
                .from(SOLICITUD_RECUPERACION_ACCESO)
                .where(SOLICITUD_RECUPERACION_ACCESO.USUARIO_ID.eq(usuarioId))
                .and(SOLICITUD_RECUPERACION_ACCESO.ALCANCE.eq("FACTOR"))
                .and(SOLICITUD_RECUPERACION_ACCESO.ESTADO.eq("COMPLETADA"))
                .and(SOLICITUD_RECUPERACION_ACCESO.COMPLETADA_EN.ge(desde)));
    }

    /** Cuando recupero su clave por ultima vez desde {@code desde}: de ahi corre la espera para sacar plata. */
    public Optional<OffsetDateTime> ultimaRecuperacionDeClaveDesde(
            DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchOptional(
                        """
                        SELECT max(consumido_en) AS cuando FROM identidad.token_verificacion
                        WHERE usuario_id = ? AND proposito = ? AND estado = 'CONSUMIDO' AND consumido_en > ?::timestamptz
                        """,
                        usuarioId,
                        ClaveOlvidadaRepositorio.PROPOSITO,
                        desde)
                .map(fila -> fila.get("cuando", OffsetDateTime.class));
    }

    /**
     * La PRIMERA de la ventana, para decidir en que grupos la persona ya estaba (CU-09 §5): con la ultima, volver a recuperar
     * haria pasar por anterior a un grupo al que se entro entre las dos.
     */
    public Optional<OffsetDateTime> primeraRecuperacionDeClaveDesde(
            DSLContext dsl, UUID usuarioId, OffsetDateTime desde) {
        return dsl.fetchOptional(
                        """
                        SELECT min(consumido_en) AS cuando FROM identidad.token_verificacion
                        WHERE usuario_id = ? AND proposito = ? AND estado = 'CONSUMIDO' AND consumido_en > ?::timestamptz
                        """,
                        usuarioId,
                        ClaveOlvidadaRepositorio.PROPOSITO,
                        desde)
                .map(fila -> fila.get("cuando", OffsetDateTime.class));
    }

    /** Cuando se completo la ultima: desde ahi corre el plazo que se le informa a la persona. */
    public Optional<OffsetDateTime> ultimaReinscripcionDelFactor(DSLContext dsl, UUID usuarioId) {
        return dsl.select(SOLICITUD_RECUPERACION_ACCESO.COMPLETADA_EN)
                .from(SOLICITUD_RECUPERACION_ACCESO)
                .where(SOLICITUD_RECUPERACION_ACCESO.USUARIO_ID.eq(usuarioId))
                .and(SOLICITUD_RECUPERACION_ACCESO.ALCANCE.eq("FACTOR"))
                .and(SOLICITUD_RECUPERACION_ACCESO.ESTADO.eq("COMPLETADA"))
                .orderBy(SOLICITUD_RECUPERACION_ACCESO.COMPLETADA_EN.desc())
                .limit(1)
                .fetchOptional(SOLICITUD_RECUPERACION_ACCESO.COMPLETADA_EN);
    }

    public SesionAbierta abrirSesion(
            DSLContext dsl, UUID usuarioId, UUID dispositivoId, String ip, Duration vigencia, OffsetDateTime ahora) {
        OffsetDateTime expira = ahora.plus(vigencia);
        UUID id = dsl.insertInto(
                        SESION,
                        SESION.USUARIO_ID,
                        SESION.DISPOSITIVO_ID,
                        SESION.INICIADA_EN,
                        SESION.ULTIMA_ACTIVIDAD_EN,
                        SESION.EXPIRA_EN,
                        SESION.IP_ORIGEN)
                .values(
                        DSL.val(usuarioId),
                        DSL.val(dispositivoId),
                        DSL.val(ahora),
                        DSL.val(ahora),
                        DSL.val(expira),
                        comoInet(ip))
                .returning(SESION.ID)
                .fetchOne(SESION.ID);
        return new SesionAbierta(id, expira);
    }

    /** El estado que tiene la cuenta AHORA, de la base: un acceso emitido antes no sabe que cambio. */
    public Optional<String> estadoDeLaCuenta(DSLContext dsl, UUID usuarioId) {
        return dsl.select(USUARIO.ESTADO)
                .from(USUARIO)
                .where(USUARIO.ID.eq(usuarioId))
                .fetchOptional(USUARIO.ESTADO);
    }

    public void bloquear(DSLContext dsl, UUID usuarioId, Duration duracion, OffsetDateTime ahora) {
        dsl.insertInto(BLOQUEO_CUENTA)
                .set(BLOQUEO_CUENTA.USUARIO_ID, usuarioId)
                .set(BLOQUEO_CUENTA.MOTIVO, "INTENTOS_FALLIDOS")
                .set(BLOQUEO_CUENTA.BLOQUEADA_EN, ahora)
                .set(BLOQUEO_CUENTA.DESBLOQUEA_EN, ahora.plus(duracion))
                .execute();
    }

    /**
     * {@code inet} no es una cadena para PostgreSQL: sin el casteo explicito el
     * driver manda varchar y el motor lo rechaza. jOOQ mapea el tipo a {@code Object},
     * asi que el casteo tiene que estar en el SQL.
     */
    private static Field<Object> comoInet(String ip) {
        return DSL.field("cast({0} as inet)", Object.class, DSL.val(ip));
    }

    public record Dispositivo(UUID id, boolean confiable) {}

    public record SesionAbierta(UUID id, OffsetDateTime expiraEn) {}
}
