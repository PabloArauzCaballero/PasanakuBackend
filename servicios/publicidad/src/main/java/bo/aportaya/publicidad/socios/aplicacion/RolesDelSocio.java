package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El UNICO lugar que resuelve (socio, actor) → lo que puede, o 404 (BOLA, regla 90.1.3). Lo usan todas las rutas del portal.
 *
 * <p>Orden: si la persona tiene un vinculo ACTIVO con rol en ESE socio, ese rol manda (aunque ademas sea operador). Si
 * no, y la ruta admite al operador ({@code PUBLICIDAD_ANUNCIANTES} como permiso alternativo) y la sesion lo trae, actua
 * como {@link RolDelSocio#OPERADOR} sobre un socio que exista. En cualquier otro caso: 404, nunca 403, para no contar
 * que el socio existe.
 */
@Component
public class RolesDelSocio {

    private final VinculosDelSocioRepositorio vinculos;

    public RolesDelSocio(VinculosDelSocioRepositorio vinculos) {
        this.vinculos = vinculos;
    }

    public AccesoDelSocio resolver(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operadorAdmitido) {
        var acceso = vinculos.acceso(dsl, socioId, ctx.usuarioId());
        if (acceso.isPresent()) {
            return acceso.get();
        }
        if (operadorAdmitido && vinculos.existeSocio(dsl, socioId)) {
            return AccesoDelSocio.de(RolDelSocio.OPERADOR);
        }
        if (vinculos.activoSinRol(dsl, socioId, ctx.usuarioId())) {
            throw ErrorDeSocio.sinRolAsignado();
        }
        throw ErrorDeSocio.noEncontrado();
    }

    /**
     * Lo mismo para las rutas anteriores al portal (CU-141 y CU-142): exige el permiso, y un vinculo previo a los roles
     * (CU-139, {@code rol} nulo) conserva lo que ya podia por ahi.
     */
    public void exigirEnRutaPrevia(
            DSLContext dsl, UUID socioId, ContextoSesion ctx, PermisoDelSocio permiso, String codigo) {
        if (!vinculos.activoSinRol(dsl, socioId, ctx.usuarioId())) {
            exigir(dsl, socioId, ctx, false, permiso, codigo);
        }
    }

    /**
     * La forma corta para una operacion del portal (E7): resuelve y exige el permiso. Sin vinculo, 404; con vinculo y sin
     * el permiso, 403 con {@code codigo}. Se lee la base en cada pedido: revocar a alguien rige en su pedido siguiente,
     * aunque tenga la sesion abierta.
     */
    public AccesoDelSocio exigir(
            DSLContext dsl,
            UUID socioId,
            ContextoSesion ctx,
            boolean operadorAdmitido,
            PermisoDelSocio permiso,
            String codigo) {
        return resolver(dsl, socioId, ctx, operadorAdmitido).exigir(permiso, codigo);
    }
}
