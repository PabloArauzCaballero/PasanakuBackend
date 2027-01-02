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
        gestion.bloquearPersona(dsl, usuarioId);
        for (var vigente : gestion.restriccionesVigentes(dsl, usuarioId, ahora)) {
            if (cobranza.esDeCobranza(dsl, vigente.id())) {
                levantarSiNoDebe(dsl, usuarioId, vigente.id(), correlationId, ahora);
            }
        }
    }

    private void levantarSiNoDebe(
            DSLContext dsl, UUID usuarioId, UUID restriccionId, UUID correlationId, OffsetDateTime ahora) {
        var resumen = deudas.de(dsl, usuarioId, restriccionId);
        if (!resumen.viva().isEmpty() || !resumen.castigada().isEmpty() || resumen.sinConfirmar()) {
            return;
        }
        if (!gestion.levantarSinDeuda(dsl, restriccionId, usuarioId, MOTIVO, ahora)) {
            return;
        }
        UUID expediente = gestion.expedienteDeOrigen(dsl, restriccionId);
        String estado = expedientes.estadoCorriente(dsl, expediente);
        expedientes.registrarTransicion(
                dsl, expediente, estado, estado, "Se levanto la restriccion. " + MOTIVO, null, null, true, ahora);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "garantia.restriccion_levantada",
                        "lista_restriccion_interna",
                        restriccionId,
                        Map.of(
                                "restriccionId",
                                restriccionId.toString(),
                                "usuarioId",
                                usuarioId.toString(),
                                "motivo",
                                MOTIVO,
                                "levantadaPor",
                                "SISTEMA"),
                        correlationId));
    }
}
