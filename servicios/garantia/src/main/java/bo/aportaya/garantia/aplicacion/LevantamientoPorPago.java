package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.DeudaDeLaPersona;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.garantia.infraestructura.RestriccionesDeCobranza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * CU-27 criterio 3 · al acreditarse el ultimo pago, la restriccion se levanta sola, en la misma transaccion del abono:
 * asi no hay una segunda lectura que llegue antes que el pago, y un evento repetido, que no abona, tampoco levanta.
 *
 * <p>Solo las de cobranza, y solo cuando consta que no queda deuda viva, dada por perdida ni sin confirmar. Queda a
 * nombre del sistema (sin persona), con su motivo, su linea en el historial del expediente y su evento.
 */
final class LevantamientoPorPago {

    static final String MOTIVO = "CU-27: se acredito el ultimo pago de la deuda";

    private final GestionRepositorio gestion = new GestionRepositorio();
    private final ExpedienteRepositorio expedientes = new ExpedienteRepositorio();
    private final DeudaDeLaPersona deudas = new DeudaDeLaPersona(expedientes);
    private final RestriccionesDeCobranza cobranza = new RestriccionesDeCobranza();
    private final Outbox outbox;

    LevantamientoPorPago(Outbox outbox) {
        this.outbox = outbox;
    }

    /** Despues de abonar esa deuda, dentro de su transaccion y con el contexto de sistema. */
    void despuesDeAbonar(DSLContext dsl, UUID deudaId, UUID correlationId, OffsetDateTime ahora) {
        UUID usuarioId = dsl.select(DSL.field("usuario_id", UUID.class))
                .from(DSL.table(DSL.name("garantia", "deuda_participante")))
                .where(DSL.field("id", UUID.class).eq(deudaId))
                .fetchSingle(0, UUID.class);
        // Dos pagos a la vez: sin este candado cada uno veria todavia la deuda del otro y ninguno levantaria.
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "levantar-por-pago:" + usuarioId);
        var vigente = gestion.restriccionVigente(dsl, usuarioId, ahora).orElse(null);
        if (vigente == null || !cobranza.esDeCobranza(dsl, vigente.id())) {
            return;
        }
        var resumen = deudas.de(dsl, usuarioId, vigente.id());
        if (!resumen.viva().isEmpty() || !resumen.castigada().isEmpty() || resumen.sinConfirmar()) {
            return;
        }
        if (!gestion.levantarSinDeuda(dsl, vigente.id(), usuarioId, MOTIVO, ahora)) {
            return;
        }
        UUID expediente = gestion.expedienteDeOrigen(dsl, vigente.id());
        String estado = expedientes.estadoCorriente(dsl, expediente);
        expedientes.registrarTransicion(
                dsl, expediente, estado, estado, "Se levanto la restriccion. " + MOTIVO, null, null, true, ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.restriccion_levantada",
                        "lista_restriccion_interna",
                        vigente.id(),
                        Map.of(
                                "restriccionId",
                                vigente.id().toString(),
                                "usuarioId",
                                usuarioId.toString(),
                                "motivo",
                                MOTIVO,
                                "levantadaPor",
                                "SISTEMA"),
                        correlationId));
    }
}
