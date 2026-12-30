package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.ASIGNACION_ROL;
import static bo.aportaya.identidad.generado.Tables.BLOQUEO_CUENTA;
import static bo.aportaya.identidad.generado.Tables.PAR_INCOMPATIBLE;
import static bo.aportaya.identidad.generado.Tables.PERMISO;
import static bo.aportaya.identidad.generado.Tables.ROL;
import static bo.aportaya.identidad.generado.Tables.ROL_PERMISO;
import static bo.aportaya.identidad.generado.Tables.SESION;
import static bo.aportaya.identidad.generado.Tables.USUARIO;

import bo.aportaya.identidad.dominio.MotivoDeRevocacion;
import bo.aportaya.identidad.dominio.PermisosEfectivos.AsignacionVigente;
import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import bo.aportaya.identidad.dominio.SegregacionDeFunciones.Par;
import bo.aportaya.identidad.dominio.UnSoloCargo;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Roles, permisos y asignaciones. Sin logica: la decision es de los atomos. */
@Component
public class AccesosRepositorio {

    private final boolean unSoloCargo;

    /** Sin la regla de un solo cargo: las pruebas que arman el repositorio a mano. La aplicacion usa el del entorno. */
    public AccesosRepositorio() {
        this(false);
    }

    public AccesosRepositorio(boolean unSoloCargo) {
        this.unSoloCargo = unSoloCargo;
    }

    /** Vale en todo lo que no sea solo {@code local} o {@code test}: la misma marca que la decision D-7. */
    @Autowired
    public AccesosRepositorio(Environment entorno) {
        this(!ConfiguracionDeCodigoDeCorreo.soloPerfilesDePrueba(entorno.getActiveProfiles()));
    }

    public Optional<String> ambitoDelRol(DSLContext dsl, UUID rolId) {
        // Un rol retirado (GU-16) deja de existir para asignar: no se borra, pero tampoco se otorga mas.
        return dsl.select(ROL.AMBITO)
                .from(ROL)
                .where(ROL.ID.eq(rolId))
                .and(ROL.RETIRADO_EN.isNull())
                .fetchOptional(ROL.AMBITO);
    }

    /**
     * Los pares de permisos incompatibles del catalogo (R-SEG-04, F1.L4.M11). Cada par sale con sus codigos en orden
     * alfabetico (el orden por id de la tabla es arbitrario) y la lista en orden estable: el mensaje no depende de los UUID.
     */
    public List<Par> paresIncompatibles(DSLContext dsl) {
        var a = PERMISO.as("pa");
        var b = PERMISO.as("pb");
        return dsl.select(a.CODIGO, b.CODIGO, PAR_INCOMPATIBLE.ADMITE_EXCEPCION)
                .from(PAR_INCOMPATIBLE)
                .join(a)
                .on(a.ID.eq(PAR_INCOMPATIBLE.PERMISO_A_ID))
                .join(b)
                .on(b.ID.eq(PAR_INCOMPATIBLE.PERMISO_B_ID))
                .orderBy(a.CODIGO, b.CODIGO)
                .fetch(r -> r.value1().compareTo(r.value2()) <= 0
                        ? new Par(r.value1(), r.value2(), r.value3())
                        : new Par(r.value2(), r.value1(), r.value3()));
    }

    public Set<String> permisosDelRol(DSLContext dsl, UUID rolId) {
        return new TreeSet<>(dsl.select(PERMISO.CODIGO)
                .from(ROL_PERMISO)
                .join(PERMISO)
                .on(PERMISO.ID.eq(ROL_PERMISO.PERMISO_ID))
                .where(ROL_PERMISO.ROL_ID.eq(rolId))
                // D3: un permiso quitado (con fecha de fin) deja de contar.
                .and(ROL_PERMISO.VIGENTE_HASTA.isNull().or(ROL_PERMISO.VIGENTE_HASTA.gt(DSL.currentOffsetDateTime())))
                .fetch(PERMISO.CODIGO));
    }

    /** Las asignaciones del usuario con la ventana y los permisos de cada rol. */
    public List<AsignacionVigente> asignacionesDe(DSLContext dsl, UUID usuarioId) {
        List<AsignacionVigente> asignaciones = new ArrayList<>();
        for (Record fila : dsl.select(
                        ASIGNACION_ROL.ROL_ID,
                        ASIGNACION_ROL.OTORGADA_EN,
                        ASIGNACION_ROL.VIGENTE_HASTA,
                        ASIGNACION_ROL.REVOCADA_EN)
                .from(ASIGNACION_ROL)
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .fetch()) {
            asignaciones.add(new AsignacionVigente(
                    fila.get(ASIGNACION_ROL.OTORGADA_EN),
                    Optional.ofNullable(fila.get(ASIGNACION_ROL.VIGENTE_HASTA)),
                    Optional.ofNullable(fila.get(ASIGNACION_ROL.REVOCADA_EN)),
                    permisosDelRol(dsl, fila.get(ASIGNACION_ROL.ROL_ID))));
        }
        return asignaciones;
    }

