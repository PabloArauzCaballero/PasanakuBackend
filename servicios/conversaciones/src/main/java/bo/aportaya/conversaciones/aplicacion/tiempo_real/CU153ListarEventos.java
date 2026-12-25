package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio.Cabecera;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-153 · reanudar por version: los eventos de una conversacion posteriores a {@code desde}, en orden de version.
 * Lo usan la ruta {@code listarEventosDeConversacion} (rellenar un hueco) y el marco {@code autenticar} con
 * {@code reanudar} (sin estado critico en memoria: el feed es la base, skill realtime-websockets §5).
 *
 * <p>Fuera del feed → {@link FueraDelFeed} (409 / {@code resincronizar}): el primer evento que falta es mas viejo que
 * {@code feed-retencion-dias}, o faltan mas de {@code max-eventos-por-reanudacion}. El feed no se recorta borrando
 * (es append-only, ambiguedad L2-A4): la ventana se aplica por {@code ocurrido_en}.
 */
@Service
public class CU153ListarEventos {

    private final Datos datos;
    private final FeedRepositorio feed;
    private final AutorizacionEnVivo autorizacion;
    private final Reloj reloj;
    private final int maximo;
    private final int diasDeFeed;

    public CU153ListarEventos(
            Datos datos,
            FeedRepositorio feed,
            AutorizacionEnVivo autorizacion,
            Reloj reloj,
            @Value("${aportaya.conversaciones.tiempo-real.max-eventos-por-reanudacion}") int maximo,
            @Value("${aportaya.conversaciones.tiempo-real.feed-retencion-dias}") int diasDeFeed) {
        this.datos = datos;
        this.feed = feed;
        this.autorizacion = autorizacion;
        this.reloj = reloj;
        this.maximo = maximo;
        this.diasDeFeed = diasDeFeed;
    }

    @Transactional(readOnly = true)
    public Pagina listar(ContextoSesion ctx, UUID conversacionId, long desde, int limite) {
        Lado lado = autorizacion.ladoDe(ctx.usuarioId(), conversacionId).orElseThrow(ConversacionNoVisible::new);
        return datos.conContexto(ctx, dsl -> {
            Cabecera cabecera = feed.cabecera(dsl, conversacionId).orElseThrow(ConversacionNoVisible::new);
            if (desde >= cabecera.ultimaVersion()) {
                return new Pagina(List.of(), cabecera.ultimaVersion());
            }
            if (cabecera.ultimaVersion() - desde > maximo) {
                throw new FueraDelFeed();
            }
            Optional<OffsetDateTime> primero = feed.ocurridoDe(dsl, conversacionId, desde + 1);
            OffsetDateTime borde = reloj.ahora().atOffset(ZoneOffset.UTC).minusDays(diasDeFeed);
            if (primero.isEmpty() || primero.get().isBefore(borde)) {
                throw new FueraDelFeed();
            }
            int tope = Math.max(1, Math.min(limite, maximo));
            List<EventoEnVivo> eventos = feed.desde(dsl, conversacionId, desde, tope).stream()
                    .map(f -> VistaDelEvento.para(conversacionId, f, cabecera, ctx.usuarioId(), lado))
                    .toList();
            return new Pagina(eventos, cabecera.ultimaVersion());
        });
    }

    /** Un solo evento, para el fan-out (lo pide el consumidor del evento publicado; null si no existe). */
    @Transactional(readOnly = true)
    public Optional<EventoEnVivo> uno(
            ContextoSesion ctx, UUID conversacionId, long version, UUID espectador, Lado lado) {
        return datos.conContexto(
                ctx, dsl -> feed.cabecera(dsl, conversacionId).flatMap(c -> feed.una(dsl, conversacionId, version)
                        .map(f -> VistaDelEvento.para(conversacionId, f, c, espectador, lado))));
    }

    public record Pagina(List<EventoEnVivo> eventos, long ultimaVersion) {}
}
