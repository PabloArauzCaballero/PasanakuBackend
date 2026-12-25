package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.ROL;
import static bo.aportaya.identidad.generado.Tables.USUARIO;
import static bo.aportaya.identidad.generado.Tables.USUARIO_INTERNO;

import bo.aportaya.identidad.web.generado.modelo.EntradaActualizarUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoDetalle;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

@Component
public class UsuariosInternosRepositorio {

    private final AccesosRepositorio accesos;
    private final RolesYPermisosRepositorio rolesYPermisos;
    private final LecturaDeUsuariosInternos lectura;

    public UsuariosInternosRepositorio(AccesosRepositorio accesos, RolesYPermisosRepositorio rolesYPermisos) {
        this.accesos = accesos;
        this.rolesYPermisos = rolesYPermisos;
        this.lectura = new LecturaDeUsuariosInternos(accesos);
    }

    public List<UsuarioInternoResumen> listar(DSLContext dsl, FiltroDeUsuariosInternos filtro, OffsetDateTime ahora) {
        return lectura.listar(dsl, filtro, ahora);
    }

    public Optional<UsuarioInternoDetalle> consultar(DSLContext dsl, UUID usuarioId, OffsetDateTime ahora) {
        return lectura.consultar(dsl, usuarioId, ahora);
    }

    public UsuarioInternoDetalle crear(
            DSLContext dsl, EntradaAltaUsuarioInterno entrada, UUID operadorId, OffsetDateTime ahora) {
        return crear(dsl, entrada, operadorId, ahora, true);
    }

