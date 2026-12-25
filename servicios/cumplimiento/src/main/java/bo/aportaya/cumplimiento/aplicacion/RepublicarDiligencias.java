package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-02, puesta al dia · vuelve a publicar la ultima diligencia completa de cada persona, para que quien las aplica alcance las
 * que se aprobaron antes de que las escuchara. No decide ni cambia nada aca.
 *
 * <p>No eleva a quien hoy tiene un caso abierto, otra diligencia sin aprobar o se declaro PEP despues: esas las cuenta aparte y
 * las resuelve Cumplimiento a mano (la lista, en docs/operacion/puesta-al-dia-diligencias.md).
 *
 * <p>Repetirla es inofensivo: el aviso lleva la fecha en que se DECIDIO, y quien lo recibe descarta lo que no es posterior a lo
 * que ya aplico. Va de a tramos, cada uno en su transaccion: si se corta, se vuelve a correr entera.
 */
@Service
public class RepublicarDiligencias {

    private final Datos datos;
    private final DiligenciaRepositorio diligencias;
    private final Outbox outbox;

    public RepublicarDiligencias(Datos datos, DiligenciaRepositorio diligencias, Outbox outbox) {
        this.datos = datos;
        this.diligencias = diligencias;
        this.outbox = outbox;
    }

    /**
     * @param aMano las que no se publicaron: las resuelve Cumplimiento
     * @param ultima la ultima persona del tramo; vacia si ya no quedan
     */
    public record Tramo(int publicadas, int aMano, Optional<UUID> ultima) {}

    @Transactional
    public Tramo tramo(Optional<UUID> despuesDe, int cuantas, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var completas = diligencias.ultimasCompletas(dsl, despuesDe, cuantas);
            var publicables = completas.stream().filter(d -> !d.aMano()).toList();
            for (var d : publicables) {
                outbox.emitir(
                        dsl,
                        AvisoDeDiligenciaElevada.evento(
                                d.id(),
                                d.usuarioId(),
                                d.nivel(),
                                d.riesgo(),
                                d.completadaEn(),
                                UUID.fromString(ctx.traza().id())));
            }
            return new Tramo(
                    publicables.size(),
                    completas.size() - publicables.size(),
                    completas.isEmpty()
                            ? Optional.empty()
                            : Optional.of(completas.getLast().usuarioId()));
        });
    }
}
