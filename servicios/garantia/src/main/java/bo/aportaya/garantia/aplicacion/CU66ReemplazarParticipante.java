package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.BitacoraDeGarantia;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-66 · Reemplazar a un participante moroso.
 *
 * <p>Un cupo vacio a mitad del pasanaku es plata que falta cada periodo. Reemplazarlo
 * mantiene el grupo en pie — pero **la deuda del saliente no se le traslada al
 * entrante** salvo que este la asuma expresamente. Nadie entra a un grupo a pagar lo
 * que otro dejo sin decirselo.
 *
 * <p>Lo que el entrante **no** asume queda como deuda del saliente. Si se perdonara,
 * la perdida la absorberian los demas participantes sin enterarse.
 */
@Service
public class CU66ReemplazarParticipante {

    private final Datos datos;
    private final GestionRepositorio gestion;
    private final FondoRepositorio fondos;
    private final DeudaRepositorio deudas;
    private final ExpedienteRepositorio expedientes;
    private final Outbox outbox;
    private final Reloj reloj;
    private final FirmezaDelExpediente firmeza;
    private final BitacoraDeGarantia bitacora;
    private final InterruptorDeReemplazoYDisolucion interruptor;

    public CU66ReemplazarParticipante(
            Datos datos,
            GestionRepositorio gestion,
            FondoRepositorio fondos,
            DeudaRepositorio deudas,
            ExpedienteRepositorio expedientes,
            Outbox outbox,
            Reloj reloj,
            FirmezaDelExpediente firmeza,
            BitacoraDeGarantia bitacora,
            InterruptorDeReemplazoYDisolucion interruptor) {
        this.datos = datos;
        this.gestion = gestion;
        this.fondos = fondos;
        this.deudas = deudas;
        this.expedientes = expedientes;
        this.outbox = outbox;
        this.reloj = reloj;
        this.firmeza = firmeza;
        this.bitacora = bitacora;
        this.interruptor = interruptor;
    }