    /** El rol con el que se pide el alta. */
    public UUID rolDelAlta(DSLContext dsl, EntradaAltaUsuarioInterno entrada) {
        return dsl.select(ROL.ID)
                .from(ROL)
                .where(ROL.CODIGO.eq(entrada.getRolCodigo()))
                .fetchOptional(ROL.ID)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(8, 1), "El rol especificado no existe."));
    }

    /** {@code darElRol = false}: el rol espera a una segunda persona y la cuenta nace sin ninguno (ADR-095). */
    public UsuarioInternoDetalle crear(
            DSLContext dsl,
            EntradaAltaUsuarioInterno entrada,
            UUID operadorId,
            OffsetDateTime ahora,
            boolean darElRol) {
        if (dsl.fetchExists(dsl.selectOne().from(USUARIO).where(USUARIO.CORREO.eq(entrada.getCorreo())))) {
            throw new ErrorDeNegocio(CodigoError.de(1, 2), "Ya existe un usuario registrado con ese correo.");
        }
        if (dsl.fetchExists(dsl.selectOne().from(USUARIO).where(USUARIO.TELEFONO_E164.eq(entrada.getTelefono())))) {
            throw new ErrorDeNegocio(CodigoError.de(1, 3), "Ya existe un usuario registrado con ese telefono.");
        }

        UUID rolId = rolDelAlta(dsl, entrada);

        UUID usuarioId = UUID.randomUUID();
        String codigoPublico =
                "OP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);

        dsl.insertInto(USUARIO)
                .set(USUARIO.ID, usuarioId)
                .set(USUARIO.CODIGO_PUBLICO, codigoPublico)
                .set(USUARIO.NOMBRES, entrada.getNombres())
                .set(USUARIO.APELLIDOS, entrada.getApellidos())
                .set(USUARIO.CORREO, entrada.getCorreo())
                .set(USUARIO.TELEFONO_E164, entrada.getTelefono())
                .set(USUARIO.FECHA_NACIMIENTO, entrada.getFechaNacimiento())
                .set(USUARIO.ESTADO, "ACTIVO")
                .set(USUARIO.NIVEL_KYC, "NINGUNO")
                .set(USUARIO.IDIOMA, "ES_BO")
                .set(USUARIO.ZONA_HORARIA, "America/La_Paz")
                .set(USUARIO.FECHA_REGISTRO, ahora)
                .set(USUARIO.VERSION, 1)
                .execute();

        dsl.insertInto(USUARIO_INTERNO)
                .set(USUARIO_INTERNO.ID, UUID.randomUUID())
                .set(USUARIO_INTERNO.USUARIO_ID, usuarioId)
                .set(USUARIO_INTERNO.DEPARTAMENTO, entrada.getDepartamento())
                .set(USUARIO_INTERNO.CARGO, entrada.getCargo())
                .set(USUARIO_INTERNO.DEBE_CAMBIAR_CONTRASENA, true)
                .execute();

        // F1.L4.M04 / P-1: el alta NO crea credencial. No hay clave provisional que alguien pueda conocer ni adivinar:
        // la
        // persona recibe una invitacion de un solo uso (EmisorDeInvitaciones) y es ella quien fija su clave y enrola su
        // TOTP al abrirla (InvitacionesDeCuenta.completar crea la credencial). Mientras tanto el ingreso responde igual
        // que para una clave mala (CU04Autenticar paga el hash senuelo cuando no hay credencial).

        // Asignacion inicial del rol
        if (darElRol) {
            accesos.asignar(dsl, usuarioId, rolId, "GLOBAL", Optional.empty(), operadorId, Optional.empty(), ahora);
        }

        return consultar(dsl, usuarioId, ahora).orElseThrow();
    }

    public UsuarioInternoDetalle actualizar(
            DSLContext dsl,
            UUID usuarioId,
            EntradaActualizarUsuarioInterno entrada,
            UUID operadorId,
            OffsetDateTime ahora) {
        UUID uId = resolverUsuarioId(dsl, usuarioId);

        if (entrada.getDepartamento() != null && !entrada.getDepartamento().isBlank()) {
            dsl.update(USUARIO_INTERNO)
                    .set(USUARIO_INTERNO.DEPARTAMENTO, entrada.getDepartamento())
                    .where(USUARIO_INTERNO.USUARIO_ID.eq(uId))
                    .execute();
        }
        if (entrada.getCargo() != null && !entrada.getCargo().isBlank()) {
            dsl.update(USUARIO_INTERNO)
                    .set(USUARIO_INTERNO.CARGO, entrada.getCargo())
                    .where(USUARIO_INTERNO.USUARIO_ID.eq(uId))
                    .execute();
        }
        if (entrada.getEstado() != null) {
            String nuevoEstado = entrada.getEstado().getValue();
            // La precondicion va en la escritura (96.3.2): por esta ruta solo se alterna ACTIVO <-> SUSPENDIDO. Una
            // baja, un bloqueo de seguridad o un pre-registro NO se reactivan con un PATCH, ni siquiera el de personal
            // interno: la activacion de personas es del KYC, y la baja tiene su propio caso de uso.
            int filas = dsl.update(USUARIO)
                    .set(USUARIO.ESTADO, nuevoEstado)
                    .where(USUARIO.ID.eq(uId))
                    .and(USUARIO.ESTADO.in("ACTIVO", "SUSPENDIDO"))
                    .execute();
            if (filas != 1) {
                throw new ErrorDeNegocio(
                        CodigoError.de(8, 10), "Esa cuenta no admite este cambio de estado por esta ruta.");
            }

            if (!"ACTIVO".equalsIgnoreCase(nuevoEstado)) {
                String motivo =
                        entrada.getMotivo() != null && !entrada.getMotivo().isBlank()
                                ? entrada.getMotivo()
                                : "Cambio de estado a " + nuevoEstado;
                accesos.cerrarSesionesDe(dsl, uId, motivo, ahora);
            }
        }

        return consultar(dsl, uId, ahora).orElseThrow();
    }

    /**
     * GU-17 (A8): completa la fecha de quien esta «sin dato». La precondicion va en la escritura (regla 96.3): si ya
     * tiene una, no se toca y devuelve {@code false}.
     */
    public boolean completarFechaDeNacimiento(DSLContext dsl, UUID usuarioId, LocalDate fecha) {
        UUID uId = resolverUsuarioId(dsl, usuarioId);
        return dsl.update(USUARIO)
                        .set(USUARIO.FECHA_NACIMIENTO, fecha)
                        .where(USUARIO.ID.eq(uId))
                        .and(USUARIO.FECHA_NACIMIENTO.isNull())
                        .execute()
                == 1;
    }

    public UsuarioInternoDetalle desbloquear(
            DSLContext dsl, UUID usuarioId, String motivo, UUID operadorId, OffsetDateTime ahora) {
        UUID uId = resolverUsuarioId(dsl, usuarioId);

        // IDCU-SEG-089: se libera el modelo que lee el login (`bloqueo_cuenta`).
        accesos.liberarBloqueos(dsl, uId, operadorId, ahora);

        // La columna vieja se sigue limpiando hasta que el cambio de esquema la retire
        // (F1.L4.M01 / F0.L4.M04): la vista de detalle todavia la muestra.
        dsl.update(USUARIO_INTERNO)
                .setNull(USUARIO_INTERNO.BLOQUEADO_HASTA)
                .setNull(USUARIO_INTERNO.MOTIVO_BLOQUEO)
                .where(USUARIO_INTERNO.USUARIO_ID.eq(uId))
                .execute();

        return consultar(dsl, uId, ahora).orElseThrow();
    }

    /**
     * F1.L4.M10 (IDCU-SEG-076): ¿es personal interno? Solo quien tiene fila en {@code usuario_interno} se gestiona por
     * esta ruta; el id de cualquier otra persona (un participante, por ejemplo) NO existe aca.
     */
    public boolean esInterno(DSLContext dsl, UUID id) {
        return dsl.fetchExists(dsl.selectOne()
                .from(USUARIO_INTERNO)
                .where(USUARIO_INTERNO.USUARIO_ID.eq(id).or(USUARIO_INTERNO.ID.eq(id))));
    }

    /** Con JOIN obligatorio a {@code usuario_interno}: un id que no es de personal interno es «no encontrado». */
    private UUID resolverUsuarioId(DSLContext dsl, UUID id) {
        return dsl.select(USUARIO.ID)
                .from(USUARIO)
                .join(USUARIO_INTERNO)
                .on(USUARIO_INTERNO.USUARIO_ID.eq(USUARIO.ID))
                .where(USUARIO.ID.eq(id).or(USUARIO_INTERNO.ID.eq(id)))
                .fetchOptional(USUARIO.ID)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(8, 1), "Usuario interno no encontrado."));
    }
}
