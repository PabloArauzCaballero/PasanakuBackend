package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.CONSENTIMIENTO;
import static bo.aportaya.identidad.generado.Tables.CREDENCIAL_ACCESO;
import static bo.aportaya.identidad.generado.Tables.USUARIO;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** El alta del usuario y lo que la acompaña dentro de `identidad`. */
@Component
public class RegistroRepositorio {

    public boolean telefonoYaRegistrado(DSLContext dsl, String telefono) {
        return dsl.fetchExists(dsl.selectFrom(USUARIO)
                .where(USUARIO.TELEFONO_E164.eq(telefono))
                .and(USUARIO.ELIMINADO_EN.isNull()));
    }

    /**
     * Contra la misma columna y sin filtros, igual que {@code uq_usuario_correo}: si la
     * pregunta fuera mas laxa que el indice —ignorar eliminados, comparar sin
     * mayusculas— la respuesta seria «libre» y el insert igual rebotaria en la base.
     * Antes no se preguntaba: el alta con un correo que ya tenia cuenta salia 500.
     */
    public boolean correoYaRegistrado(DSLContext dsl, String correo) {
        return dsl.fetchExists(dsl.selectFrom(USUARIO).where(USUARIO.CORREO.eq(correo)));
    }

    /**
     * Cuenta activa o completada: no incluye cuentas con onboarding incompleto
     * (INCOMPLETO_KYC o PRE_REGISTRO), para permitirles retomar su alta tras validar correo.
     */
    public boolean correoConCuentaActiva(DSLContext dsl, String correo) {
        return dsl.fetchExists(dsl.selectFrom(USUARIO)
                .where(USUARIO.CORREO.eq(correo))
                .and(USUARIO.ESTADO.notIn("INCOMPLETO_KYC", "PRE_REGISTRO")));
    }

    /** F1.L4.M13: quien tiene ese telefono (para avisarle; nunca para decirselo a quien intenta el alta). */
    public java.util.Optional<UUID> usuarioPorTelefono(DSLContext dsl, String telefono, UUID exceptoUsuarioId) {
        var query = dsl.select(USUARIO.ID)
                .from(USUARIO)
                .where(USUARIO.TELEFONO_E164.eq(telefono))
                .and(USUARIO.ELIMINADO_EN.isNull());
        if (exceptoUsuarioId != null) {
            query = query.and(USUARIO.ID.ne(exceptoUsuarioId));
        }
        return query.limit(1).fetchOptional(USUARIO.ID);
    }

    /** F1.L4.M13: quien tiene ese correo, con la misma salvedad que {@link #usuarioPorTelefono}. */
    public java.util.Optional<UUID> usuarioPorCorreo(DSLContext dsl, String correo) {
        return dsl.select(USUARIO.ID)
                .from(USUARIO)
                .where(USUARIO.CORREO.eq(correo))
                .limit(1)
                .fetchOptional(USUARIO.ID);
    }

    public UUID usuarioIncompletoPorCorreo(DSLContext dsl, String correo) {
        return dsl.select(USUARIO.ID)
                .from(USUARIO)
                .where(USUARIO.CORREO.eq(correo))
                .and(USUARIO.ESTADO.in("INCOMPLETO_KYC", "PRE_REGISTRO"))
                .fetchOne(USUARIO.ID);
    }

    public boolean telefonoYaRegistradoPorOtro(DSLContext dsl, String telefono, UUID exceptoUsuarioId) {
        var query = dsl.selectFrom(USUARIO)
                .where(USUARIO.TELEFONO_E164.eq(telefono))
                .and(USUARIO.ELIMINADO_EN.isNull());
        if (exceptoUsuarioId != null) {
            query = query.and(USUARIO.ID.ne(exceptoUsuarioId));
        }
        return dsl.fetchExists(query);
    }

    public UUID crearUsuario(
            DSLContext dsl,
            String codigoPublico,
            String nombres,
            String apellidos,
            String telefono,
            String correo,
            LocalDate fechaNacimiento,
            String estado,
            OffsetDateTime ahora) {
        return dsl.insertInto(USUARIO)
                .set(USUARIO.CODIGO_PUBLICO, codigoPublico)
                .set(USUARIO.NOMBRES, nombres)
                .set(USUARIO.APELLIDOS, apellidos)
                .set(USUARIO.TELEFONO_E164, telefono)
                .set(USUARIO.CORREO, correo)
                .set(USUARIO.FECHA_NACIMIENTO, fechaNacimiento)
                .set(USUARIO.ESTADO, estado)
                .set(USUARIO.NIVEL_KYC, "NINGUNO")
                .set(USUARIO.IDIOMA, "es")
                .set(USUARIO.ZONA_HORARIA, "America/La_Paz")
                .set(USUARIO.FECHA_REGISTRO, ahora)
                .returning(USUARIO.ID)
                .fetchOne(USUARIO.ID);
    }

