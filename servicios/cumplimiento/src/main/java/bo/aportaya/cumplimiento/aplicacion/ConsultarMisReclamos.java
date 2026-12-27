package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio.Ficha;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-52 · los reclamos de quien pregunta, con su plazo y su respuesta. La persona sale de la sesion. {@code vencido}
 * compara el limite GUARDADO con la hora: no recalcula ningun plazo (R-CON-01).
 */
@Service
public class ConsultarMisReclamos {

    private static final List<String> SIN_RESPUESTA = List.of("INGRESADO", "EN_ANALISIS");

    private final Datos datos;
    private final BandejaDeReclamosRepositorio reclamos;
    private final Reloj reloj;

    public ConsultarMisReclamos(Datos datos, BandejaDeReclamosRepositorio reclamos, Reloj reloj) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Pagina listar(int limite, Optional<OffsetDateTime> desde, Optional<UUID> desdeId, ContextoSesion ctx) {
        if (desde.isPresent() != desdeId.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(52, 7), "El cursor vino a medias.");
        }
        var filas = datos.conContexto(ctx, dsl -> reclamos.propios(dsl, ctx.usuarioId(), desde, desdeId, limite + 1));
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), Reloj.ZONA);
        var items = filas.stream().limit(limite).map(f -> mio(f, ahora)).toList();
        return new Pagina(items, filas.size() > limite);
    }

    private static MiReclamo mio(Ficha f, OffsetDateTime ahora) {
        var r = f.reclamo();
        return new MiReclamo(
                r.id(),
                r.codigo(),
                r.categoria(),
                r.producto(),
                f.descripcion(),
                r.montoReclamado(),
                r.moneda(),
                r.estado(),
                r.fechaIngreso(),
                r.limiteVigente(),
                r.plazoProrrogadoHasta() != null,
                SIN_RESPUESTA.contains(r.estado()) && r.limiteVigente().isBefore(ahora),
                f.resultado(),
                f.respuesta(),
                f.fechaRespuesta());
    }

    /** Lo que la persona ve de su reclamo: quien lo atiende no sale de aca. */
    public record MiReclamo(
            UUID id,
            String codigo,
            String categoria,
            String producto,
            String descripcion,
            BigDecimal montoReclamado,
            String moneda,
            String estado,
            OffsetDateTime fechaIngreso,
            OffsetDateTime limiteVigente,
            boolean prorrogado,
            boolean vencido,
            String resultado,
            String respuesta,
            OffsetDateTime fechaRespuesta) {}

    public record Pagina(List<MiReclamo> items, boolean hayMas) {}
}
