package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.ConsultarDestinatariosDeAvisos;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.ActividadEnGrupos;
import bo.aportaya.grupos.web.generado.modelo.AliasResuelto;
import bo.aportaya.grupos.web.generado.modelo.PaqueteDelSorteo;
import bo.aportaya.grupos.web.generado.modelo.TitularDelParticipante;
import bo.aportaya.grupos.web.generado.modelo.TitularDelTurno;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

/**
 * Lo que este servicio le contesta a los demas para que ellos tampoco tengan que leer su esquema: no son casos de uso.
 * Salio de {@link GruposController} (limite de 300 lineas) sin cambiar ninguna ruta.
 */
abstract class RutasAOtrosServicios extends RutasDelGrupo {

    /** El proceso que atiende lo publico: fijo, para poder leerlo en la bitacora. */
    private static final UUID PROCESO_PUBLICO = UUID.fromString("00000000-0000-0000-0000-0000000000f1");

    private final SesionDeLaPeticion sesion;
    private final RespuestasAOtrosServicios respuestas;

    @SuppressWarnings("checkstyle:ParameterNumber")
    protected RutasAOtrosServicios(
            AdmisionDelGrupo admision,
            SesionDeLaPeticion sesion,
            CU68AceptarIngreso cu68Decision,
            InvitacionesWeb enlaces,
            CU69Invitar invitaciones,
            CanjearInvitacion canjes,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            BigDecimal afinidad,
            CU69EnlaceDeGrupo enlacesDeGrupo,
            RespuestasAOtrosServicios respuestas) {
        super(
                admision,
                sesion,
                cu68Decision,
                enlaces,
                invitaciones,
                canjes,
                consultas,
                afuera,
                afinidad,
                enlacesDeGrupo);
        this.sesion = sesion;
        this.respuestas = respuestas;
    }

    private ObjectProvider<ConsultarDestinatariosDeAvisos> destinatarios;

    /** Por setter, para no alargar la cadena de constructores. */
    @Autowired
    void conDestinatariosDeAvisos(ObjectProvider<ConsultarDestinatariosDeAvisos> destinatarios) {
        this.destinatarios = destinatarios;
    }

