package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * El UNICO lugar que resuelve (socio, actor) → rol, o 404 (BOLA, regla 90.1.3). Lo usan todas las rutas del portal.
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

    public RolDelSocio resolver(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operadorAdmitido) {
        var rol = vinculos.rolActivo(dsl, socioId, ctx.usuarioId()).flatMap(RolDelSocio::delVinculo);
        if (rol.isPresent()) {
            return rol.get();
        }
        if (operadorAdmitido && vinculos.existeSocio(dsl, socioId)) {
            return RolDelSocio.OPERADOR;
        }
        throw ErrorDeSocio.noEncontrado();
    }
}
