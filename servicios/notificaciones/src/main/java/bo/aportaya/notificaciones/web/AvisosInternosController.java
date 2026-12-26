package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores;
import bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria;
import bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores;
import bo.aportaya.notificaciones.aplicacion.RevisarPlantillas;
import bo.aportaya.notificaciones.aplicacion.VigilarAlarmas;
import bo.aportaya.notificaciones.web.generado.modelo.AvisoInterno;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaAvisoInterno;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeAvisosInternos;
import bo.aportaya.notificaciones.web.generado.modelo.SalidaMarcarTodosLeidos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-80 · La campana del backoffice y la señal del evaluador de alarmas. Traduce y delega.
 *
 * <p>La campana la abren quienes auditan y quienes atienden tickets (condicion 306): cada uno ve solo lo dirigido a su
 * persona o a un codigo de su token, nunca lo de otro.
 *
 * <p>Clase abstracta por lo mismo que {@link PlantillasYProveedoresController}: todas las rutas están en una sola interfaz.
 */
abstract class AvisosInternosController extends PlantillasYProveedoresController {

    private final GestionarAvisosInternos avisosInternos;
    private final VigilarAlarmas alarmas;
    private final SesionDeLaPeticion sesion;

    protected AvisosInternosController(
            GestionarAvisosInternos avisosInternos,
            VigilarAlarmas alarmas,
            RevisarPlantillas revision,
            ConsultarEstadoDeLaMensajeria estado,
            DarDeAltaProveedorDeMensajeria alta,
            ConsultarOperacionDeProveedores operacion,
            GobernarProveedores gobierno,
            SesionDeLaPeticion sesion) {
        super(revision, estado, alta, operacion, gobierno, sesion);
        this.avisosInternos = avisosInternos;
        this.alarmas = alarmas;
        this.sesion = sesion;
    }

    @Override
    @Permiso("ALARMA_EMITIR")
    public ResponseEntity<Void> registrarSenalDeAlarmas() {
        Traza.marcarCasoDeUso("CU-80", "senal-de-alarmas");
        alarmas.recibirSenal(sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA", "TICKET_ATENDER"})
    public ResponseEntity<PaginaDeAvisosInternos> consultarAvisosInternos(Boolean soloNoLeidos, Integer limite) {
        Traza.marcarCasoDeUso("CU-80", "avisos-internos");
        var contexto = sesion.actual();
        int lim = limite != null ? limite : 20;
        var pagina = avisosInternos.consultar(
                contexto.usuarioId(), roles(contexto), Boolean.TRUE.equals(soloNoLeidos), lim, contexto);
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    @PermisoAlternativo({"ALARMA_EMITIR"})
    public ResponseEntity<AvisoInterno> emitirAvisoInterno(EntradaAvisoInterno entrada, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-80", "emitir-aviso-interno");
        var ctx = sesion.actual();
        AlertasDelEvaluador.exigir(entrada, roles(ctx));
        var creado = avisosInternos.emitir(entrada, idempotencyKey, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA", "TICKET_ATENDER"})
    public ResponseEntity<AvisoInterno> marcarAvisoLeido(UUID id) {
        Traza.marcarCasoDeUso("CU-80", "marcar-aviso-leido");
        var contexto = sesion.actual();
        return avisosInternos
                .marcarLeido(id, roles(contexto), contexto)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"ADMIN_PLATAFORMA", "TICKET_ATENDER"})
    public ResponseEntity<SalidaMarcarTodosLeidos> marcarTodosAvisosLeidos() {
        Traza.marcarCasoDeUso("CU-80", "marcar-todos-avisos-leidos");
        var contexto = sesion.actual();
        return ResponseEntity.ok(avisosInternos.marcarTodosLeidos(contexto.usuarioId(), roles(contexto), contexto));
    }

    /** Los codigos del token a los que se le puede dirigir un aviso: sus permisos y su rol. Nunca salen del pedido. */
    private Set<String> roles(ContextoSesion contexto) {
        Set<String> roles = new HashSet<>(sesion.permisos());
        if (contexto.rol() != null) {
            roles.add(contexto.rol());
        }
        return roles;
    }
}
