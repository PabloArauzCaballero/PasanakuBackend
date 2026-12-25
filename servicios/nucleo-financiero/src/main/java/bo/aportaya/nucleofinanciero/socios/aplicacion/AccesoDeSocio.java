package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * El control a nivel de objeto de la billetera del socio (BOLA, regla 90.1.3): el permiso {@code PORTAL_SOCIO} dice que
 * la persona usa el portal, no que represente a ESTE socio. Se pregunta a publicidad en CADA pedido y ANTES de abrir la
 * transaccion (invariante 6): sin respuesta, 503 sin numeros; sin vinculo, 404; con un rol que no alcanza, 403.
 */
@Component
public class AccesoDeSocio {

    private static final Logger BITACORA = LoggerFactory.getLogger(AccesoDeSocio.class);

    private final RepresentacionDeSocios representacion;

    public AccesoDeSocio(RepresentacionDeSocios representacion) {
        this.representacion = representacion;
    }

    /** El rol de quien pide en ese socio, si esta entre los permitidos; si no, el rechazo con su estado. */
    public RolDelSocio exigir(UUID socioId, ContextoSesion ctx, Set<RolDelSocio> permitidos, CodigoError siNoAlcanza) {
        return exigirRepresentacion(socioId, ctx, permitidos, siNoAlcanza).rol();
    }

    /** Igual, con el estado del socio: para lo que ademas exige que el negocio este ACTIVO (cobrar por QR). */
    public Representa exigirRepresentacion(
            UUID socioId, ContextoSesion ctx, Set<RolDelSocio> permitidos, CodigoError siNoAlcanza) {
        RepresentacionDeSocios.Veredicto veredicto;
        try {
            veredicto = representacion.consultar(socioId, ctx.usuarioId());
        } catch (RuntimeException sinRespuesta) {
            // El circuito ya traduce la falla a NoVerificable; esto cubre al adaptador sin proxy (o un error que se
            // escape): una excepcion nunca autoriza ni se convierte en 500, falla cerrado igual.
            veredicto = new NoVerificable(sinRespuesta.getClass().getSimpleName());
        }
        return switch (veredicto) {
            case NoVerificable nv -> {
                BITACORA.warn("representacion no verificable socio={} causa={}", socioId, nv.causa());
                throw ErrorDeSocio.noVerificable();
            }
            case NoRepresenta nr -> throw ErrorDeSocio.noRepresenta();
            case Representa r -> {
                if (!permitidos.contains(r.rol())) {
                    throw new ErrorDeSocio(
                            HttpStatus.FORBIDDEN, siNoAlcanza, "Tu rol en el socio no permite esta operacion.");
                }
                yield r;
            }
        };
    }
}
