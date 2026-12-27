package bo.aportaya.identidad.aplicacion;

import static bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado.ROL_DE_SISTEMA;

import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.CandadoDePersona;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;

/** Las escrituras de CU-135 sobre {@code rol} y {@code rol_permiso}: lo que ocurre cuando el cambio se aplica. */
final class CambiosDeRoles {

    private final RolesPersonalizadosRepositorio roles;
    private final AccesosRepositorio accesos;

    CambiosDeRoles(RolesPersonalizadosRepositorio roles, AccesosRepositorio accesos) {
        this.roles = roles;
        this.accesos = accesos;
    }

    UUID aplicarCreacion(
            DSLContext dsl,
            String codigo,
            String nombre,
            String descripcion,
            Set<String> permisos,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        UUID rolId = roles.insertarRol(dsl, codigo, nombre, descripcion, ctx.usuarioId(), ahora);
        roles.agregarPermisos(dsl, rolId, permisos);
        return rolId;
    }

    /**
     * Si el rol pierde un permiso, las sesiones de quienes lo tienen se cierran en la misma transaccion: su token todavia lo
     * lleva. Al volver a entrar reciben lo que quedo. Sumar un permiso no cierra nada.
     *
     * <p>Primero espera a las asignaciones en curso: una sin confirmar no se veria entre los titulares, y esa persona podria
     * entrar con el permiso viejo. Despues toma el candado de cada titular, en orden, para que un ingreso a medio terminar deje
     * su sesion a la vista. La hora del cierre es la de despues de esperar: los demas servicios leen los cierres por su hora.
     *
     * <p>Sumar un permiso tambien espera, y antes de tocar la fila del rol: la base pide ese candado al escribir el permiso, y
     * tomarlos al reves traba a quien suma con quien quita.
     */
    void aplicarEdicion(
            DSLContext dsl,
            UUID rolId,
            String nombre,
            String descripcion,
            Set<String> agregados,
            Set<String> quitados,
            Supplier<OffsetDateTime> reloj) {
        if (!agregados.isEmpty() || !quitados.isEmpty()) {
            roles.esperarAsignacionesEnCurso(dsl);
        }
        if (!roles.actualizarRol(dsl, rolId, nombre, descripcion)) {
            throw new ErrorDeNegocio(ROL_DE_SISTEMA, "Ese rol no se puede editar.");
        }
        roles.agregarPermisos(dsl, rolId, agregados);
        roles.quitarPermisos(dsl, rolId, quitados);
        if (!quitados.isEmpty()) {
            var titulares = new TreeSet<>(roles.titularesVigentes(dsl, rolId, reloj.get()));
            titulares.forEach(titular -> CandadoDePersona.tomar(dsl, titular));
            OffsetDateTime cierre = reloj.get();
            titulares.forEach(
                    titular -> accesos.cerrarSesionesDe(dsl, titular, "Su rol perdio permisos (CU-135)", cierre));
        }
    }
}