    /** D-16: a quien avisar; solo la identidad de servicio de notificaciones (regla 98.6). */
    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.DestinatariosDeAvisos> consultarDestinatariosDeAvisos(
            UUID grupoId) {
        Traza.marcarCasoDeUso("CU-80", grupoId.toString());
        return destinatarios
                .getObject()
                .de(grupoId, sesion.actual())
                .map(d -> ResponseEntity.ok(MapeoDeDestinatarios.de(d)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** v1, DEPRECADA en el contrato (H1.S1.M5): convive hasta el retiro; la v2 es {@link #resolverAliasPorCuerpo}. */
    @Override
    @SuppressWarnings("deprecation")
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<AliasResuelto> resolverAlias(String alias) {
        // OBSERV-001: la traza lleva el usuario que pregunta, no el nombre de quien se busca.
        Traza.marcarCasoDeUso("CU-12", sesion.actual().usuarioId().toString());
        return respuestas.resolverAlias(alias, sesion.actual());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<AliasResuelto> resolverAliasPorCuerpo(
            bo.aportaya.grupos.web.generado.modelo.EntradaResolverAlias entrada) {
        Traza.marcarCasoDeUso("CU-12", sesion.actual().usuarioId().toString());
        return respuestas.resolverAliasPorCuerpo(entrada.getAlias(), sesion.actual());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.CompaneroIdentificado> identificarCompanero(
            bo.aportaya.grupos.web.generado.modelo.EntradaIdentificarCompanero entrada) {
        Traza.marcarCasoDeUso("CU-12", sesion.actual().usuarioId().toString());
        return respuestas.identificarCompanero(entrada.getAlias(), entrada.getParticipanteId(), sesion.actual());
    }

    @Override
    @Permiso("BILLETERA_VER")
    @PermisoAlternativo({"BILLETERA_VER_TERCEROS"})
    public ResponseEntity<ActividadEnGrupos> consultarActividad(UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-16", usuarioId.toString());
        var ctx = sesion.actual();
        // BOLA (H1.S2.M3): «participa de un grupo activo» es un dato de la persona. El cierre de billetera (CU-16)
        // siempre
        // pregunta por su propio titular; preguntar por otra persona exige el permiso de terceros (D2), y sin el no se
        // contesta (403): si no, cualquier participante sondeaba la actividad de cualquiera.
        if (!usuarioId.equals(ctx.usuarioId()) && !sesion.permisos().contains("BILLETERA_VER_TERCEROS")) {
            throw new AccessDeniedException("La actividad de otra persona exige BILLETERA_VER_TERCEROS");
        }
        return respuestas.consultarActividad(usuarioId, ctx);
    }

    /** S2: solo la identidad de servicio de publicidad pregunta si una persona creo un grupo (regla 98.6). */
    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.CreadorDeGrupo> consultarSiCreoUnGrupo(
            UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-110", usuarioId.toString());
        return respuestas.consultarSiCreoUnGrupo(usuarioId, sesion.actual());
    }

    /** Si quien llama administra ESE grupo: lo que `organizador` pregunta antes de tocar sus tareas (BOLA). */
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.AdministradorDelGrupo> consultarSiAdministroElGrupo(
            UUID grupoId) {
        Traza.marcarCasoDeUso("CU-96", grupoId.toString());
        return respuestas.consultarSiAdministroElGrupo(grupoId, sesion.actual());
    }

    /** EJEC-19d y R-BIL-57: de que usuario es un participante; solo garantia y aportes, con su identidad de servicio (98.6). */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    @PermisoAlternativo("SERVICIO_APORTES")
    public ResponseEntity<TitularDelParticipante> consultarTitularDelParticipante(UUID participanteId) {
        Traza.marcarCasoDeUso("CU-25", participanteId.toString());
        return respuestas.consultarTitularDelParticipante(participanteId, sesion.actual());
    }

    /** CU-21, pago automatico: solo la identidad de servicio de aportes, que de madrugada no tiene la sesion de nadie (98.6). */
    @Override
    @Permiso("SERVICIO_APORTES")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.TitularParaCobro> consultarTitularParaCobro(
            UUID participanteId, UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        return respuestas.consultarTitularParaCobro(participanteId, periodoId, sesion.actual());
    }

    /** Condicion 105: solo la identidad de servicio de nucleo-financiero pregunta quien es de un grupo (regla 98.6). */
    @Override
    @Permiso("SERVICIO_NUCLEO_FINANCIERO")
    public ResponseEntity<bo.aportaya.grupos.web.generado.modelo.PertenenciaAlGrupo> consultarPertenencia(
            UUID grupoId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-14", grupoId.toString());
        return respuestas.consultarPertenencia(grupoId, usuarioId, sesion.actual());
    }

    /** Quien es hoy el dueño de un turno: solo la identidad de servicio de entregas, antes de pagar (regla 98.6). */
    @Override
    @Permiso("SERVICIO_ENTREGAS")
    public ResponseEntity<TitularDelTurno> consultarTitularDelTurno(UUID turnoId) {
        Traza.marcarCasoDeUso("CU-22", turnoId.toString());
        return respuestas.consultarTitularDelTurno(turnoId, sesion.actual());
    }

    /** Deprecada (ADR-059): solo sirve a los sorteos historicos, que conservan su orden. */
    @Override
    @Deprecated(since = "2026-12-02")
    @Publico("CU-61: el paquete del sorteo es publico por diseno; poder recomputarlo desde afuera es su sentido")
    public ResponseEntity<PaqueteDelSorteo> consultarPaqueteDelSorteo(UUID sorteoId) {
        Traza.marcarCasoDeUso("CU-61", sorteoId.toString());
        // Sin sesion: lo atiende el proceso publico, con rol de sistema (lectura de un sorteo).
        var contextoPublico = bo.aportaya.plataforma.dominio.ContextoSesion.deSistema(
                PROCESO_PUBLICO,
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
        return respuestas.consultarPaqueteDelSorteo(sorteoId, contextoPublico);
    }
}
