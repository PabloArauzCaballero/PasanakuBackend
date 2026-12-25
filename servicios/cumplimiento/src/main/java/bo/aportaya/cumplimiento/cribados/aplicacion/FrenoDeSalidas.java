package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FrenosRepositorio.Causa;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Condicion 125 · pone y quita el freno a las salidas de dinero de una persona, y avisa a {@code nucleo-financiero} en la
 * misma transaccion (outbox).
 *
 * <p>El aviso dice de quien es y si puede sacar dinero, y nunca por que. Sale solo cuando eso cambia: una persona con dos
 * frenos sigue frenada hasta que se liberan los dos.
 */
@Component
public class FrenoDeSalidas {

    private final FrenosRepositorio frenos;
    private final Outbox outbox;
    private final Reloj reloj;

    public FrenoDeSalidas(FrenosRepositorio frenos, Outbox outbox, Reloj reloj) {
        this.frenos = frenos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    void poner(DSLContext dsl, UUID usuarioId, Causa causa, UUID origenId, UUID correlacion) {
        frenos.bloquearPersona(dsl, usuarioId);
        boolean antes = frenos.frenada(dsl, usuarioId);
        frenos.poner(dsl, usuarioId, causa, origenId, ahora());
        avisarSiCambio(dsl, usuarioId, antes, correlacion);
    }

    /** {@code por} vacio: lo libera el sistema, que solo puede con el control de alta. */
    boolean liberar(DSLContext dsl, UUID usuarioId, UUID origenId, Optional<UUID> por, UUID correlacion) {
        frenos.bloquearPersona(dsl, usuarioId);
        boolean antes = frenos.frenada(dsl, usuarioId);
        boolean liberado = frenos.liberar(dsl, origenId, por, ahora());
        avisarSiCambio(dsl, usuarioId, antes, correlacion);
        return liberado;
    }

    /** Una identidad recien aprobada no saca dinero hasta que se la criba; si ya paso ese control antes, no se la frena. */
    public void porAlta(DSLContext dsl, UUID usuarioId, UUID esperaId, UUID correlacion) {
        if (!frenos.yaPasoElAlta(dsl, usuarioId)) {
            poner(dsl, usuarioId, Causa.CONTROL_DE_ALTA, esperaId, correlacion);
        }
    }

    private void avisarSiCambio(DSLContext dsl, UUID usuarioId, boolean antes, UUID correlacion) {
        boolean ahoraFrenada = frenos.frenada(dsl, usuarioId);
        if (antes == ahoraFrenada) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "cumplimiento.salidas_actualizadas",
                        "salidas_de_persona",
                        usuarioId,
                        Map.of(
                                "usuarioId", usuarioId.toString(),
                                "habilitadas", !ahoraFrenada,
                                "decididaEn", ahora().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                        correlacion));
    }

    /** La hora DESPUES del candado de la persona: ordena dos cambios suyos que lleguen cruzados. */
    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
