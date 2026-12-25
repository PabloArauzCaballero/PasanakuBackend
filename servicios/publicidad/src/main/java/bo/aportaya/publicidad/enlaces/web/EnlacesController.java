package bo.aportaya.publicidad.enlaces.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.enlaces.aplicacion.AbrirEnlace;
import bo.aportaya.publicidad.enlaces.aplicacion.CU185AdministrarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces;
import bo.aportaya.publicidad.web.generado.EnlacesApi;
import bo.aportaya.publicidad.web.generado.modelo.Enlace;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDatosDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDecisionDeDestino;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDestinoDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEnlace;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEstadoDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeEnlaces;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeHistorialDeEnlace;
import bo.aportaya.publicidad.web.generado.modelo.SituacionDeEnlace;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Las rutas de {@code /enlaces} (CU-185): traducen y delegan. */
@RestController
public class EnlacesController implements EnlacesApi {

    private final CU185AdministrarEnlaces cu185;
    private final ConsultarEnlaces consultas;
    private final AbrirEnlace abrir;
    private final ConfiguracionDeEnlaces configuracion;
    private final SesionDeLaPeticion sesion;

    public EnlacesController(
            CU185AdministrarEnlaces cu185,
            ConsultarEnlaces consultas,
            AbrirEnlace abrir,
            ConfiguracionDeEnlaces configuracion,
            SesionDeLaPeticion sesion) {
        this.cu185 = cu185;
        this.consultas = consultas;
        this.abrir = abrir;
        this.configuracion = configuracion;
        this.sesion = sesion;
    }

    /**
     * 302 y {@code no-store}, nunca 301: un navegador que se guarda la redireccion seguiria yendo al destino viejo
     * despues de corregirlo (RFC 9110 §15.4, RFC 9111). {@code no-referrer}: el destino no se entera del codigo.
     */
    @Override
    @Publico("CU-185: quien toca el enlace o escanea el QR no tiene sesion; solo redirige a un destino aprobado")
    public ResponseEntity<Void> abrirEnlace(String codigo) {
        String destino = abrir.destinoDe(codigo, new bo.aportaya.plataforma.dominio.Traza(Traza.actual()))
                .orElseThrow(EnlaceNoDisponible::new);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(destino))
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .header("X-Robots-Tag", "noindex")
                .header(HttpHeaders.CONTENT_LENGTH, "0")
                .build();
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<PaginaDeEnlaces> listarEnlaces(
            SituacionDeEnlace situacion,
            Boolean porAprobar,
            Integer limite,
            OffsetDateTime despuesDeFecha,
            UUID despuesDeId) {
        var ctx = sesion.actual();
        var pagina = consultas.listar(
                situacion == null ? null : situacion.getValue(),
                Boolean.TRUE.equals(porAprobar),
                limite,
                despuesDeFecha,
                despuesDeId,
                ctx);
        return ResponseEntity.ok(MapeoDeEnlaces.pagina(pagina, configuracion, consultas.ahora(), ctx.usuarioId()));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<Enlace> verEnlace(UUID enlaceId) {
        return ResponseEntity.ok(contrato(consultas.uno(enlaceId, sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<PaginaDeHistorialDeEnlace> verHistorialDeEnlace(
            UUID enlaceId, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        return ResponseEntity.ok(MapeoDeEnlaces.historial(
                consultas.historial(enlaceId, limite, despuesDeFecha, despuesDeId, sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<Enlace> crearEnlace(UUID idempotencyKey, EntradaEnlace e) {
        Traza.marcarCasoDeUso("CU-185", "crear");
        var creado = cu185.crear(e.getNombre(), e.getDestino(), e.getVenceEn(), e.getMotivo(), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(contrato(creado));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<Enlace> editarEnlace(UUID enlaceId, UUID idempotencyKey, EntradaDatosDeEnlace e) {
        Traza.marcarCasoDeUso("CU-185", enlaceId.toString());
        return ResponseEntity.ok(
                contrato(cu185.editar(enlaceId, e.getNombre(), e.getVenceEn(), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<Enlace> proponerDestinoDeEnlace(
            UUID enlaceId, UUID idempotencyKey, EntradaDestinoDeEnlace e) {
        Traza.marcarCasoDeUso("CU-185", enlaceId.toString());
        return ResponseEntity.ok(contrato(
                cu185.proponerDestino(enlaceId, e.getDestino(), e.getMotivo(), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_APROBAR")
    public ResponseEntity<Enlace> decidirDestinoDeEnlace(
            UUID enlaceId, UUID propuestaId, UUID idempotencyKey, EntradaDecisionDeDestino e) {
        Traza.marcarCasoDeUso("CU-185", propuestaId.toString());
        boolean aprueba = e.getDecision() == EntradaDecisionDeDestino.DecisionEnum.APROBAR;
        return ResponseEntity.ok(
                contrato(cu185.decidir(enlaceId, propuestaId, aprueba, e.getMotivo(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<Enlace> cambiarEstadoDeEnlace(UUID enlaceId, UUID idempotencyKey, EntradaEstadoDeEnlace e) {
        Traza.marcarCasoDeUso("CU-185", enlaceId.toString());
        boolean pausar = e.getEstado() == EntradaEstadoDeEnlace.EstadoEnum.PAUSADO;
        return ResponseEntity.ok(
                contrato(cu185.cambiarEstado(enlaceId, pausar, e.getMotivo(), e.getVersion(), sesion.actual())));
    }

    private Enlace contrato(bo.aportaya.publicidad.enlaces.dominio.Enlace enlace) {
        return MapeoDeEnlaces.enlace(
                enlace, configuracion, consultas.ahora(), sesion.actual().usuarioId());
    }
}
