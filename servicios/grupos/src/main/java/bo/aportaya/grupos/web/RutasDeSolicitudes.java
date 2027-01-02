package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.CalendarioDeAportes;
import bo.aportaya.grupos.web.generado.modelo.EntradaDecisionDeIngreso;
import bo.aportaya.grupos.web.generado.modelo.Participacion;
import bo.aportaya.grupos.web.generado.modelo.SalidaDecisionDeIngreso;
import bo.aportaya.grupos.web.generado.modelo.SolicitudDeAdmision;
import bo.aportaya.grupos.web.generado.modelo.SolicitudDeIngreso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;

/** CU-68, camino directo del organizador: la cola de solicitudes pendientes y su decision, y mis participaciones. */
abstract class RutasDeSolicitudes extends RutasDeAdmision {
    private final CU68AceptarIngreso cu68Decision;
    private final Consultas consultas;
    private final HechosDeOtrosServicios afuera;
    private final SesionDeLaPeticion sesion;

    /** Interruptor de produccion; por campo para no ensanchar la cadena de constructores de los controladores. */
    @Value("${aportaya.grupos.admision.humana-obligatoria}")
    private boolean admisionHumanaObligatoria;

    protected RutasDeSolicitudes(
            AdmisionDelGrupo admision,
            SesionDeLaPeticion sesion,
            CU68AceptarIngreso cu68Decision,
            Consultas consultas,
            HechosDeOtrosServicios afuera) {
        super(admision, sesion);
        this.cu68Decision = cu68Decision;
        this.consultas = consultas;
        this.afuera = afuera;
        this.sesion = sesion;
    }

