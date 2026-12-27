package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.PropuestaDePolitica;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio;
import bo.aportaya.notificaciones.infraestructura.PropuestaDePoliticaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-181 · el horario de descanso y el tope por persona, entre dos: una propone y otra, distinta, aprueba. Recien ahi
 * rige. Uno solo no puede sacarle a la gente el descanso ni llenarla de avisos.
 */
@Service
public class CambiarPoliticaDeAvisos {

    private final Datos datos;
    private final CampanaPushRepositorio campanas;
    private final PropuestaDePoliticaRepositorio propuestas;
    private final Outbox outbox;
    private final Reloj reloj;

    public CambiarPoliticaDeAvisos(
            Datos datos,
            CampanaPushRepositorio campanas,
            PropuestaDePoliticaRepositorio propuestas,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.campanas = campanas;
        this.propuestas = propuestas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** Lo que rige y, si hay, el cambio que espera aprobacion. */
    public record Vigente(PoliticaDeMarketing politica, Optional<PropuestaDePolitica> pendiente) {}

    @Transactional(readOnly = true)
    public Vigente ver(ContextoSesion ctx) {
        return datos.conContexto(ctx, this::leer);
    }

    @Transactional
    public Vigente proponer(PoliticaDeMarketing p, UUID clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (propuestas.proponer(dsl, p, ctx.usuarioId(), clave, ahora())) {
                anotar(dsl, propuestas.porClave(dsl, clave).orElseThrow(), ctx);
            } else if (propuestas
                    .porClave(dsl, clave)
                    .filter(repetida -> repetida.propuestaPor().equals(ctx.usuarioId()))
                    .isEmpty()) {
                throw new ConflictoDeEstado(
                        CodigoError.de(181, 3), "Ya hay un cambio esperando aprobacion. Primero se decide ese.");
            }
            return leer(dsl);
        });
    }

    @Transactional
    public Vigente aprobar(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = ahora();
            if (!propuestas.aprobar(dsl, id, ctx.usuarioId(), ahora)) {
                // El UPDATE ya decidio; la lectura es solo para contestar por que.
                PropuestaDePolitica p = propuestas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::laPropuesta);
                if ("PENDIENTE".equals(p.estado())) {
                    throw new ConflictoDeEstado(
                            CodigoError.de(181, 4), "Lo tiene que aprobar otra persona: el cambio lo pediste vos.");
                }
                throw yaDecidida();
            }
            propuestas.regir(dsl, id, ahora);
            anotar(dsl, propuestas.porId(dsl, id).orElseThrow(), ctx);
            return leer(dsl);
        });
    }

    @Transactional
    public Vigente rechazar(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!propuestas.rechazar(dsl, id, ctx.usuarioId(), ahora())) {
                propuestas.porId(dsl, id).orElseThrow(CampanaNoEncontrada::laPropuesta);
                throw yaDecidida();
            }
            anotar(dsl, propuestas.porId(dsl, id).orElseThrow(), ctx);
            return leer(dsl);
        });
    }

    private Vigente leer(DSLContext dsl) {
        return new Vigente(campanas.politica(dsl, ahora()), propuestas.pendiente(dsl));
    }

    private void anotar(DSLContext dsl, PropuestaDePolitica p, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "notificaciones.politica_de_avisos_cambiada",
                        "propuesta_politica_marketing",
                        p.id(),
                        Map.of(
                                "estado",
                                p.estado(),
                                "propuestaPor",
                                p.propuestaPor().toString(),
                                "actorId",
                                ctx.usuarioId().toString()),
                        UUID.fromString(ctx.traza().id())));
    }

    private static ConflictoDeEstado yaDecidida() {
        return new ConflictoDeEstado(CodigoError.de(181, 5), "Ese cambio ya se decidio. Volve a cargar la pagina.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
    }
}