    /**
     * Los codigos de los roles VIGENTES del usuario.
     *
     * <p>Varios endpoints declaran el codigo de un rol como permiso ({@code ADMIN_PLATAFORMA},
     * {@code SOPORTE}, {@code ORGANIZADOR}) y el token solo llevaba el rol de sesion
     * ({@code PARTICIPANTE} o {@code BACKOFFICE}) y los permisos del catalogo: esos endpoints
     * eran inalcanzables con un token real.
     */
    public Set<String> codigosDeRolesVigentes(DSLContext dsl, UUID usuarioId, OffsetDateTime enLaFecha) {
        return new TreeSet<>(dsl.select(ROL.CODIGO)
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ASIGNACION_ROL.OTORGADA_EN.le(enLaFecha))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL.VIGENTE_HASTA.isNull().or(ASIGNACION_ROL.VIGENTE_HASTA.ge(enLaFecha)))
                .fetch(ROL.CODIGO));
    }

    public UUID asignar(
            DSLContext dsl,
            UUID usuarioId,
            UUID rolId,
            String ambito,
            Optional<UUID> ambitoId,
            UUID otorgadaPor,
            Optional<OffsetDateTime> vigenteHasta,
            OffsetDateTime ahora) {
        exigirUnSoloCargo(dsl, usuarioId, rolId, ahora);
        return dsl.insertInto(ASIGNACION_ROL)
                .set(ASIGNACION_ROL.USUARIO_ID, usuarioId)
                .set(ASIGNACION_ROL.ROL_ID, rolId)
                .set(ASIGNACION_ROL.AMBITO, ambito)
                .set(ASIGNACION_ROL.AMBITO_ID, ambitoId.orElse(null))
                .set(ASIGNACION_ROL.OTORGADA_POR, otorgadaPor)
                .set(ASIGNACION_ROL.OTORGADA_EN, ahora)
                .set(ASIGNACION_ROL.VIGENTE_HASTA, vigenteHasta.orElse(null))
                .returning(ASIGNACION_ROL.ID)
                .fetchOne(ASIGNACION_ROL.ID);
    }

    /**
     * La precondicion de la escritura: el candado por persona se toma antes de mirar y dura hasta el fin de la
     * transaccion, asi que dos asignaciones a la vez no pasan las dos.
     */
    public void exigirUnSoloCargo(DSLContext dsl, UUID usuarioId, UUID rolId, OffsetDateTime ahora) {
        if (!unSoloCargo
                || !dsl.select(ROL.CODIGO, ROL.AMBITO)
                        .from(ROL)
                        .where(ROL.ID.eq(rolId))
                        .fetch()
                        .stream()
                        .anyMatch(r -> RolesParaPersonalInterno.admite(r.value1(), r.value2()))) {
            return;
        }
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "identidad:un-cargo:" + usuarioId);
        boolean yaTiene = dsl
                .select(ROL.CODIGO, ROL.AMBITO)
                .from(ASIGNACION_ROL)
                .join(ROL)
                .on(ROL.ID.eq(ASIGNACION_ROL.ROL_ID))
                .where(ASIGNACION_ROL.USUARIO_ID.eq(usuarioId))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL.VIGENTE_HASTA.isNull().or(ASIGNACION_ROL.VIGENTE_HASTA.gt(ahora)))
                .fetch()
                .stream()
                .anyMatch(r -> RolesParaPersonalInterno.admite(r.value1(), r.value2()));
        if (yaTiene) {
            throw UnSoloCargo.rechazo();
        }
    }

    /** Revocar escribe; **la fila no se borra** ({@code R-AUD-01}). */
    public int revocar(DSLContext dsl, UUID asignacionId, String motivo, OffsetDateTime ahora) {
        return dsl.update(ASIGNACION_ROL)
                .set(ASIGNACION_ROL.REVOCADA_EN, ahora)
                .set(
                        ASIGNACION_ROL.MOTIVO_REVOCACION,
                        MotivoDeRevocacion.de("", motivo, MotivoDeRevocacion.LARGO_EN_ASIGNACION))
                .where(ASIGNACION_ROL.ID.eq(asignacionId))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .execute();
    }

    public Optional<UUID> rolDe(DSLContext dsl, UUID asignacionId) {
        return dsl.select(ASIGNACION_ROL.ROL_ID)
                .from(ASIGNACION_ROL)
                .where(ASIGNACION_ROL.ID.eq(asignacionId))
                .fetchOptional(ASIGNACION_ROL.ROL_ID);
    }

    public Optional<UUID> titularDe(DSLContext dsl, UUID asignacionId) {
        return dsl.select(ASIGNACION_ROL.USUARIO_ID)
                .from(ASIGNACION_ROL)
                .where(ASIGNACION_ROL.ID.eq(asignacionId))
                .fetchOptional(ASIGNACION_ROL.USUARIO_ID);
    }

    /**
     * Libera los bloqueos vigentes de la cuenta en {@code bloqueo_cuenta}, que es lo que lee el
     * ingreso (IDCU-SEG-089). Antes, desbloquear a un interno limpiaba
     * {@code usuario_interno.bloqueado_hasta}, que el login no lee, y el interno seguia afuera.
     * Quien libera sale de la sesion del operador, nunca del cuerpo.
     */
    public int liberarBloqueos(DSLContext dsl, UUID usuarioId, UUID liberadoPor, OffsetDateTime ahora) {
        return dsl.update(BLOQUEO_CUENTA)
                .set(BLOQUEO_CUENTA.LIBERADA_EN, ahora)
                .set(BLOQUEO_CUENTA.LIBERADA_POR, liberadoPor)
                .where(BLOQUEO_CUENTA.USUARIO_ID.eq(usuarioId))
                .and(BLOQUEO_CUENTA.LIBERADA_EN.isNull())
                .execute();
    }

    /**
     * Revocar un permiso y dejar viva la sesion que lo usaba no es revocar nada. El motivo se recorta a la
     * columna ({@code VARCHAR(80)}): un motivo de suspension de 200 caracteres hacia fallar el acto entero.
     */
    public int cerrarSesionesDe(DSLContext dsl, UUID usuarioId, String motivo, OffsetDateTime ahora) {
        CandadoDePersona.tomar(dsl, usuarioId);
        return dsl.update(SESION)
                .set(SESION.REVOCADA_EN, ahora)
                .set(SESION.MOTIVO_REVOCACION, MotivoDeRevocacion.de("", motivo, MotivoDeRevocacion.LARGO_EN_SESION))
                .where(SESION.USUARIO_ID.eq(usuarioId))
                .and(SESION.REVOCADA_EN.isNull())
                .execute();
    }

    /**
     * IDCU-FRAGIL-101 (F1.L4.M14): serializa los actos que pueden dejar a la plataforma sin quien
     * administre accesos. Cuenta administradores y despues escribe: sin el candado dos revocaciones
     * paralelas de los dos ultimos pasan la comprobacion cada una. Se libera con la transaccion,
     * asi que cubre tambien la escritura que sigue a la comprobacion.
     */
    public void serializarContinuidadDeAdministracion(DSLContext dsl) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "identidad:continuidad-administracion");
    }

    /**
     * Cuantas PERSONAS conservan el permiso por una asignacion vigente (sin revocar, ya otorgada y sin vencer)
     * con la cuenta ACTIVA, sin contar las asignaciones ni el usuario excluidos (GU-11).
     *
     * <p>Antes se contaban FILAS de asignacion vivas: una asignacion vencida, una cuenta suspendida o dos roles
     * de la misma persona contaban como «otro administrador», y la plataforma podia quedarse sin nadie que
     * pudiera entrar a administrar accesos.
     */
    public int titularesVigentesDelPermiso(
            DSLContext dsl,
            String codigoDePermiso,
            Collection<UUID> asignacionesExcluidas,
            Optional<UUID> usuarioExcluido,
            OffsetDateTime ahora) {
        Condition excluidas =
                asignacionesExcluidas.isEmpty() ? DSL.noCondition() : ASIGNACION_ROL.ID.notIn(asignacionesExcluidas);
        Condition excluido = usuarioExcluido
                .<Condition>map(usuario -> ASIGNACION_ROL.USUARIO_ID.ne(usuario))
                .orElse(DSL.noCondition());
        return dsl.select(DSL.countDistinct(ASIGNACION_ROL.USUARIO_ID))
                .from(ASIGNACION_ROL)
                .join(ROL_PERMISO)
                .on(ROL_PERMISO.ROL_ID.eq(ASIGNACION_ROL.ROL_ID))
                .join(PERMISO)
                .on(PERMISO.ID.eq(ROL_PERMISO.PERMISO_ID))
                .join(USUARIO)
                .on(USUARIO.ID.eq(ASIGNACION_ROL.USUARIO_ID))
                .where(PERMISO.CODIGO.eq(codigoDePermiso))
                .and(ROL_PERMISO.VIGENTE_HASTA.isNull().or(ROL_PERMISO.VIGENTE_HASTA.gt(ahora)))
                .and(USUARIO.ESTADO.eq("ACTIVO"))
                .and(ASIGNACION_ROL.REVOCADA_EN.isNull())
                .and(ASIGNACION_ROL.OTORGADA_EN.le(ahora))
                .and(ASIGNACION_ROL.VIGENTE_HASTA.isNull().or(ASIGNACION_ROL.VIGENTE_HASTA.gt(ahora)))
                .and(excluidas)
                .and(excluido)
                .fetchOne(0, int.class);
    }
}
