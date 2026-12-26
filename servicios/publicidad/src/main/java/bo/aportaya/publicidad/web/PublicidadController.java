package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU111CrearCampana;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.ConsultarListadosDePublicidad;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.web.generado.PublicidadApi;
import bo.aportaya.publicidad.web.generado.modelo.EntradaAnunciante;
import bo.aportaya.publicidad.web.generado.modelo.EntradaCampana;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPieza;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRechazo;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRevision;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeAnunciantes;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCampanas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDePiezas;
import bo.aportaya.publicidad.web.generado.modelo.PublicacionDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.SalidaAnunciante;
import bo.aportaya.publicidad.web.generado.modelo.SalidaCampana;
import bo.aportaya.publicidad.web.generado.modelo.SalidaPieza;
import bo.aportaya.publicidad.web.generado.modelo.SalidaRevision;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /publicidad}: traducen y delegan, sin logica.
 *
 * <p>La entrega de un anuncio es la unica operacion del sistema que responde
 * {@code 200} con el cuerpo vacio de contenido —{@code anuncioId} nulo— en vez de
 * fallar: que un espacio no muestre publicidad porque nadie tiene presupuesto es el
 * comportamiento correcto, no un error del cliente.
 */
@RestController
public class PublicidadController extends RutasDeLaEntregaYLaLiquidacion implements PublicidadApi {

    private final CU110AltaDeAnunciante cu110;
    private final CU111CrearCampana cu111;
    private final CU112ModerarPieza cu112;
    private final SesionDeLaPeticion sesion;
    private final PropiedadDeAnunciante propiedad;
    private final ListadosDePublicidadWeb listados;
    private final CatalogoDeAliadosWeb catalogo;