    /**
     * Quien llama ya fue validado como administrador del grupo del expediente ({@code AdministradorDelGrupo}). El
     * expediente y la deuda son de OTRA persona y la politica de fila se los oculta: se leen como sistema (ADR-093). Con
     * la sesion de quien administra respondia «ese expediente no existe» sobre el de su propio grupo.
     */
    @Transactional
    public SalidaReemplazo proponer(EntradaReemplazo entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(66, 1), "Ese expediente no existe."));
            exigirFirme(dsl, expediente, ahora);

            Dinero deudaTotal = deudas.deudaDe(dsl, expediente.id())
                    .map(DeudaRepositorio.Deuda::saldoActual)
                    .orElse(expediente.montoInvolucrado());

            // AP-CU66-02: el entrante no puede asumir mas de lo que hay. Asumir de mas
            // seria cobrarle una deuda que no existe.
            if (entrada.deudaQueAsumeElEntrante().esMayorQue(deudaTotal)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(66, 2),
                        "El entrante no puede asumir " + entrada.deudaQueAsumeElEntrante() + ": la deuda es de "
                                + deudaTotal + ".");
            }
            // AP-CU66-03: el entrante no es el saliente. Un reemplazo consigo mismo no
            // resuelve nada y borra el rastro del incumplimiento.
            if (entrada.entranteId() != null && entrada.entranteId().equals(expediente.participanteId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(66, 3), "El entrante no puede ser el mismo participante que sale.");
            }

            Dinero retenida = deudaTotal.menos(entrada.deudaQueAsumeElEntrante());
            String estado = entrada.entranteId() == null ? "BUSCANDO" : "PROPUESTO";

            UUID reemplazoId = gestion.proponerReemplazo(
                    dsl,
                    expediente.grupoId(),
                    entrada.cupoId(),
                    expediente.id(),
                    expediente.participanteId(),
                    entrada.entranteId(),
                    entrada.deudaQueAsumeElEntrante(),
                    retenida,
                    entrada.conservaOrdenDeTurno(),
                    estado,
                    ctx.usuarioId(),
                    ahora);
            bitacora.anotar(dsl, reemplazoId, "CREACION", "CU-66: reemplazo propuesto", ctx, ahora);

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.reemplazo_propuesto",
                            "reemplazo_participante",
                            reemplazoId,
                            Map.of(
                                    "grupoId", expediente.grupoId().toString(),
                                    "salienteId", expediente.participanteId().toString(),
                                    "deudaAsumida",
                                            entrada.deudaQueAsumeElEntrante().toString(),
                                    // Lo que el entrante NO asume queda como deuda del
                                    // saliente: perdonarla se la cobraria a los demas.
                                    "deudaRetenidaPorElSaliente", retenida.toString(),
                                    "estado", estado),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaReemplazo(reemplazoId, estado, entrada.deudaQueAsumeElEntrante(), retenida, true);
        });
    }

    /**
     * Ejecuta el reemplazo aprobado. Lo hace alguien que no lo propuso ni lo aprobo. Apagado hasta que {@code grupos}
     * cambie de verdad el titular del cupo: ver {@link InterruptorDeReemplazoYDisolucion}.
     */
    @Transactional
    public SalidaReemplazo ejecutar(UUID reemplazoId, ContextoSesion ctx) {
        interruptor.exigirReemplazo();
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var reemplazo = gestion.reemplazo(dsl, reemplazoId)
                    .filter(r -> "APROBADO".equals(r.estado()))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(66, 4), "Ese reemplazo no estaba aprobado: no se ejecuta."));
            exigirOtraPersona(ctx, reemplazo.propuestoPor(), reemplazo.aprobadoPor());
            // De nuevo: despues de aprobarlo pudo ponerse al dia o ganar su apelacion.
            exigirFirme(dsl, expedienteDe(dsl, reemplazo), ahora);
            if (!gestion.ejecutarReemplazo(dsl, reemplazoId, ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(66, 4), "Ese reemplazo no estaba aprobado: no se ejecuta.");
            }
            bitacora.anotar(dsl, reemplazoId, "CAMBIO_ESTADO", "CU-66: reemplazo ejecutado", ctx, ahora);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.reemplazo_ejecutado",
                            "reemplazo_participante",
                            reemplazoId,
                            Map.of("ejecutadoPor", ctx.usuarioId().toString(), "momento", ahora.toString()),
                            UUID.fromString(ctx.traza().id())));
            return new SalidaReemplazo(reemplazoId, "EJECUTADO", null, null, false);
        });
    }

    /**
     * Aprueba el reemplazo propuesto: una persona de la plataforma que no lo propuso y a la que el expediente no toca.
     * Queda quien y cuando. {@code false}: no estaba propuesto (ya lo aprobaron, o sigue buscando candidato).
     */
    @Transactional
    public boolean aprobar(UUID reemplazoId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var reemplazo =
                    gestion.reemplazo(dsl, reemplazoId).orElseThrow(() -> new AdministradorDelGrupo.NoEsDelGrupo(66));
            if (!"PROPUESTO".equals(reemplazo.estado())) {
                return false;
            }
            var expediente = expedienteDe(dsl, reemplazo);
            exigirOtraPersona(ctx, reemplazo.propuestoPor(), expediente.usuarioId());
            exigirFirme(dsl, expediente, ahora);
            if (!gestion.aprobarReemplazo(dsl, reemplazoId, ctx.usuarioId(), ahora)) {
                return false;
            }
            bitacora.anotar(dsl, reemplazoId, "CAMBIO_ESTADO", "CU-66: reemplazo aprobado", ctx, ahora);
            return true;
        });
    }

    private ExpedienteRepositorio.Expediente expedienteDe(DSLContext dsl, GestionRepositorio.Reemplazo r) {
        return Optional.ofNullable(r.expedienteId())
                .flatMap(id -> expedientes.bloquear(dsl, id))
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(66, 1), "Ese expediente no existe."));
    }

    /** Regla 91.4: con el descargo o la apelacion en curso no se saca a nadie del grupo; si se cerro, tampoco. */
    private void exigirFirme(DSLContext dsl, ExpedienteRepositorio.Expediente expediente, OffsetDateTime ahora) {
        if (!firmeza.de(dsl, expediente, ahora).esFirme()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 7),
                    "El incumplimiento no esta firme: la persona todavia puede defenderse, o el expediente ya se cerro.");
        }
    }

    private static void exigirOtraPersona(ContextoSesion ctx, UUID... anteriores) {
        // Sin saber quien lo propuso (de antes de guardarlo) no se puede asegurar que sea otra persona.
        for (UUID anterior : anteriores) {
            if (anterior == null || anterior.equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        CodigoError.de(66, 8),
                        "Esto lo tiene que hacer otra persona: ni quien intervino antes ni a quien se reemplaza.");
            }
        }
    }

    public record EntradaReemplazo(
            UUID expedienteId,
            UUID cupoId,
            UUID entranteId,
            Dinero deudaQueAsumeElEntrante,
            boolean conservaOrdenDeTurno) {}

    public record SalidaReemplazo(
            UUID reemplazoId,
            String estado,
            Dinero deudaAsumidaPorElEntrante,
            Dinero deudaRetenidaPorElSaliente,
            boolean esNuevo) {}
}
