package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDelSocio;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * El acceso que alguien pide darle a otra persona, todavia sin validar (E7, CU-145).
 *
 * <p>Las reglas, en orden: la forma tiene sentido (una plantilla no lleva permisos sueltos; a medida lleva al menos uno;
 * con sucursales elegidas hay al menos una, y un ADMIN no se limita por sucursal), las sucursales son de ESTE negocio, y
 * nadie da lo que no tiene.
 */
public record AsignacionDeAcceso(
        String rol, List<PermisoDelSocio> permisos, boolean todasLasSucursales, Set<UUID> sucursales) {

    AccesoDelSocio validar(DSLContext dsl, UUID socioId, AccesoDelSocio quien, SucursalesDelSocio delNegocio) {
        RolDelSocio plantilla = RolDelSocio.delVinculo(rol).orElseThrow(() -> invalido("rol", "Ese rol no existe."));
        boolean aMedida = plantilla == RolDelSocio.A_MEDIDA;
        if (aMedida == permisos.isEmpty()) {
            throw invalido(
                    "permisos",
                    aMedida ? "Elegi al menos un permiso." : "Una plantilla ya trae sus permisos: no se suman otros.");
        }
        if (todasLasSucursales == !sucursales.isEmpty()) {
            throw invalido("sucursales", "Elegi todas las sucursales o al menos una.");
        }
        if (plantilla == RolDelSocio.ADMIN && !todasLasSucursales) {
            throw invalido("sucursales", "Quien administra el negocio lo hace en todas las sucursales.");
        }
        if (!todasLasSucursales && permisos.stream().anyMatch(PermisoDelSocio.DE_DINERO::contains)) {
            throw new ErrorDeSocio(
                    422,
                    "AP-CU145-16",
                    "La billetera y la cuenta bancaria son de todo el negocio: solo las maneja quien trabaja en todas las sucursales.",
                    Map.of("campo", "permisos"));
        }
        if (!todasLasSucursales
                && !delNegocio.delSocio(dsl, socioId, sucursales).containsAll(sucursales)) {
            throw new ErrorDeSocio(
                    422, "AP-CU145-14", "Una de las sucursales no es de este negocio.", Map.of("campo", "sucursales"));
        }
        var acceso = new AccesoDelSocio(
                plantilla,
                aMedida ? PermisoDelSocio.completar(permisos) : plantilla.permisos(),
                todasLasSucursales,
                sucursales);
        if (!quien.abarca(acceso)) {
            throw noOtorgable();
        }
        return acceso;
    }

    static ErrorDeSocio noOtorgable() {
        return new ErrorDeSocio(
                403, "AP-CU145-11", "No podes dar ni quitar permisos que vos no tenes.", Map.of("campo", "permisos"));
    }

    private static ErrorDeSocio invalido(String campo, String mensaje) {
        return new ErrorDeSocio(400, "AP-VAL-01", mensaje, Map.of("campo", campo));
    }
}
