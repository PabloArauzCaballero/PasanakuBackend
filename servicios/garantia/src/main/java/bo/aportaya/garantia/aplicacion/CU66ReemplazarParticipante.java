package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.ReglasDelReemplazo;
import bo.aportaya.garantia.dominio.puertos.CandidatosDelGrupo.Candidato;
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
     *
     * @param candidato quien entra, segun {@code grupos}; vacio solo mientras se busca ({@link CU66ProponerReemplazo})
     */
    @Transactional
    public SalidaReemplazo proponer(EntradaReemplazo entrada, Optional<Candidato> candidato, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var expediente = expedientes
                    .bloquear(dsl, entrada.expedienteId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(66, 1), "Ese expediente no existe."));
            ReglasDelReemplazo.exigirAjeno(
                    ctx.usuarioId(),
                    expediente.usuarioId(),
                    candidato.map(Candidato::usuarioId).orElse(null));
            exigirFirme(dsl, expediente, ahora);
            exigirQueSeaDelExpediente(dsl, entrada, expediente);
            candidato.ifPresent(c -> ReglasDelReemplazo.exigirElegible(
                    c, expediente.grupoId(), expediente.participanteId(), expediente.usuarioId()));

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
            Dinero retenida = deudaTotal.menos(entrada.deudaQueAsumeElEntrante());
            String estado = candidato.isEmpty() ? "BUSCANDO" : "PROPUESTO";
            exigirUnoSolo(dsl, expediente.id(), candidato.isPresent(), ctx, ahora);

            UUID reemplazoId = gestion.proponerReemplazo(
                    dsl,
                    expediente.grupoId(),
                    entrada.cupoId(),
                    expediente.id(),
                    expediente.participanteId(),
                    candidato.map(Candidato::participanteId).orElse(null),
                    candidato.map(Candidato::usuarioId).orElse(null),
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
            ReglasDelReemplazo.exigirOtraPersona(ctx.usuarioId(), reemplazo.propuestoPor(), reemplazo.aprobadoPor());
            var expediente = expedienteDe(dsl, reemplazo);
            ReglasDelReemplazo.exigirAjeno(
                    ctx.usuarioId(),
                    expediente.usuarioId(),
                    ReglasDelReemplazo.identificado(reemplazo.titularEntranteId()));
            // De nuevo: despues de aprobarlo pudo ponerse al dia o ganar su apelacion.
            exigirFirme(dsl, expediente, ahora);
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
            ReglasDelReemplazo.exigirOtraPersona(ctx.usuarioId(), reemplazo.propuestoPor());
            ReglasDelReemplazo.exigirAjeno(
                    ctx.usuarioId(),
                    expediente.usuarioId(),
                    ReglasDelReemplazo.identificado(reemplazo.titularEntranteId()));
            exigirFirme(dsl, expediente, ahora);
            if (!gestion.aprobarReemplazo(dsl, reemplazoId, ctx.usuarioId(), ahora)) {
                return false;
            }
            bitacora.anotar(dsl, reemplazoId, "CAMBIO_ESTADO", "CU-66: reemplazo aprobado", ctx, ahora);
            return true;
        });
    }

    /**
     * Descarta un reemplazo en curso: quien lo revisa no esta de acuerdo, o el candidato ya no va. Sin esto, uno mal propuesto
     * no dejaria proponer otro. El motivo queda en la bitacora. {@code false}: ya habia terminado.
     */
    @Transactional
    public boolean descartar(UUID reemplazoId, String motivo, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var reemplazo =
                    gestion.reemplazo(dsl, reemplazoId).orElseThrow(() -> new AdministradorDelGrupo.NoEsDelGrupo(66));
            ReglasDelReemplazo.exigirAjeno(
                    ctx.usuarioId(), expedienteDe(dsl, reemplazo).usuarioId(), reemplazo.titularEntranteId());
            if (!gestion.descartarReemplazo(dsl, reemplazoId)) {
                return false;
            }
            bitacora.anotar(dsl, reemplazoId, "ANULACION", "CU-66: " + motivo.trim(), ctx, ahora);
            return true;
        });
    }

    private void exigirQueSeaDelExpediente(
            DSLContext dsl, EntradaReemplazo entrada, ExpedienteRepositorio.Expediente expediente) {
        if (!gestion.cupoDelExpediente(dsl, expediente.id())
                .filter(entrada.cupoId()::equals)
                .isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 11), "Ese cupo no es el de la persona a la que se quiere reemplazar.");
        }
    }

    /** Con el expediente tomado: uno en curso por expediente. Aparecio un candidato: la busqueda termina ahi. */
    private void exigirUnoSolo(
            DSLContext dsl, UUID expedienteId, boolean conCandidato, ContextoSesion ctx, OffsetDateTime ahora) {
        var otro = gestion.ultimoReemplazo(dsl, expedienteId);
        if (otro.isEmpty()) {
            return;
        }
        if (!conCandidato || !"BUSCANDO".equals(otro.get().estado())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 10),
                    "Ya hay un reemplazo para esta persona. Descartalo antes de proponer otro.");
        }
        gestion.descartarReemplazo(dsl, otro.get().id());
        bitacora.anotar(dsl, otro.get().id(), "CAMBIO_ESTADO", "CU-66: aparecio un candidato", ctx, ahora);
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
