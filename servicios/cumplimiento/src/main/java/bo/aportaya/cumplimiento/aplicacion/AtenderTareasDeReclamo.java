package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.TareaAbierta;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Desde;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Limite;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareasAbiertasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-52 · lo que se hace con la tarea que dejo una devolucion rechazada (R-CON-09): la toma una persona, que no es quien la rechazo
 * ni quien reclama, y la cierra con una decision y una nota. No reabre el reclamo ni le contesta a nadie.
 */
@Service
public class AtenderTareasDeReclamo {

    private static final Logger BITACORA = LoggerFactory.getLogger(AtenderTareasDeReclamo.class);
    private static final int NOTA_MINIMA = 20;

    private final Datos datos;
    private final TareasAbiertasRepositorio tareas;
    private final BandejaDeReclamosRepositorio reclamos;
    private final Reloj reloj;
    private final Duration antesDeVencer;

    public AtenderTareasDeReclamo(
            Datos datos,
            TareasAbiertasRepositorio tareas,
            BandejaDeReclamosRepositorio reclamos,
            Reloj reloj,
            @Value("${aportaya.reclamos.aviso-antes-de-vencer}") Duration antesDeVencer) {
        this.datos = datos;
        this.tareas = tareas;
        this.reclamos = reclamos;
        this.reloj = reloj;
        this.antesDeVencer = antesDeVencer;
    }

    /** Las urgentes primero y despues por fecha limite. Una fila de rastro por persona cuyo reclamo se listo (regla 90.2.7). */
    @Transactional
    public Pagina abiertas(UUID reclamoId, Desde desde, int limite, ContextoSesion ctx, String ipOrigen) {
        OffsetDateTime ahora = OffsetDateTime.ofInstant(reloj.ahora(), Reloj.ZONA);
        return datos.conContexto(ctx, dsl -> {
            var leidas = tareas.abiertas(dsl, reclamoId, desde, limite + 1);
            var items = leidas.stream().limit(limite).toList();
            reclamos.titularesDe(
                            dsl,
                            items.stream()
                                    .map(TareaAbierta::reclamoId)
                                    .distinct()
                                    .toList())
                    .forEach(titular -> RastroDeLectura.registrar(
                            dsl,
                            ctx.usuarioId(),
                            titular,
                            "FICHA_PARTICIPANTE",
                            "CU-52: tareas de reclamos (RECLAMO_ATENDER)",
                            ipOrigen,
                            ahora));
            return new Pagina(items, leidas.size() > limite);
        });
    }

    /** Dos a la vez: la toma una. Volver a tomar la propia responde lo mismo. */
    @Transactional
    public TareaAbierta tomar(UUID tareaId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            boolean tomada =
                    tareas.tomar(dsl, tareaId, ctx.usuarioId(), reloj.ahora().atOffset(ZoneOffset.UTC));
            var tarea = tareas.porId(dsl, tareaId).orElseThrow(AtenderTareasDeReclamo::inexistente);
            if (!tomada) {
                exigirPropia(tarea, ctx.usuarioId());
                exigirSinResolver(tarea);
            } else {
                // Identificadores: si una vencida cambia de manos, queda quien la tuvo antes.
                BITACORA.info("tarea de reclamo {} tomada por {}", tareaId, ctx.usuarioId());
            }
            return tarea;
        });
    }

    /** La cierra quien la tomo. Repetir la misma decision con la misma nota responde lo mismo. */
    @Transactional
    public TareaAbierta resolver(UUID tareaId, String decision, String nota, ContextoSesion ctx) {
        String limpia = nota.strip();
        return datos.conContexto(ctx, dsl -> {
            boolean resuelta = limpia.length() >= NOTA_MINIMA
                    && tareas.resolver(
                            dsl,
                            tareaId,
                            ctx.usuarioId(),
                            decision,
                            limpia,
                            reloj.ahora().atOffset(ZoneOffset.UTC));
            var tarea = tareas.porId(dsl, tareaId).orElseThrow(AtenderTareasDeReclamo::inexistente);
            if (!resuelta) {
                exigirPropia(tarea, ctx.usuarioId());
                if (limpia.length() < NOTA_MINIMA) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(52, 15), "La nota explica que se decidio, en al menos veinte caracteres.");
                }
                if (!decision.equals(tarea.decision()) || !limpia.equals(tarea.nota())) {
                    exigirSinResolver(tarea);
                }
            }
            return tarea;
        });
    }

    /** Hasta cuando hay para contestar esos reclamos: lo mira quien autoriza la devolucion que esperan (R-CON-10). */
    @Transactional(readOnly = true)
    public List<Limite> limites(List<UUID> pedidos, ContextoSesion ctx) {
        var hasta = reloj.ahora().atOffset(ZoneOffset.UTC).plus(antesDeVencer);
        return datos.conContexto(ctx, dsl -> tareas.limites(dsl, pedidos, hasta));
    }

    private static ErrorDeNegocio inexistente() {
        return new ErrorDeNegocio(CodigoError.de(52, 12), "Esa tarea no existe.");
    }

    private static void exigirPropia(TareaAbierta tarea, UUID quien) {
        if (quien.equals(tarea.rechazadaPor())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(52, 14),
                    "Esa devolucion la rechazaste vos: la tarea la atiende otra persona. Si no hay nadie mas, pedi que"
                            + " habiliten a alguien para atender reclamos.");
        }
        if (!quien.equals(tarea.tomadaPor())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(52, 13),
                    tarea.tomadaPor() == null ? "Primero toma la tarea." : "Esa tarea ya la tiene otra persona.");
        }
    }

    private static void exigirSinResolver(TareaAbierta tarea) {
        if ("RESUELTA".equals(tarea.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(52, 13), "Esa tarea ya esta resuelta.");
        }
    }

    public record Pagina(List<TareaAbierta> items, boolean hayMas) {}
}
