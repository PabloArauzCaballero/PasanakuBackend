package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.LecturaPorTramos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.AnuncioNoEncontrado;
import bo.aportaya.publicidad.aplicacion.CU183GestionarAnuncio;
import bo.aportaya.publicidad.aplicacion.ImagenesDeAnuncio;
import bo.aportaya.publicidad.aplicacion.MostrarAnuncioEnLaApp;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.web.generado.AnunciosApi;
import bo.aportaya.publicidad.web.generado.modelo.AnuncioCompleto;
import bo.aportaya.publicidad.web.generado.modelo.AnuncioParaMostrar;
import bo.aportaya.publicidad.web.generado.modelo.EntradaAnuncioCompleto;
import bo.aportaya.publicidad.web.generado.modelo.ImagenDeAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeImagenes;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeLugares;
import bo.aportaya.publicidad.web.generado.modelo.ListaDePublicosDeAnuncio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeAnuncios;
import java.io.IOException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * {@code /anuncios} (ADR-087): la herramienta de quien arma anuncios (CU-183) y lo que ve la app (CU-113). Traduce y
 * delega. Quien no es de backoffice opera solo lo suyo ({@link PropiedadDeAnunciante}).
 */
@RestController
public class AnunciosController implements AnunciosApi {

    private static final int PAGINA = 25;
    private static final Duration LA_IMAGEN_NO_CAMBIA = Duration.ofHours(1);

    private final CU183GestionarAnuncio gestion;
    private final ImagenesDeAnuncio imagenes;
    private final MostrarAnuncioEnLaApp app;
    private final PropiedadDeAnunciante propiedad;
    private final SesionDeLaPeticion sesion;

