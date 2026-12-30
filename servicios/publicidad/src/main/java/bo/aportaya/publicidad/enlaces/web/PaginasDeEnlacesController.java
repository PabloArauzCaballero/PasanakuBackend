package bo.aportaya.publicidad.enlaces.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.enlaces.aplicacion.CU186AdministrarPaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDePaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarPaginas;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.dominio.PaginaDeEnlaces;
import bo.aportaya.publicidad.web.generado.PaginasDeEnlacesApi;
import bo.aportaya.publicidad.web.generado.modelo.Aperturas;
import bo.aportaya.publicidad.web.generado.modelo.EntradaBorrador;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDecisionDeVersion;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPagina;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPublicacion;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRestauracion;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePaginas;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeVersiones;
import bo.aportaya.publicidad.web.generado.modelo.PaginaPublicable;
import bo.aportaya.publicidad.web.generado.modelo.PaginaVisible;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Las rutas de {@code /paginas-de-enlaces} (CU-186): traducen y delegan. */
@RestController
public class PaginasDeEnlacesController implements PaginasDeEnlacesApi {

    private final CU186AdministrarPaginas cu186;
    private final ConsultarPaginas consultas;
    private final ConfiguracionDePaginas configuracion;
    private final SesionDeLaPeticion sesion;
    private final ContadorDeAperturas contador;
    private final ConsultarAperturas aperturas;
    private final HttpServletRequest peticion;

    public PaginasDeEnlacesController(
            CU186AdministrarPaginas cu186,
            ConsultarPaginas consultas,
            ConfiguracionDePaginas configuracion,
            SesionDeLaPeticion sesion,
            ContadorDeAperturas contador,
            ConsultarAperturas aperturas,
            HttpServletRequest peticion) {
        this.cu186 = cu186;
        this.consultas = consultas;
        this.configuracion = configuracion;
        this.sesion = sesion;
        this.contador = contador;
        this.aperturas = aperturas;
        this.peticion = peticion;
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<ListaDePaginas> listarPaginasDeEnlaces(
            Boolean porAprobar, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        var pagina =
                consultas.listar(Boolean.TRUE.equals(porAprobar), limite, despuesDeFecha, despuesDeId, sesion.actual());
        return ResponseEntity.ok(MapeoDePaginas.lista(pagina, configuracion));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<PaginaPublicable> verPaginaDeEnlaces(UUID paginaId) {
        return ResponseEntity.ok(contrato(consultas.una(paginaId, sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    @PermisoAlternativo("ENLACES_APROBAR")
    public ResponseEntity<ListaDeVersiones> verVersionesDePagina(
            UUID paginaId, Integer limite, Integer despuesDeNumero) {
        var ctx = sesion.actual();
        return ResponseEntity.ok(
                MapeoDePaginas.versiones(consultas.versiones(paginaId, limite, despuesDeNumero, ctx), ctx.usuarioId()));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<PaginaPublicable> crearPaginaDeEnlaces(UUID idempotencyKey, EntradaPagina e) {
        Traza.marcarCasoDeUso("CU-186", "crear");
        return ResponseEntity.status(HttpStatus.CREATED).body(contrato(cu186.crear(e.getNombre(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<PaginaPublicable> guardarBorradorDePagina(
            UUID paginaId, UUID idempotencyKey, EntradaBorrador e) {
        Traza.marcarCasoDeUso("CU-186", paginaId.toString());
        return ResponseEntity.ok(contrato(cu186.guardar(
                paginaId, e.getNombre(), MapeoDePaginas.bloques(e.getBloques()), e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<PaginaPublicable> publicarPaginaDeEnlaces(
            UUID paginaId, UUID idempotencyKey, EntradaPublicacion e) {
        Traza.marcarCasoDeUso("CU-186", paginaId.toString());
        return ResponseEntity.ok(contrato(cu186.publicar(paginaId, e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_GESTIONAR")
    public ResponseEntity<PaginaPublicable> restaurarVersionDePagina(
            UUID paginaId, UUID versionId, UUID idempotencyKey, EntradaRestauracion e) {
        Traza.marcarCasoDeUso("CU-186", versionId.toString());
        return ResponseEntity.ok(contrato(cu186.restaurar(paginaId, versionId, e.getVersion(), sesion.actual())));
    }

    @Override
    @Permiso("ENLACES_APROBAR")
    public ResponseEntity<PaginaPublicable> decidirVersionDePagina(
            UUID paginaId, UUID versionId, UUID idempotencyKey, EntradaDecisionDeVersion e) {
        Traza.marcarCasoDeUso("CU-186", versionId.toString());
        boolean aprueba = e.getDecision() == EntradaDecisionDeVersion.DecisionEnum.APROBAR;
        return ResponseEntity.ok(contrato(cu186.decidir(paginaId, versionId, aprueba, e.getMotivo(), sesion.actual())));
    }

    @Override
    @Publico("CU-186: la pagina publicada la ve cualquiera; no viajan los destinos ni quien la armo")
    public ResponseEntity<PaginaVisible> verPaginaPublica(String codigo) {
        var vista = consultas.publicada(codigo, traza()).orElseThrow(EnlaceNoDisponible::new);
        contar(vista.paginaId(), Apertura.VISTA);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", "noindex")
                .body(MapeoDePaginas.visible(vista.bloques()));
    }

    /** Igual que un enlace corto: 302 sin cache y sin contar de donde venia. */
    @Override
    @Publico("CU-186: quien toca un boton de la pagina no tiene sesion; solo redirige a un destino publicado")
    public ResponseEntity<Void> abrirBloqueDePagina(String codigo, String bloqueId) {
        // Como texto: un enlace viejo o roto tiene que ver la pagina «no disponible», no un error de formato.
        var abierto = identificador(bloqueId)
                .flatMap(id -> consultas.destinoDeBloque(codigo, id, traza()))
                .orElseThrow(EnlaceNoDisponible::new);
        contar(abierto.paginaId(), Apertura.CLIC);
        String destino = abierto.destino();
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
    public ResponseEntity<Aperturas> verEstadisticasDePagina(UUID paginaId, LocalDate desde, LocalDate hasta) {
        return ResponseEntity.ok(
                MapeoDeAperturas.contrato(aperturas.dePagina(paginaId, desde, hasta, sesion.actual())));
    }

    private static Optional<UUID> identificador(String texto) {
        try {
            return Optional.of(UUID.fromString(texto));
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
    }

    private void contar(UUID paginaId, String tipo) {
        boolean robot = Apertura.pareceRobot(peticion.getMethod(), peticion.getHeader(HttpHeaders.USER_AGENT));
        contador.contar(new Apertura(Apertura.PAGINA, paginaId, tipo, robot), traza());
    }

    private static bo.aportaya.plataforma.dominio.Traza traza() {
        return new bo.aportaya.plataforma.dominio.Traza(Traza.actual());
    }

    private PaginaPublicable contrato(PaginaDeEnlaces pagina) {
        return MapeoDePaginas.pagina(pagina, configuracion, sesion.actual().usuarioId());
    }
}
