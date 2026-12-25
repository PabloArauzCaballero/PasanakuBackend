package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.ASIGNACION_ROL;
import static bo.aportaya.identidad.generado.Tables.BLOQUEO_CUENTA;
import static bo.aportaya.identidad.generado.Tables.CREDENCIAL_ACCESO;
import static bo.aportaya.identidad.generado.Tables.ROL;
import static bo.aportaya.identidad.generado.Tables.SESION;
import static bo.aportaya.identidad.generado.Tables.USUARIO;

import bo.aportaya.identidad.dominio.PerfilDeAcceso;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Lecturas de identidad para el ingreso. Sin logica: la decision es de los atomos.
 */
@Component
public class UsuarioRepositorio {

    public Optional<UUID> porTelefono(DSLContext dsl, String telefonoE164) {
        return dsl.select(USUARIO.ID)
                .from(USUARIO)
                .where(USUARIO.TELEFONO_E164.eq(telefonoE164))
                .and(USUARIO.ELIMINADO_EN.isNull())
                .fetchOptional(USUARIO.ID);
    }

    /**
     * La cuenta de ese correo, sin importar mayusculas ni espacios de los bordes.
     *
     * <p>{@code uq_usuario_correo} compara exacto, asi que dos cuentas pueden diferir solo
     * en mayusculas. En ese caso el correo no identifica a nadie y se responde vacio: el
     * ingreso lo trata igual que un correo que no existe, nunca elige una al azar.
     */
    public Optional<UUID> porCorreo(DSLContext dsl, String correo) {
        List<UUID> cuentas = dsl.select(USUARIO.ID)
                .from(USUARIO)
                .where(DSL.lower(USUARIO.CORREO).eq(correo.strip().toLowerCase(Locale.ROOT)))
                .and(USUARIO.ELIMINADO_EN.isNull())
                .limit(2)
                .fetch(USUARIO.ID);
        return cuentas.size() == 1 ? Optional.of(cuentas.get(0)) : Optional.empty();
    }

    /**
     * GU-18: una cuenta de servicio vencida o revocada no abre sesion (CU-136). Quien no es cuenta de servicio no tiene
     * fila en {@code cuenta_servicio} y esta consulta le da {@code false}: el login de las personas no cambia.
     */
    public boolean cuentaDeServicioNoVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        var tabla = org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("identidad", "cuenta_servicio"));
        var usuario = org.jooq.impl.DSL.field(org.jooq.impl.DSL.name("usuario_id"), org.jooq.impl.SQLDataType.UUID);
        var estado = org.jooq.impl.DSL.field(org.jooq.impl.DSL.name("estado"), org.jooq.impl.SQLDataType.VARCHAR);
        var vence = org.jooq.impl.DSL.field(
                org.jooq.impl.DSL.name("vence_en"), org.jooq.impl.SQLDataType.TIMESTAMPWITHTIMEZONE);
        return dsl.fetchExists(dsl.selectOne()
                .from(tabla)
                .where(usuario.eq(usuarioId))
                .and(estado.eq("REVOCADA").or(vence.le(ahora))));
    }

    public Optional<String> estadoDe(DSLContext dsl, UUID usuarioId) {
        return dsl.select(USUARIO.ESTADO)
                .from(USUARIO)
                .where(USUARIO.ID.eq(usuarioId))
                .fetchOptional(USUARIO.ESTADO);
    }

    public Optional<String> hashDeCredencial(DSLContext dsl, UUID usuarioId) {
        return dsl.select(CREDENCIAL_ACCESO.HASH_CONTRASENA)
                .from(CREDENCIAL_ACCESO)
                .where(CREDENCIAL_ACCESO.USUARIO_ID.eq(usuarioId))
                .orderBy(CREDENCIAL_ACCESO.CAMBIADA_EN.desc())
                .limit(1)
                .fetchOptional(CREDENCIAL_ACCESO.HASH_CONTRASENA);
    }

    /**
     * Los ambitos y departamentos de sus roles VIGENTES: de ahi sale si es operador y con que rol de sesion. Vigente es
     * lo mismo que cuenta {@code PermisosEfectivos}: sin revocar y sin {@code vigente_hasta} vencido (F1.L4.M09).
     */
    public PerfilDeAcceso perfilDe(DSLContext dsl, UUID usuarioId) {
        var filas = dsl.select(ROL.AMBITO, ROL.DEPARTAMENTO)
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL
                        .VIGENTE_HASTA
                        .isNull()
                        .or(ASIGNACION_ROL.VIGENTE_HASTA.gt(org.jooq.impl.DSL.currentOffsetDateTime())))
                .fetch();
        List<String> ambitos = filas.map(f -> f.get(ROL.AMBITO));
        List<String> departamentos = filas.stream()
                .filter(f -> PerfilDeAcceso.AMBITO_OPERADOR.equals(f.get(ROL.AMBITO)))
                .map(f -> f.get(ROL.DEPARTAMENTO))
                .filter(java.util.Objects::nonNull)
                .toList();
        return new PerfilDeAcceso(ambitos, departamentos);
    }

    /** The active SUPER_ADMIN assignment determines the mandatory three-factor login. */
    public boolean esSuperAdmin(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ROL.CODIGO.eq("SUPER_ADMIN"))
                .and(ROL.AMBITO.eq(PerfilDeAcceso.AMBITO_OPERADOR))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL
                        .VIGENTE_HASTA
                        .isNull()
                        .or(ASIGNACION_ROL.VIGENTE_HASTA.gt(DSL.currentOffsetDateTime()))));
    }

    /**
     * H1 (2026-12-25): a SUPER_ADMIN assignment still in force that was granted after this session started. Such a
     * session never proved the three factors as SUPER_ADMIN, so it cannot carry that role.
     */
    public boolean superAdminOtorgadoTrasIniciar(DSLContext dsl, UUID usuarioId, UUID sesionId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .join(SESION)
                .on(SESION.ID.eq(sesionId).and(SESION.USUARIO_ID.eq(usuarioId)))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ROL.CODIGO.eq("SUPER_ADMIN"))
                .and(ROL.AMBITO.eq(PerfilDeAcceso.AMBITO_OPERADOR))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL
                        .VIGENTE_HASTA
                        .isNull()
                        .or(ASIGNACION_ROL.VIGENTE_HASTA.gt(DSL.currentOffsetDateTime())))
                .and(ASIGNACION_ROL.OTORGADA_EN.gt(SESION.INICIADA_EN)));
    }

    public boolean tieneBloqueoVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return dsl.fetchExists(dsl.selectFrom(BLOQUEO_CUENTA)
                .where(BLOQUEO_CUENTA.USUARIO_ID.eq(usuarioId))
                .and(BLOQUEO_CUENTA.LIBERADA_EN.isNull())
                .and(BLOQUEO_CUENTA.DESBLOQUEA_EN.isNull().or(BLOQUEO_CUENTA.DESBLOQUEA_EN.gt(ahora))));
    }
}
