package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.PedirSustitucion;
import bo.aportaya.grupos.aplicacion.SustituirAdministrador;
import bo.aportaya.grupos.dominio.DecisionDeIngreso;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.DecisionIngreso;
import bo.aportaya.grupos.web.generado.modelo.EntradaDecisionIngreso;
import bo.aportaya.grupos.web.generado.modelo.EntradaSustitucionAdministrador;
import bo.aportaya.grupos.web.generado.modelo.SolicitudSustitucion;
import bo.aportaya.grupos.web.generado.modelo.SustitucionAdministrador;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Mapea los contratos públicos del expediente humano. */
@Component
public class AdmisionDelGrupo {
    private final CU68AceptarIngreso admision;
    private final PedirSustitucion pedidos;
    private final SustituirAdministrador sustitucion;
    private final HechosDeOtrosServicios afuera;
    private final Consultas consultas;

    public AdmisionDelGrupo(
            CU68AceptarIngreso admision,
            PedirSustitucion pedidos,
            SustituirAdministrador sustitucion,
            HechosDeOtrosServicios afuera,
            Consultas consultas) {
        this.admision = admision;
        this.pedidos = pedidos;
        this.sustitucion = sustitucion;
        this.afuera = afuera;
        this.consultas = consultas;
    }

    /** Deja pedido el cambio de administrador. No cambia nada hasta que otra persona lo apruebe (R-GRP-23). */
    public SolicitudSustitucion pedirSustitucion(
            UUID grupoId, UUID clave, EntradaSustitucionAdministrador cuerpo, ContextoSesion ctx) {
        exigirIdentidadVerificada(cuerpo.getNuevoAdministradorId());
        return salida(pedidos.dejar(
                new SustituirAdministrador.Entrada(
                        grupoId, cuerpo.getNuevoAdministradorId(), clave, cuerpo.getMotivo()),
                ctx));
    }

    public List<SolicitudSustitucion> sustitucionesPendientes(UUID grupoId, ContextoSesion ctx) {
        return pedidos.pendientes(grupoId, ctx).stream()
                .map(AdmisionDelGrupo::salida)
                .toList();
    }

    public SustitucionAdministrador aprobarSustitucion(UUID grupoId, UUID pedidoId, ContextoSesion ctx) {
        exigirIdentidadVerificada(pedidos.entranteDelPedido(grupoId, pedidoId, ctx));
        var s = sustitucion.aprobar(grupoId, pedidoId, ctx);
        var salida = new SustitucionAdministrador();
        salida.setId(s.id());
        salida.setGrupoId(s.grupoId());
        salida.setSalienteParticipanteId(s.salienteParticipanteId());
        salida.setEntranteParticipanteId(s.entranteParticipanteId());
        salida.setMotivo(s.motivo());
        salida.setObligacionesConservadas(s.obligacionesConservadas());
        salida.setOcurridaEn(s.ocurridaEn());
        return salida;
    }

    /**
     * Que el entrante tenga KYC suficiente (D25: ya no hay organizador habilitado) se pregunta ANTES de la transaccion
     * (invariante 6) a quien lo sabe; sin respuesta afirmativa no se sigue (denegar por omision).
     */
    private void exigirIdentidadVerificada(UUID usuarioId) {
        if (!TraspasoAdmisible.NivelDeKyc.suficiente(afuera.nivelDeKyc(usuarioId), "BASICO")) {
            throw new ErrorDeNegocio(
                    CodigoError.de(68, 14), "El nuevo administrador debe tener su identidad verificada.");
        }
    }

    private static SolicitudSustitucion salida(PedidoDeSustitucion p) {
        var salida = new SolicitudSustitucion();
        salida.setId(p.id());
        salida.setGrupoId(p.grupoId());
        salida.setSalienteParticipanteId(p.salienteParticipanteId());
        salida.setEntranteParticipanteId(p.entranteParticipanteId());
        salida.setMotivo(p.motivo());
        salida.setSolicitadaPor(p.solicitadaPor());
        salida.setSolicitadaEn(p.solicitadaEn());
        return salida;
    }

    public DecisionIngreso decidir(
            UUID solicitud, UUID clave, EntradaDecisionIngreso cuerpo, ContextoSesion ctx, boolean resolver) {
        if (cuerpo.getDecision() == EntradaDecisionIngreso.DecisionEnum.ACEPTAR
                && admision.exigeEtapaAlAceptar(solicitud, clave, ctx, resolver)) {
            // Proponer y resolver ACEPTAR llevan a reservar un cupo: la etapa del solicitante se mira antes, afuera de
            // la transaccion (invariante 6), y SOLO despues de autorizar a quien decide (sin eso, la respuesta era un
            // oraculo de la reputacion ajena) y de descartar un reintento con la misma clave. Rechazar no pide nada.
            consultas
                    .solicitanteConCondiciones(solicitud, ctx)
                    .ifPresent(
                            s -> EtapaDelIngreso.exigir(afuera, java.util.Optional.of(s.condiciones()), s.usuarioId()));
        }
        var entrada = new CU68AceptarIngreso.Entrada(
                solicitud,
                clave,
                cuerpo.getDecision().getValue(),
                cuerpo.getMotivo(),
                cuerpo.getRevisionEsperada(),
                cuerpo.getPropuestaId());
        return salida(resolver ? admision.resolver(entrada, ctx) : admision.proponer(entrada, ctx));
    }

    public List<DecisionIngreso> historial(UUID solicitud, ContextoSesion ctx, String ipOrigen) {
        return admision.historial(solicitud, ctx, ipOrigen).stream()
                .map(AdmisionDelGrupo::salida)
                .toList();
    }

    private static DecisionIngreso salida(DecisionDeIngreso decision) {
        var salida = new DecisionIngreso();
        salida.setId(decision.id());
        salida.setSolicitudId(decision.solicitudId());
        salida.setFase(decision.fase());
        salida.setDecision(decision.decision());
        salida.setActorId(decision.actorId());
        salida.setMotivo(decision.motivo());
        salida.setPropuestaId(decision.propuestaId());
        salida.setParticipanteId(decision.participanteId());
        salida.setRevision(decision.revision());
        salida.setEvidenciaAlgoritmo(decision.evidenciaAlgoritmo());
        salida.setVersionMotor(decision.versionMotor());
        salida.setRecomendacionAlgoritmo(
                decision.recomendacionAlgoritmo() == null
                        ? null
                        : DecisionIngreso.RecomendacionAlgoritmoEnum.fromValue(decision.recomendacionAlgoritmo()));
        salida.setApartamiento(decision.apartamiento());
        salida.setOcurridaEn(decision.ocurridaEn());
        salida.setCorrelacionId(decision.correlacionId());
        return salida;
    }
}
