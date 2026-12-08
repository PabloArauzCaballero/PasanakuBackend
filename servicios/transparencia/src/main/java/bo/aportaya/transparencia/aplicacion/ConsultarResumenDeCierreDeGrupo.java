package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.transparencia.infraestructura.ResumenDeGrupoRepositorio;
import bo.aportaya.transparencia.infraestructura.clientes.GruposPorHttp;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D10 (Pablo, 2026-12-08): el resumen de cierre de un grupo, solo agregados. Lo ve quien es integrante del grupo (la
 * pertenencia es de {@code grupos}; si no responde, no se sabe y se deniega: regla 98.2.4). Un grupo sin hechos
 * responde en cero.
 */
@Service
public class ConsultarResumenDeCierreDeGrupo {

    private final GruposPorHttp grupos;
    private final Datos datos;
    private final ResumenDeGrupoRepositorio resumenes;

    public ConsultarResumenDeCierreDeGrupo(GruposPorHttp grupos, Datos datos, ResumenDeGrupoRepositorio resumenes) {
        this.grupos = grupos;
        this.datos = datos;
        this.resumenes = resumenes;
    }

    @Transactional(readOnly = true)
    public Resumen ejecutar(UUID grupoId, ContextoSesion ctx) {
        // La pertenencia se pregunta con quien llama: ser integrante es lo unico que abre este resumen.
        if (!grupos.compartenGrupo(grupoId, ctx.usuarioId())) {
            throw new AccessDeniedException("no es integrante del grupo");
        }
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    var t = resumenes.totalesDelGrupo(dsl, grupoId);
                    return new Resumen(
                            grupoId,
                            new Totales(t.hechos(), t.suman(), t.restan(), t.personas()),
                            resumenes.porTipo(dsl, grupoId).stream()
                                    .map(x -> new PorTipo(x.tipo(), x.cantidad()))
                                    .toList());
                }));
    }

    public record Resumen(UUID grupoId, Totales totales, List<PorTipo> porTipo) {}

    public record Totales(long hechos, long suman, long restan, long personas) {}

    public record PorTipo(String tipo, long cantidad) {}
}