    /**
     * La credencial con la que se va a ingresar, en la misma transaccion del alta.
     *
     * <p>Antes no existia: CU-01 creaba la persona y nadie creaba su credencial, asi
     * que terminar los ocho pasos dejaba una cuenta a la que no se podia entrar. Los
     * parametros del KDF se guardan junto al hash porque endurecerlos maniana tiene
     * que poder hacerse sin invalidar los hashes de ayer: se sabe con cuales se
     * calculo cada uno.
     */
    public UUID guardarCredencial(
            DSLContext dsl,
            UUID usuarioId,
            String hashContrasena,
            String algoritmo,
            String parametrosKdf,
            OffsetDateTime ahora) {
        return dsl.insertInto(CREDENCIAL_ACCESO)
                .set(CREDENCIAL_ACCESO.USUARIO_ID, usuarioId)
                .set(CREDENCIAL_ACCESO.HASH_CONTRASENA, hashContrasena)
                .set(CREDENCIAL_ACCESO.ALGORITMO, algoritmo)
                .set(CREDENCIAL_ACCESO.PARAMETROS_KDF, org.jooq.JSONB.valueOf(parametrosKdf))
                .set(CREDENCIAL_ACCESO.REQUIERE_CAMBIO, false)
                .set(CREDENCIAL_ACCESO.CAMBIADA_EN, ahora)
                .returning(CREDENCIAL_ACCESO.ID)
                .fetchOne(CREDENCIAL_ACCESO.ID);
    }

    /**
     * La cuenta abierta sin documento pasa a revision. La precondicion va en el UPDATE: dos
     * envios simultaneos no abren dos verificaciones, el segundo no cambia ninguna fila.
     */
    public boolean pasarARevisionSiFaltabaDocumento(DSLContext dsl, UUID usuarioId) {
        return dsl.update(USUARIO)
                        .set(USUARIO.ESTADO, "PENDIENTE_VERIFICACION")
                        .set(USUARIO.VERSION, USUARIO.VERSION.plus(1))
                        .where(USUARIO.ID.eq(usuarioId))
                        .and(USUARIO.ESTADO.eq("INCOMPLETO_KYC"))
                        .execute()
                == 1;
    }

    /**
     * H4.S3.M4 (AMB-F11) · la compensacion del alta: la cuenta se abrio PENDIENTE_VERIFICACION pero kyc no pudo
     * registrar su documento. Vuelve a INCOMPLETO_KYC —el estado de la cuenta abierta sin documento—, desde el que la
     * persona envia el documento cuando quiera (CU-02 diferido). La precondicion va en el UPDATE: si otra cosa ya movio
     * la cuenta, no se pisa.
     */
    public boolean volverAIncompletoSiPendiente(DSLContext dsl, UUID usuarioId) {
        return dsl.update(USUARIO)
                        .set(USUARIO.ESTADO, "INCOMPLETO_KYC")
                        .set(USUARIO.VERSION, USUARIO.VERSION.plus(1))
                        .where(USUARIO.ID.eq(usuarioId))
                        .and(USUARIO.ESTADO.eq("PENDIENTE_VERIFICACION"))
                        .execute()
                == 1;
    }

    /** Cada finalidad por separado: aceptar el contrato no es aceptar publicidad. */
    public void registrarConsentimientos(
            DSLContext dsl, UUID usuarioId, List<String> finalidades, String ip, String agente, OffsetDateTime ahora) {
        for (String finalidad : finalidades) {
            dsl.insertInto(
                            CONSENTIMIENTO,
                            CONSENTIMIENTO.USUARIO_ID,
                            CONSENTIMIENTO.TIPO,
                            CONSENTIMIENTO.VERSION_DOCUMENTO,
                            CONSENTIMIENTO.HASH_DOCUMENTO,
                            CONSENTIMIENTO.OTORGADO,
                            CONSENTIMIENTO.FECHA_HORA,
                            CONSENTIMIENTO.IP_ORIGEN,
                            CONSENTIMIENTO.AGENTE_USUARIO)
                    .values(
                            DSL.val(usuarioId),
                            DSL.val(finalidad),
                            DSL.val("1"),
                            DSL.val("0".repeat(64)),
                            DSL.val(true),
                            DSL.val(ahora),
                            comoInet(ip),
                            DSL.val(agente))
                    .execute();
        }
    }

    public void actualizarUsuarioIncompleto(
            DSLContext dsl,
            UUID usuarioId,
            String nombres,
            String apellidos,
            String telefono,
            LocalDate fechaNacimiento,
            String estado,
            OffsetDateTime ahora) {
        dsl.update(USUARIO)
                .set(USUARIO.NOMBRES, nombres)
                .set(USUARIO.APELLIDOS, apellidos)
                .set(USUARIO.TELEFONO_E164, telefono)
                .set(USUARIO.FECHA_NACIMIENTO, fechaNacimiento)
                .set(USUARIO.ESTADO, estado)
                .set(USUARIO.VERSION, USUARIO.VERSION.plus(1))
                .where(USUARIO.ID.eq(usuarioId))
                .execute();
    }

    public void actualizarCredencial(
            DSLContext dsl,
            UUID usuarioId,
            String hashContrasena,
            String algoritmo,
            String parametrosKdf,
            OffsetDateTime ahora) {
        int updated = dsl.update(CREDENCIAL_ACCESO)
                .set(CREDENCIAL_ACCESO.HASH_CONTRASENA, hashContrasena)
                .set(CREDENCIAL_ACCESO.ALGORITMO, algoritmo)
                .set(CREDENCIAL_ACCESO.PARAMETROS_KDF, org.jooq.JSONB.valueOf(parametrosKdf))
                .set(CREDENCIAL_ACCESO.REQUIERE_CAMBIO, false)
                .set(CREDENCIAL_ACCESO.CAMBIADA_EN, ahora)
                .where(CREDENCIAL_ACCESO.USUARIO_ID.eq(usuarioId))
                .execute();
        if (updated == 0) {
            guardarCredencial(dsl, usuarioId, hashContrasena, algoritmo, parametrosKdf, ahora);
        }
    }

    private static Field<Object> comoInet(String ip) {
        return DSL.field("cast({0} as inet)", Object.class, DSL.val(ip));
    }
}