    public PublicidadController(
            CU110AltaDeAnunciante cu110,
            CU111CrearCampana cu111,
            CU112ModerarPieza cu112,
            ConsultarListadosDePublicidad listados,
            CU138ConsultarCatalogoDeAliados catalogo,
            PropiedadDeAnunciante propiedad,
            SesionDeLaPeticion sesion) {
        this.cu110 = cu110;
        this.cu111 = cu111;
        this.cu112 = cu112;
        this.sesion = sesion;
        this.propiedad = propiedad;
        this.listados = new ListadosDePublicidadWeb(listados);
        this.catalogo = new CatalogoDeAliadosWeb(catalogo);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PublicacionDelCatalogo> verPublicacionDeAliado(UUID publicacionId) {
        return ResponseEntity.of(catalogo.una(publicacionId, sesion.actual()));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    @PermisoAlternativo("PUBLICIDAD_ADMINISTRAR")
    public ResponseEntity<PaginaDeAnunciantes> listarAnunciantes(
            List<String> estados, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        return ResponseEntity.ok(listados.anunciantes(estados, limite, despuesDeFecha, despuesDeId, sesion.actual()));
    }

    @Override
    @Permiso("PUBLICIDAD_APROBAR_CAMPANA")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<PaginaDeCampanas> listarCampanas(
            List<String> estados, Boolean sinAutor, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        return ResponseEntity.ok(
                listados.campanas(estados, sinAutor, limite, despuesDeFecha, despuesDeId, sesion.actual()));
    }

    @Override
    @Permiso("PUBLICIDAD_MODERAR")
    public ResponseEntity<PaginaDePiezas> listarPiezasCreativas(
            String estadoModeracion, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        return ResponseEntity.ok(
                listados.piezas(estadoModeracion, limite, despuesDeFecha, despuesDeId, sesion.actual()));
    }

    // ------------------------------------------------------------------ CU-110 --

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<SalidaSocio> postularSocioComercial(UUID idempotencyKey, EntradaSocio cuerpo) {
        // Nunca el documento en la traza: los logs llevan identificadores, no contenidos (regla 90.2.1).
        Traza.marcarCasoDeUso("CU-110", "postulacion-socio");

        UUID id = cu110.postularSocio(MapeoDePublicidad.socio(cuerpo), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MapeoDePublicidad.socio(id, SalidaSocio.EstadoEnum.POSTULADO));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<SalidaSocio> consultarSocioComercial(UUID socioId) {
        Traza.marcarCasoDeUso("CU-110", socioId.toString());
        return MapeoDePublicidad.consultaDeSocio(socioId, cu110.estadoDelSocio(socioId, sesion.actual()));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<SalidaSocio> verificarSocioComercial(UUID socioId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-110", socioId.toString());

        cu110.verificarSocio(socioId, sesion.actual());
        return ResponseEntity.ok(MapeoDePublicidad.socio(socioId, SalidaSocio.EstadoEnum.ACTIVO));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<SalidaAnunciante> darDeAltaAnunciante(UUID idempotencyKey, EntradaAnunciante cuerpo) {
        Traza.marcarCasoDeUso("CU-110", cuerpo.getTipo().getValue());

        var salida = cu110.darDeAlta(MapeoDePublicidad.anunciante(cuerpo), sesion.actual());

        var respuesta = new SalidaAnunciante();
        respuesta.setAnuncianteId(salida.anuncianteId());
        respuesta.setCuentaPublicitariaId(salida.cuentaPublicitariaId());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    // ------------------------------------------------------------------ CU-111 --

    @Override
    @Permiso("PUBLICIDAD_CAMPANA_GESTIONAR")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<SalidaCampana> crearCampana(UUID idempotencyKey, EntradaCampana cuerpo) {
        Traza.marcarCasoDeUso("CU-111", cuerpo.getNombre());
        propiedad.exigirCuenta(cuerpo.getCuentaPublicitariaId(), sesion.actual(), sesion.permisos());

        var salida = cu111.crear(MapeoDePublicidad.campana(cuerpo), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePublicidad.campana(salida));
    }

    @Override
    @Permiso("PUBLICIDAD_APROBAR_CAMPANA")
    public ResponseEntity<SalidaCampana> aprobarCampana(UUID campanaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-111", campanaId.toString());
        return ResponseEntity.ok(MapeoDePublicidad.campana(cu111.aprobar(campanaId, sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_APROBAR_CAMPANA")
    public ResponseEntity<SalidaCampana> rechazarCampana(UUID campanaId, UUID idempotencyKey, EntradaRechazo cuerpo) {
        Traza.marcarCasoDeUso("CU-111", campanaId.toString());

        var salida = cu111.rechazar(campanaId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.ok(MapeoDePublicidad.campana(salida));
    }

    // ------------------------------------------------------------------ CU-112 --

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    @PermisoAlternativo({"PUBLICIDAD_CAMPANA_GESTIONAR", "PUBLICIDAD_ADMINISTRAR"})
    public ResponseEntity<SalidaPieza> subirPiezaCreativa(UUID idempotencyKey, EntradaPieza cuerpo) {
        Traza.marcarCasoDeUso("CU-112", cuerpo.getTitulo());
        propiedad.exigirAnunciante(cuerpo.getAnuncianteId(), sesion.actual(), sesion.permisos());

        UUID id = cu112.subir(MapeoDePublicidad.pieza(cuerpo), sesion.actual());

        var respuesta = new SalidaPieza();
        respuesta.setPiezaCreativaId(id);
        respuesta.setEstadoModeracion(SalidaPieza.EstadoModeracionEnum.PENDIENTE);
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("PUBLICIDAD_MODERAR")
    public ResponseEntity<SalidaRevision> moderarPiezaCreativa(
            UUID piezaId, UUID idempotencyKey, EntradaRevision cuerpo) {
        Traza.marcarCasoDeUso("CU-112", piezaId.toString());

        var salida = cu112.moderar(
                new CU112ModerarPieza.EntradaRevision(
                        piezaId, cuerpo.getVersionLeida(), cuerpo.getDecision().getValue(), cuerpo.getMotivo()),
                sesion.actual());

        var respuesta = new SalidaRevision();
        respuesta.setRevisionId(salida.revisionId());
        respuesta.setEstadoModeracion(SalidaRevision.EstadoModeracionEnum.fromValue(salida.estadoModeracion()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }
}
