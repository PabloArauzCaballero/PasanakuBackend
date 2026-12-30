package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.aplicacion.CU181PermitirAvisosComerciales;
import bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.identidad.dominio.TextoDePermisoDeAvisos;
import bo.aportaya.identidad.web.generado.modelo.EntradaPermisoDeAvisos;
import bo.aportaya.identidad.web.generado.modelo.PermisoComprobado;
import bo.aportaya.identidad.web.generado.modelo.PermisoDeAvisos;
import bo.aportaya.identidad.web.generado.modelo.PermisosDeAvisosVigentes;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-181 · el permiso propio de avisos comerciales. El dueno sale de la sesion; la unica ruta que
 * recibe personas es la consulta de {@code notificaciones}, cerrada a su cuenta de servicio. */
abstract class RutasDePermisoDeAvisos extends RutasDeTutoriales {

    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;
    private CU181PermitirAvisosComerciales avisos;

    protected RutasDePermisoDeAvisos(
            ConsultarContactoEnGrupo contactos,
            SesionDeLaPeticion sesion,
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            CU134ExportarPadron padron,
            HttpServletRequest peticion) {
        super(contactos, sesion, consulta, medidas, liberacion, textos, apelaciones, padron, peticion);
        this.sesion = sesion;
        this.peticion = peticion;
    }

    /** Por setter, como las demas piezas de la cadena. */
    @Autowired
    void conPermisoDeAvisos(CU181PermitirAvisosComerciales avisos) {
        this.avisos = avisos;
    }

    private ComprobarPermisoVigente comprobacion;

    @Autowired
    void conComprobacionDePermisos(ComprobarPermisoVigente comprobacion) {
        this.comprobacion = comprobacion;
    }

    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<PermisoComprobado> comprobarPermisoVigente(UUID usuario, List<String> alguno) {
        Traza.marcarCasoDeUso("CU-98", "comprobar-permiso-vigente");
        return ResponseEntity.ok(new PermisoComprobado(comprobacion.alguno(usuario, alguno, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PermisoDeAvisos> verPermisoDeAvisos() {
        return ResponseEntity.ok(salida(avisos.ver(sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PermisoDeAvisos> permitirAvisos(UUID idempotencyKey, EntradaPermisoDeAvisos cuerpo) {
        Traza.marcarCasoDeUso("CU-181", "permitir-avisos");
        return ResponseEntity.ok(salida(avisos.permitir(
                cuerpo.getVersionTexto(), OrigenDeLaPeticion.ip(), peticion.getHeader("User-Agent"), sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PermisoDeAvisos> retirarPermisoDeAvisos() {
        Traza.marcarCasoDeUso("CU-181", "retirar-permiso-de-avisos");
        return ResponseEntity.ok(salida(avisos.retirar(sesion.actual())));
    }

    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<PermisosDeAvisosVigentes> consultarPermisosDeAvisos(List<UUID> usuarios) {
        Traza.marcarCasoDeUso("CU-181", "consultar-permisos-de-avisos");
        return ResponseEntity.ok(new PermisosDeAvisosVigentes(avisos.vigentes(usuarios, sesion.actual())));
    }

    private static PermisoDeAvisos salida(CU181PermitirAvisosComerciales.Permiso p) {
        var s = new PermisoDeAvisos(
                p.desde().isPresent(), TextoDePermisoDeAvisos.TEXTO, TextoDePermisoDeAvisos.VERSION);
        p.desde().ifPresent(s::setDesde);
        return s;
    }
}