    /**
     * H8.S1.M1: el hecho que `aportes` pide para generar las obligaciones de un periodo. Lo dispara quien opera
     * la plataforma y su token viaja en la llamada entre servicios, asi que el permiso es el suyo; un
     * participante no lo ve aunque sea titular de un cupo, porque enumera a todos los titulares.
     */
    @Override
    @Permiso("OBLIGACIONES_GENERAR")
    public ResponseEntity<CalendarioDeAportes> consultarCalendarioDeAportes(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", periodoId.toString());
        var calendario = consultas
                .calendarioDeAportes(periodoId, sesion.actual())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 8), "Ese periodo no existe."));
        return ResponseEntity.ok(MapeoDeCalendario.aContrato(calendario));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<java.util.List<Participacion>> listarMisParticipaciones() {
        Traza.marcarCasoDeUso("CU-68", sesion.actual().usuarioId().toString());
        var lista = consultas.participacionesDe(sesion.actual()).stream()
                .map(p -> {
                    var o = new Participacion();
                    o.setGrupoId(p.grupoId());
                    o.setParticipanteId(p.participanteId());
                    o.setEstado(p.estado());
                    o.setNombreDelGrupo(p.nombreDelGrupo());
                    o.setMontoAporte(p.montoAporte());
                    o.setMoneda(p.moneda());
                    o.setEsOrganizador(p.esOrganizador());
                    return o;
                })
                .toList();
        return ResponseEntity.ok(lista);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    @PermisoAlternativo({"PARTICIPANTE"})
    public ResponseEntity<java.util.List<SolicitudDeIngreso>> listarSolicitudesDeIngreso(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-68", grupoId.toString());
        var lista = cu68Decision.pendientes(grupoId, sesion.actual(), OrigenDeLaPeticion.ip()).stream()
                .map(s -> {
                    var o = new SolicitudDeIngreso();
                    o.setSolicitudId(s.id());
                    o.setUsuarioId(s.usuarioId());
                    o.setCuposSolicitados(s.cuposSolicitados());
                    o.setMensaje(s.mensaje());
                    o.setPuntaje(s.puntaje() == null ? null : s.puntaje().toPlainString());
                    o.setEstado(SolicitudDeIngreso.EstadoEnum.fromValue(s.estado()));
                    o.setFechaSolicitud(s.fecha());
                    o.setNombreVisible(s.nombreVisible());
                    o.setPorEnlace(s.porEnlace());
                    o.setLoResuelveElEquipo(admisionHumanaObligatoria);
                    o.setPropuestaDelOrganizador(s.propuesta());
                    o.setPropuestaEsTuya(s.propuestaPropia());
                    return o;
                })
                .toList();
        return ResponseEntity.ok(lista);
    }

    /** H4.B.M1: la bandeja de «Admisiones» del backoffice, para quien puede VER solicitudes de ingreso. */
    @Override
    @Permiso("SOLICITUD_INGRESO_VER")
    public ResponseEntity<java.util.List<SolicitudDeAdmision>> listarBandejaDeAdmisiones(
            String estado, Integer limite) {
        Traza.marcarCasoDeUso("CU-68", "bandeja");
        var lista = cu68Decision.bandeja(estado, limite, sesion.actual(), OrigenDeLaPeticion.ip()).stream()
                .map(RutasDeSolicitudes::aAdmision)
                .toList();
        return ResponseEntity.ok(lista);
    }

    /** D7: las solicitudes sin respuesta del organizador a las 48 h, escaladas al backoffice. Mismo permiso de lectura. */
    @Override
    @Permiso("SOLICITUD_INGRESO_VER")
    public ResponseEntity<java.util.List<SolicitudDeAdmision>> listarSolicitudesEscaladas(Integer limite) {
        Traza.marcarCasoDeUso("CU-68", "escaladas");
        var lista = cu68Decision.escaladas(limite, sesion.actual(), OrigenDeLaPeticion.ip()).stream()
                .map(RutasDeSolicitudes::aAdmision)
                .toList();
        return ResponseEntity.ok(lista);
    }

    private static SolicitudDeAdmision aAdmision(CU68AceptarIngreso.FilaDeBandeja s) {
        var o = new SolicitudDeAdmision();
        o.setSolicitudId(s.id());
        o.setUsuarioId(s.usuarioId());
        // `grupos` no lee `identidad`: sin nombre visible, el id corto identifica a la persona.
        o.setPostulante(
                s.nombreVisible() == null || s.nombreVisible().isBlank()
                        ? "Usuario " + s.usuarioId().toString().substring(0, 8)
                        : s.nombreVisible());
        o.setGrupoId(s.grupoId());
        o.setGrupoCodigo(s.grupoCodigo());
        o.setCuposSolicitados(s.cuposSolicitados());
        o.setMensaje(s.mensaje());
        o.setPuntaje(s.puntaje() == null ? null : s.puntaje().toPlainString());
        o.setPorEnlace(s.porEnlace());
        o.setEstado(SolicitudDeAdmision.EstadoEnum.fromValue(s.estado()));
        o.setFechaSolicitud(s.fecha());
        o.setEscaladaEn(s.escaladaEn());
        return o;
    }

    /**
     * Dos poblaciones: el organizador del grupo ({@code GRUPO_ADMINISTRAR}) y backoffice ({@code SOLICITUD_INGRESO_RESOLVER}),
     * que sin propuesta del organizador no tiene expediente que resolver. El caso de uso vuelve a decidir sobre el
     * RECURSO: un organizador de otro grupo o el propio solicitante siguen recibiendo la negativa.
     */
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    @PermisoAlternativo({"SOLICITUD_INGRESO_RESOLVER", "PARTICIPANTE"})
    public ResponseEntity<SalidaDecisionDeIngreso> decidirSolicitudDeIngreso(
            UUID solicitudId, UUID idempotencyKey, EntradaDecisionDeIngreso cuerpo) {
        Traza.marcarCasoDeUso("CU-68", solicitudId.toString());
        if (admisionHumanaObligatoria) {
            // Interruptor aportaya.grupos.admision.humana-obligatoria: el organizador decidiendo solo saltea a
            // backoffice. Su decision es una PROPUESTA (proponerAdmision) que resuelve backoffice (resolverAdmision).
            throw new ErrorDeNegocio(
                    CodigoError.de(68, 15),
                    "Este grupo exige admision humana: tu decision es una propuesta (proponerAdmision) y la resuelve backoffice.");
        }
        var ctx = sesion.actual();
        // Primero se comprueba que quien decide es el organizador (o backoffice) de esa solicitud: sin eso la etapa
        // del solicitante no se pregunta (seria un oraculo de la reputacion ajena). Se pregunta afuera, ANTES de abrir
        // la transaccion de decidir (invariante 6).
        cu68Decision.solicitante(solicitudId, ctx);
        // Entre que pidio y que lo aceptan el puntaje pudo bajar: la etapa se mira al aceptar (2026-10-30). Una
        // solicitud ya resuelta no: repetir la decision devuelve la de antes (regla 96.3.3). La etapa es de OTRA
        // persona:
        // se lee con la identidad de servicio de grupos, nunca su puntaje exacto (regla 90.2.8). Lo que queda como
        // reputacion al ingresar es el piso de esa etapa; rechazar, o repetir, no pregunta nada.
        var reputacion = cuerpo.getDecision() == EntradaDecisionDeIngreso.DecisionEnum.ACEPTAR
                ? consultas
                        .solicitanteConCondiciones(solicitudId, ctx)
                        .filter(Consultas.Solicitante::pendiente)
                        .flatMap(s ->
                                EtapaDelIngreso.exigir(afuera, java.util.Optional.of(s.condiciones()), s.usuarioId()))
                        .map(bo.aportaya.grupos.dominio.Etapas.DeLaPersona::puntaje)
                        .orElse(java.math.BigDecimal.ZERO)
                : java.math.BigDecimal.ZERO;
        var r = cu68Decision.decidir(
                solicitudId,
                cuerpo.getDecision() == EntradaDecisionDeIngreso.DecisionEnum.ACEPTAR,
                cuerpo.getMotivo(),
                reputacion,
                ctx);
        var salida = new SalidaDecisionDeIngreso();
        salida.setSolicitudId(r.solicitudId());
        salida.setEstado(SalidaDecisionDeIngreso.EstadoEnum.fromValue(r.estado()));
        salida.setParticipanteId(r.participanteId());
        salida.setCupoId(r.cupoId());
        return ResponseEntity.ok(salida);
    }
}
