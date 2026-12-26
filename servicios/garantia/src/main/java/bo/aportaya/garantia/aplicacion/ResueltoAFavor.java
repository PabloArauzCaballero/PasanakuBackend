package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Se acepto el descargo o la apelacion: lo que el expediente le dejo a la persona se deshace, en la transaccion de quien lo
 * resolvio. Se levanta la restriccion y, si era por un atraso, se publica {@code garantia.atraso_desestimado}, con el que
 * {@code aportes} deja de cobrar el recargo por mora (DECISIONES, AMB-L1-1: automatico y anulable). Uno por expediente, lo
 * diga el descargo, la apelacion o la vuelta que publica los que se resolvieron antes de existir este aviso.
 */
public final class ResueltoAFavor {

    public enum Origen {
        DESCARGO,
        APELACION
    }

    /** Un descargo aceptado por otra cosa (un comprobante, un abandono) no dice nada del atraso. */
    public static final Set<String> POR_ATRASO = Set.of("APORTE_ATRASADO", "APORTE_IMPAGO", "APORTE_PARCIAL");

    public static final String MARCA = "garantia.atraso-desestimado";

    private final Outbox outbox;
    private final RestriccionDelExpediente restriccion;
    private final Consumidos marcas = new Consumidos("garantia");

    public ResueltoAFavor(Outbox outbox) {
        this.outbox = outbox;
        this.restriccion = new RestriccionDelExpediente(outbox);
    }

    void aplicar(DSLContext dsl, Expediente e, Origen origen, ContextoSesion ctx, OffsetDateTime ahora) {
        String cual = origen == Origen.DESCARGO ? "el descargo" : "la apelacion";
        restriccion.levantar(dsl, e, "Se acepto " + cual + " del expediente", ctx, ahora);
        avisar(dsl, e, origen, ctx);
    }

    /** {@code false}: no era por un atraso, o ya se habia avisado. */
    boolean avisar(DSLContext dsl, Expediente e, Origen origen, ContextoSesion ctx) {
        if (!POR_ATRASO.contains(e.tipo()) || e.obligacionId() == null || !marcas.registrar(dsl, e.id(), MARCA)) {
            return false;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.atraso_desestimado",
                        "registro_incumplimiento",
                        e.id(),
                        Map.of(
                                "expedienteId", e.id().toString(),
                                "obligacionId", e.obligacionId().toString(),
                                "usuarioId", e.usuarioId().toString(),
                                "origen", origen.name()),
                        UUID.fromString(ctx.traza().id())));
        return true;
    }
}
