package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Objects;
import org.jooq.DSLContext;

/**
 * Reintento seguro de la respuesta de CU-52 (backoffice carril A · H3): la MISMA respuesta del MISMO responsable sobre
 * un reclamo que ya cerro es el recibo de antes, sin otro evento ni hallazgo. El esquema de cumplimiento no tiene
 * respuesta_idempotente: el estado guardado es la clave.
 */
final class ReintentoDeRespuesta {

    private static final BandejaDeReclamosRepositorio REGISTRADAS = new BandejaDeReclamosRepositorio();

    private ReintentoDeRespuesta() {}

    static boolean esLaMisma(DSLContext dsl, EntradaRespuesta entrada, ContextoSesion ctx) {
        return REGISTRADAS
                .ficha(dsl, entrada.reclamoId())
                .filter(f -> "CERRADO".equals(f.reclamo().estado()))
                .filter(f -> ctx.usuarioId().equals(f.reclamo().responsableId()))
                .filter(f -> entrada.resultado().equals(f.resultado()))
                .filter(f -> entrada.respuesta().equals(f.respuesta()))
                .filter(f -> Objects.equals(entrada.devolucionId(), f.devolucionId()))
                .isPresent();
    }
}
