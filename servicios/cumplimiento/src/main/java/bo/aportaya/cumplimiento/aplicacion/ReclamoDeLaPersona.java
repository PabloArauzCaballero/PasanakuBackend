package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.SalidaReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoPropioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S7.M1 · El reclamo que presenta la propia persona desde la app («se puede reclamar un error», por ejemplo de su
 * calificacion). La persona sale del token, nunca del cuerpo (BOLA); canal APP y punto PR-APP; el plazo y el evento los
 * resuelve {@link CU52AtenderReclamo#ingresar}. Idempotente por contenido: el mismo reclamo abierto de la misma persona
 * devuelve el mismo recibo y no emite otro evento.
 */
@Service
public class ReclamoDeLaPersona {

    /** Producto con el que se registran los reclamos de la persona. */
    static final String PRODUCTO_PROPIO = "PARTICIPANTE";

    private final Datos datos;
    private final ReclamoPropioRepositorio reclamos;
    private final CU52AtenderReclamo cu52;

    public ReclamoDeLaPersona(Datos datos, ReclamoPropioRepositorio reclamos, CU52AtenderReclamo cu52) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.cu52 = cu52;
    }

    @Transactional
    public SalidaReclamo ingresar(String categoria, String descripcion, ContextoSesion ctx) {
        if (descripcion == null || descripcion.isBlank()) {
            throw new ErrorDeNegocio(CodigoError.de(52, 8), "El reclamo necesita una descripcion.");
        }
        String texto = descripcion.strip();
        var previo = datos.conContexto(
                ctx, dsl -> reclamos.abiertoIgual(dsl, ctx.usuarioId(), categoria, PRODUCTO_PROPIO, texto));
        if (previo.isPresent()) {
            var r = previo.get();
            return new SalidaReclamo(r.id(), r.codigo(), r.plazo(), r.diasHabiles(), r.estado());
        }
        return cu52.ingresar(
                new EntradaReclamo(ctx.usuarioId(), "PR-APP", categoria, PRODUCTO_PROPIO, null, texto, "APP", null),
                ctx);
    }
}
