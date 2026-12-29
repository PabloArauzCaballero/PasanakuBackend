package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.SalidasDePersonaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 142 · a quien no puede pagar su cuota porque su billetera no se lo permite no le corre el plazo. Avisa a quienes cuentan
 * plazos si el de una persona esta detenido, y nada mas: ni la causa, ni desde donde
 * (contratos/pactos/nucleo-financiero-plazo-de-persona.json).
 *
 * <p>Se repite a diario lo vigente y lo reanudado hace poco, con la MISMA hora de decision: si un mensaje se pierde, el dia
 * siguiente lo corrige, y a quien ya lo tenia no le cambia nada.
 */
@Service
public class PlazosDePersonas {

    static final Duration REANUDADO_HACE_POCO = Duration.ofDays(30);

    private final Datos datos;
    private final SalidasDePersonaRepositorio salidas;
    private final Outbox outbox;
    private final Reloj reloj;

    public PlazosDePersonas(Datos datos, SalidasDePersonaRepositorio salidas, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.salidas = salidas;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    void avisar(DSLContext dsl, UUID usuarioId, boolean puedePagar, OffsetDateTime decididoEn, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.plazo_de_persona",
                        "plazo_de_persona",
                        usuarioId,
                        Map.of(
                                "usuarioId", usuarioId.toString(),
                                "detenido", !puedePagar,
                                "decididoEn",
                                        String.valueOf(decididoEn
                                                .atZoneSameInstant(ZoneOffset.UTC)
                                                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))),
                        correlacion));
    }

    /**
     * Repite una tanda, a partir de la persona que sigue a {@code despuesDe}.
     *
     * @return la ultima persona de la tanda; vacio cuando no queda ninguna
     */
    @Transactional
    public Optional<UUID> repetir(Optional<UUID> despuesDe, int cuantas, ContextoSesion sistema) {
        OffsetDateTime desde = reloj.ahora().atOffset(ZoneOffset.UTC).minus(REANUDADO_HACE_POCO);
        return datos.conContexto(sistema, dsl -> {
            var tanda = salidas.paraRepetir(dsl, despuesDe, desde, cuantas);
            tanda.forEach(s -> avisar(dsl, s.usuarioId(), s.habilitadas(), s.decididaEn(), UUID.randomUUID()));
            return tanda.isEmpty()
                    ? Optional.<UUID>empty()
                    : Optional.of(tanda.getLast().usuarioId());
        });
    }
}
