package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AmbitoDeRol;
import bo.aportaya.identidad.dominio.RolesParaPersonalInterno;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.ClaseDeRol;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.security.access.AccessDeniedException;

/** La misma lista blanca que la asignacion: ni participantes, ni socios, ni identidades de servicio (F1.L4.M10). */
final class RolDePersonalInterno {

    private RolDePersonalInterno() {}

    static void exigir(DSLContext dsl, AccesosRepositorio accesos, UUID rolId, String codigo) {
        String ambito = accesos.ambitoDelRol(dsl, rolId).orElse("");
        if (!AmbitoDeRol.GLOBAL.name().equals(ambito)
                || !RolesParaPersonalInterno.admiteAsignacionNueva(codigo, ambito, ClaseDeRol.de(dsl, rolId))) {
            throw new AccessDeniedException(
                    "El rol " + codigo + " no esta en la lista de roles que se otorgan a personal interno");
        }
    }
}
