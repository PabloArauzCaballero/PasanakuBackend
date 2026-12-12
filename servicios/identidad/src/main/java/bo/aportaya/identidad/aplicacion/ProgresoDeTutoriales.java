package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ProgresoDeTutorialFila;
import bo.aportaya.identidad.infraestructura.ProgresoDeTutorialRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-045 · el avance de cada persona en los tutoriales guiados. El dueño es SIEMPRE el de la sesion: ninguna operacion
 * recibe un identificador de usuario, asi que no hay forma de leer ni de escribir el avance de otra persona (y la
 * politica de fila de la base lo repite por si esta capa fallara).
 *
 * <p>Las dos escrituras son idempotentes por construccion: guardar es un upsert por (usuario, tutorial) y reiniciar deja
 * la fila en {@code pendiente}, que el listado no devuelve. Las marcas de tiempo las manda el cliente (es su reloj el
 * que vio el paso) pero nunca en el futuro del servidor, y {@code terminadoEn} lo completa el servidor si el estado es
 * final y el cliente no lo mando.
 */
@Service
public class ProgresoDeTutoriales {

    private static final Set<String> ESTADOS = Set.of("pendiente", "en-progreso", "completado", "omitido");
    private static final Set<String> FINALES = Set.of("completado", "omitido");

    private final Datos datos;
    private final ProgresoDeTutorialRepositorio repositorio;
    private final Reloj reloj;

    public ProgresoDeTutoriales(Datos datos, ProgresoDeTutorialRepositorio repositorio, Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    /** Lo que el cliente quiere dejar guardado, ya sin el dueño. */
    public record Avance(
            String tutorialId,
            String version,
            String estado,
            String pasoId,
            int indice,
            OffsetDateTime iniciadoEn,
            OffsetDateTime terminadoEn,
            OffsetDateTime ultimaInteraccion,
            int repeticiones) {}

    @Transactional(readOnly = true)
    public List<ProgresoDeTutorialFila> listar(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.listar(dsl, ctx.usuarioId()));
    }

    @Transactional
    public ProgresoDeTutorialFila guardar(Avance a, ContextoSesion ctx) {
        validar(a);
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        OffsetDateTime ultima = noDespuesDe(a.ultimaInteraccion(), ahora);
        OffsetDateTime iniciado = noDespuesDe(a.iniciadoEn(), ultima);
        OffsetDateTime terminado = FINALES.contains(a.estado())
                ? (a.terminadoEn() == null ? ultima : noDespuesDe(a.terminadoEn(), ahora))
                : null;
        ProgresoDeTutorialFila entrada = new ProgresoDeTutorialFila(
                a.tutorialId(),
                a.version(),
                a.estado(),
                a.pasoId(),
                a.indice(),
                iniciado,
                terminado,
                ultima,
                a.repeticiones());
        return datos.conContexto(ctx, dsl -> repositorio.guardar(dsl, ctx.usuarioId(), entrada));
    }

    /** Empezar de cero: lo que no esta no se puede reiniciar y no es un error. */
    @Transactional
    public void reiniciar(String tutorialId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            repositorio.reiniciar(dsl, ctx.usuarioId(), tutorialId, ahora);
            return null;
        });
    }

    private static void validar(Avance a) {
        if (!ESTADOS.contains(a.estado())) {
            throw new ErrorDeDominio("El estado del tutorial no es uno de los conocidos.");
        }
        if (a.indice() < 0 || a.repeticiones() < 0) {
            throw new ErrorDeDominio("El indice y las repeticiones no pueden ser negativos.");
        }
    }

    private static OffsetDateTime noDespuesDe(OffsetDateTime valor, OffsetDateTime tope) {
        return valor.isAfter(tope) ? tope : valor;
    }
}
