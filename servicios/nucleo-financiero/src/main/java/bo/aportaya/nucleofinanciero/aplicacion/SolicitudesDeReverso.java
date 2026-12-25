package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ReversosPendientes.Impedimento;
import bo.aportaya.nucleofinanciero.dominio.SolicitudDeReverso;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio.Rastro;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudesDeReversoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-14 · que paso con cada reverso pedido, para Contabilidad y Finanzas. No autoriza ni rechaza; deja rastro de quien miro. */
@Service
public class SolicitudesDeReverso {

    private final Datos datos;
    private final SolicitudesDeReversoRepositorio solicitudes;
    private final ReversaDirecta directa;
    private final RastroDelLibro rastro;

    SolicitudesDeReverso(
            Datos datos, SolicitudesDeReversoRepositorio solicitudes, ReversaDirecta directa, RastroDelLibro rastro) {
        this.datos = datos;
        this.solicitudes = solicitudes;
        this.directa = directa;
        this.rastro = rastro;
    }

    @Transactional
    public Pagina listar(
            Optional<String> estado,
            Optional<OffsetDateTime> antesDe,
            Optional<UUID> antesDeId,
            int limite,
            String ip,
            ContextoSesion ctx) {
        if (antesDe.isPresent() != antesDeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(14, 4), "El cursor lleva la fecha y el identificador juntos.");
        }
        return datos.conContexto(ctx, dsl -> {
            var filas = solicitudes.pagina(dsl, estado, antesDe, antesDeId, limite + 1);
            var items = filas.stream()
                    .limit(limite)
                    .map(s -> new Fila(
                            s, s.pendiente() ? directa.cerrada(dsl, s.transaccionOriginalId()) : Optional.empty()))
                    .toList();
            rastro.dejar(
                    dsl,
                    items.stream()
                            .map(f -> f.solicitud().transaccionOriginalId())
                            .toList(),
                    Rastro.lectura("Listado de reversos pedidos (CU-14)"),
                    items.size(),
                    ip,
                    ctx);
            return new Pagina(items, filas.size() > limite);
        });
    }

    /** {@code impedimento}: por que uno pendiente no se puede autorizar, sea quien sea que mire. */
    public record Fila(SolicitudDeReverso solicitud, Optional<Impedimento> impedimento) {}

    public record Pagina(List<Fila> items, boolean hayMas) {}
}
