package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.web.generado.modelo.CalendarioDeAportes;
import bo.aportaya.grupos.web.generado.modelo.EntradaDecisionDeIngreso;
import bo.aportaya.grupos.web.generado.modelo.Participacion;
import bo.aportaya.grupos.web.generado.modelo.SalidaDecisionDeIngreso;
import bo.aportaya.grupos.web.generado.modelo.SolicitudDeAdmision;
import bo.aportaya.grupos.web.generado.modelo.SolicitudDeIngreso;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/** CU-68, camino directo del organizador: la cola de solicitudes pendientes y su decision, y mis participaciones. */
abstract class RutasDeSolicitudes extends RutasDeAdmision {
    private final CU68AceptarIngreso cu68Decision;
    private final Consultas consultas;
    private final SesionDeLaPeticion sesion;

    protected RutasDeSolicitudes(
            AdmisionDelGrupo admision,
            SesionDeLaPeticion sesion,
            CU68AceptarIngreso cu68Decision,
            Consultas consultas) {
        super(admision, sesion);
        this.cu68Decision = cu68Decision;
        this.consultas = consultas;
        this.sesion = sesion;
    }

    /**
     * H8.S1.M1: el hecho que `aportes` pide para generar las obligaciones de un periodo. Lo dispara quien opera
     * la plataforma y su token viaja en la llamada entre servicios, asi que el permiso es el suyo; un
     * participante no lo ve aunque sea titular de un cupo, porque enumera a todos los titulares.
     */
    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<CalendarioDeAportes> consultarCalendarioDeAportes(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", periodoId.toString());
        var calendario = consultas
                .calendarioDeAportes(periodoId, sesion.actual())
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(21, 8), "Ese periodo no existe."));
        return ResponseEntity.ok(MapeoDeCalendario.aContrato(calendario));
    }

    @Override
    @Permiso("PARTICIPANTE")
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
     * H2.S1.M8 (supuesto a confirmar con Pablo): nadie decide la admision. Quien llega con una invitacion valida o por el
     * enlace del grupo entra solo (el sistema comprueba KYC, restriccion, etapa, cupos y tope ANTES de consumir el enlace).
     * Responde 410 sin efecto (contrato 3.1.0); la cola y el historial siguen siendo de lectura.
     */
    @Deprecated
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    @PermisoAlternativo({"ADMIN_PLATAFORMA"})
    public ResponseEntity<SalidaDecisionDeIngreso> decidirSolicitudDeIngreso(
            UUID solicitudId,
            UUID idempotencyKey,
            // Repetido a proposito: sin esto un POST sin cuerpo recibiria 415 en vez del 410 del retiro.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaDecisionDeIngreso cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(68, 17),
                "La admision ya no la decide una persona: se entra con el enlace de invitacion y el sistema admite si cumplis los requisitos.");
    }

    /** El caso de uso de la admision, para los caminos que admiten por sistema (canje y enlace del grupo). */
    protected final CU68AceptarIngreso admisiones() {
        return cu68Decision;
    }
}
