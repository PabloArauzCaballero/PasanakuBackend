package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio.Avance;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.LecturaRepositorio.Publicado;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-153 · marcar lectura (ruta {@code marcarLectura} y marco {@code leido}): avanza la entrega y la lectura propias
 * con {@code GREATEST} en la escritura (R-CHT-04) y deja en el feed, en la misma transaccion y con su outbox
 * {@code conversaciones.evento_publicado}, un {@code ENTREGADO} si avanzo la entrega y un {@code VISTO} si avanzo la
 * lectura y nadie apago el visto (C3). Sin contenido de mensajes en los eventos.
 *
 * <p>Las politicas de fila de {@code participante_conversacion} y {@code preferencia_chat} solo dejan pasar al sistema:
 * primero se comprueba que quien marca es parte de esa conversacion y recien despues se escribe como sistema, solo su fila.
 */
@Service
public class CU153MarcarLectura implements LecturaEnVivo {

    /** AP-CU153-03 LECTURA_FUERA_DE_RANGO: hastaSecuencia mayor que la ultima secuencia de la conversacion. */
    public static final CodigoError FUERA_DE_RANGO = CodigoError.de(153, 3);

    private static final String TEMA = "conversaciones.evento_publicado";

    private final Datos datos;
    private final LecturaRepositorio lecturas;
    private final AutorizacionEnVivo autorizacion;
    private final Outbox outbox = new Outbox("conversaciones");

    public CU153MarcarLectura(Datos datos, LecturaRepositorio lecturas, AutorizacionEnVivo autorizacion) {
        this.datos = datos;
        this.lecturas = lecturas;
        this.autorizacion = autorizacion;
    }

    /** La ruta REST: devuelve la posicion vigente. */
    @Transactional
    public Posicion marcar(ContextoSesion ctx, UUID conversacionId, long hastaSecuencia) {
        return aplicar(ctx, conversacionId, hastaSecuencia).posicion();
    }

    /** El marco {@code leido}: devuelve las versiones nuevas del feed para avisarlas en vivo. */
    @Override
    @Transactional
    public List<Long> marcar(UUID usuarioId, UUID conversacionId, long hastaSecuencia, String correlacion) {
        ContextoSesion ctx = ContextoSesion.de(usuarioId, "PARTICIPANTE", new Traza(correlacion));
        return aplicar(ctx, conversacionId, hastaSecuencia).versiones();
    }

    private Resultado aplicar(ContextoSesion ctx, UUID conversacionId, long hasta) {
        Lado lado = autorizacion.ladoDe(ctx.usuarioId(), conversacionId).orElseThrow(ConversacionNoVisible::new);
        // La politica de fila de la posicion y de las preferencias solo deja al sistema, y aca hay que mirar tambien el
        // visto
        // del otro lado. El acceso ya se comprobo arriba, por conversacion, y todo se escribe con el id de quien lee.
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    long ultima = lecturas.bloquear(dsl, conversacionId).orElseThrow(ConversacionNoVisible::new);
                    if (hasta < 0 || hasta > ultima) {
                        throw new ErrorDeNegocio(FUERA_DE_RANGO, "La secuencia esta fuera de la conversacion");
                    }
                    Avance avance = lecturas.avanzar(dsl, conversacionId, ctx.usuarioId(), lado.name(), hasta);
                    List<Long> versiones = new ArrayList<>();
                    String datosDelEvento = "{\"lado\":\"" + lado.name() + "\",\"hastaSecuencia\":" + hasta + "}";
                    if (avance.entregada() > avance.entregadaAntes()) {
                        versiones.add(publicar(dsl, ctx, conversacionId, "ENTREGADO", datosDelEvento));
                    }
                    if (avance.leida() > avance.leidaAntes() && !lecturas.vistoApagado(dsl, conversacionId)) {
                        versiones.add(publicar(dsl, ctx, conversacionId, "VISTO", datosDelEvento));
                    }
                    return new Resultado(new Posicion(conversacionId, avance.entregada(), avance.leida()), versiones);
                }));
    }

    private long publicar(
            org.jooq.DSLContext dsl, ContextoSesion ctx, UUID conversacionId, String tipo, String datosJson) {
        Publicado p = lecturas.registrarEvento(dsl, conversacionId, tipo, datosJson);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        TEMA,
                        "conversacion",
                        conversacionId,
                        Map.of(
                                "conversacionId", conversacionId.toString(),
                                "version", p.version(),
                                "tipoEvento", tipo,
                                "clienteId", p.clienteId().toString(),
                                "socioId", p.socioId().toString(),
                                "ocurridoEn", p.ocurridoEn().toString()),
                        correlacion(ctx)));
        return p.version();
    }

    /** La traza de la peticion si es un UUID; si no, una nueva (el outbox exige un correlationId UUID). */
    private static UUID correlacion(ContextoSesion ctx) {
        return Traza.canonico(ctx.traza().id()).map(UUID::fromString).orElseGet(UUID::randomUUID);
    }

    public record Posicion(UUID conversacionId, long ultimaSecuenciaEntregada, long ultimaSecuenciaLeida) {}

    private record Resultado(Posicion posicion, List<Long> versiones) {}
}