    public AnunciosController(
            CU183GestionarAnuncio gestion,
            ImagenesDeAnuncio imagenes,
            MostrarAnuncioEnLaApp app,
            PropiedadDeAnunciante propiedad,
            SesionDeLaPeticion sesion) {
        this.gestion = gestion;
        this.imagenes = imagenes;
        this.app = app;
        this.propiedad = propiedad;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<ListaDeLugares> listarLugaresDeAnuncio() {
        Traza.marcarCasoDeUso("CU-183", "lugares");
        return ResponseEntity.ok(new ListaDeLugares()
                .items(gestion.lugares(sesion.actual()).stream()
                        .map(MapeoDeAnuncios::lugar)
                        .toList()));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<ListaDePublicosDeAnuncio> listarPublicosDeAnuncio() {
        Traza.marcarCasoDeUso("CU-183", "publicos");
        return ResponseEntity.ok(new ListaDePublicosDeAnuncio()
                .items(gestion.publicosConTamano(sesion.actual()).stream()
                        .map(MapeoDeAnuncios::publico)
                        .toList()));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<ListaDeImagenes> listarImagenesDeAnuncio(UUID anuncianteId, Integer limite) {
        Traza.marcarCasoDeUso("CU-183", "imagenes");
        propiedad.exigirAnunciante(anuncianteId, sesion.actual(), sesion.permisos());
        return ResponseEntity.ok(new ListaDeImagenes()
                .items(imagenes.listar(anuncianteId, limite, sesion.actual()).stream()
                        .map(MapeoDeAnuncios::imagen)
                        .toList()));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<ImagenDeAnuncio> subirImagenDeAnuncio(
            UUID idempotencyKey, UUID anuncianteId, String titulo, MultipartFile archivo, String texto) {
        Traza.marcarCasoDeUso("CU-183", "subir-imagen");
        propiedad.exigirAnunciante(anuncianteId, sesion.actual(), sesion.permisos());
        var subida = imagenes.subir(
                new ImagenesDeAnuncio.Subida(
                        anuncianteId, titulo, texto, new ArchivoPorLeer(archivo.getSize(), () -> bytes(archivo))),
                idempotencyKey,
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeAnuncios.imagen(subida));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({
        "PUBLICIDAD_ANUNCIANTES",
        "PUBLICIDAD_ADMINISTRAR",
        "PUBLICIDAD_MODERAR",
        "PUBLICIDAD_APROBAR_CAMPANA"
    })
    public ResponseEntity<Resource> verImagenDeAnuncio(UUID piezaId) {
        Traza.marcarCasoDeUso("CU-183", "ver-imagen");
        if (!puedeRevisar()) {
            propiedad.exigirPieza(piezaId, sesion.actual(), sesion.permisos());
        }
        return imagen(imagenes.contenidoDeLaPieza(piezaId, sesion.actual()));
    }

    @Override
    @Permiso("PUBLICIDAD_APROBAR_CAMPANA")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<PaginaDeAnuncios> listarAnuncios(Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-183", "listar");
        int tope = limite == null ? PAGINA : limite;
        // Una de mas: asi se sabe si hay otra pagina sin contar toda la tabla.
        var filas = gestion.listar(antesDe, antesDeId, tope + 1, sesion.actual());
        var pagina = filas.subList(0, Math.min(tope, filas.size()));
        var salida = new PaginaDeAnuncios()
                .items(pagina.stream().map(MapeoDeAnuncios::anuncio).toList());
        if (filas.size() > tope) {
            var ultima = pagina.get(pagina.size() - 1);
            salida.proximoAntesDe(ultima.fechaInicio()).proximoAntesDeId(ultima.campanaId());
        }
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<AnuncioCompleto> crearAnuncio(UUID idempotencyKey, EntradaAnuncioCompleto e) {
        Traza.marcarCasoDeUso("CU-183", "crear");
        propiedad.exigirCuenta(e.getCuentaPublicitariaId(), sesion.actual(), sesion.permisos());
        var creado = gestion.crear(MapeoDeAnuncios.nuevo(e), idempotencyKey, sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeAnuncios.anuncio(creado));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR", "PUBLICIDAD_APROBAR_CAMPANA"})
    public ResponseEntity<AnuncioCompleto> verAnuncio(UUID campanaId) {
        Traza.marcarCasoDeUso("CU-183", campanaId.toString());
        if (!puedeRevisar()) {
            propiedad.exigirCampana(campanaId, sesion.actual(), sesion.permisos());
        }
        return ResponseEntity.ok(MapeoDeAnuncios.anuncio(gestion.ver(campanaId, sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<AnuncioCompleto> pausarAnuncio(UUID campanaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-183", campanaId.toString());
        propiedad.exigirCampana(campanaId, sesion.actual(), sesion.permisos());
        return ResponseEntity.ok(MapeoDeAnuncios.anuncio(gestion.pausar(campanaId, laPlataforma(), sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<AnuncioCompleto> reanudarAnuncio(UUID campanaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-183", campanaId.toString());
        propiedad.exigirCampana(campanaId, sesion.actual(), sesion.permisos());
        return ResponseEntity.ok(MapeoDeAnuncios.anuncio(gestion.reanudar(campanaId, laPlataforma(), sesion.actual())));
    }

    // ------------------------------------------------------------------ la app --

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<AnuncioParaMostrar> mostrarAnuncio(String lugar, UUID idempotencyKey, String plataforma) {
        Traza.marcarCasoDeUso("CU-113", lugar);
        var donde =
                LugarDeAnuncio.de(lugar).orElseThrow(() -> new AnuncioNoEncontrado("Ese lugar no muestra anuncios."));
        return app.mostrar(donde, plataforma, idempotencyKey, sesion.actual())
                .map(m -> ResponseEntity.ok(MapeoDeAnuncios.paraMostrar(m)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Resource> verImagenDeLaVista(UUID impresionId) {
        Traza.marcarCasoDeUso("CU-113", impresionId.toString());
        return imagen(app.imagen(impresionId, sesion.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> tocarAnuncio(UUID impresionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-113", impresionId.toString());
        app.tocar(impresionId, sesion.actual());
        return ResponseEntity.noContent().build();
    }

    /** Quien revisa imagenes o aprueba campanas mira las de cualquiera: es su trabajo. */
    private boolean laPlataforma() {
        return PropiedadDeAnunciante.esBackoffice(sesion.permisos());
    }

    private boolean puedeRevisar() {
        var permisos = sesion.permisos();
        return permisos.contains("PUBLICIDAD_MODERAR") || permisos.contains("PUBLICIDAD_APROBAR_CAMPANA");
    }

    private static ResponseEntity<Resource> imagen(ImagenesDeAnuncio.Contenido contenido) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contenido.tipoMime()))
                .cacheControl(CacheControl.maxAge(LA_IMAGEN_NO_CAMBIA).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(contenido.abierto().bytes())
                .body(new InputStreamResource(contenido.abierto().datos()));
    }

    private static byte[] bytes(MultipartFile archivo) {
        try {
            return LecturaPorTramos.todo(archivo.getInputStream(), archivo.getSize());
        } catch (IOException cortado) {
            throw new ErrorDeNegocio(CodigoError.de(183, 1), "El archivo no llego completo. Volve a subirlo.");
        }
    }
}
