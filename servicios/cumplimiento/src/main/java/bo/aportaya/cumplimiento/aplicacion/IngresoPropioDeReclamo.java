package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.SalidaReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoPropioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El ingreso desde la app o la web (H3.S7.M1) sobre CU-52. Reintentar el mismo envio no abre otro expediente: si la
 * persona ya tiene abierto el mismo reclamo (misma categoria, producto y texto), se devuelve ese.
 */
@Service
public class IngresoPropioDeReclamo {

    private final Datos datos;
    private final ReclamoPropioRepositorio propios;
    private final CU52AtenderReclamo cu52;

    public IngresoPropioDeReclamo(Datos datos, ReclamoPropioRepositorio propios, CU52AtenderReclamo cu52) {
        this.datos = datos;
        this.propios = propios;
        this.cu52 = cu52;
    }

    @Transactional
    public SalidaDeIngreso ingresar(EntradaReclamo entrada, ContextoSesion ctx) {
        var previo = datos.conContexto(
                ctx,
                dsl -> propios.abiertoIgual(
                        dsl, entrada.usuarioId(), entrada.categoria(), entrada.producto(), entrada.descripcion()));
        if (previo.isPresent()) {
            var a = previo.get();
            return new SalidaDeIngreso(
                    new SalidaReclamo(a.id(), a.codigo(), a.plazoRespuesta(), a.diasHabilesPlazo(), a.estado()), true);
        }
        return new SalidaDeIngreso(cu52.ingresar(entrada, ctx), false);
    }

    /** @param repetido true si ya estaba abierto el mismo reclamo y no se creo otro */
    public record SalidaDeIngreso(SalidaReclamo reclamo, boolean repetido) {}
}
