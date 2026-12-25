package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU07EjercerDerechos;
import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.web.generado.AuditoriaApi;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoDetalle;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaActualizarElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaBajaElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaCrearElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaDerechos;
import bo.aportaya.auditoria.web.generado.modelo.EntradaEditarElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import bo.aportaya.auditoria.web.generado.modelo.SalidaDerechos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador transversal de auditoría que implementa el contrato OpenAPI {@link AuditoriaApi}.
 * Las URLs y métodos HTTP provienen del contrato transversal generado por OpenAPI.
 */
@RestController
public class AuditoriaController implements AuditoriaApi {

    private final GestionarCatalogosOperativos catalogosCasoDeUso;
    private final ConsultarBitacora bitacoraCasoDeUso;
    private final CU07EjercerDerechos cu07;
    private final SesionDeLaPeticion sesion;

    public AuditoriaController(
            GestionarCatalogosOperativos catalogosCasoDeUso,
            ConsultarBitacora bitacoraCasoDeUso,
            CU07EjercerDerechos cu07,
            SesionDeLaPeticion sesion) {
        this.catalogosCasoDeUso = catalogosCasoDeUso;
        this.bitacoraCasoDeUso = bitacoraCasoDeUso;
        this.cu07 = cu07;
        this.sesion = sesion;
    }

    // ==========================================
    // Catálogos Operativos (H5.S2)
    // ==========================================

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR"})
    public ResponseEntity<List<CatalogoOperativoResumen>> listarCatalogosOperativos() {
        return ResponseEntity.ok(catalogosCasoDeUso.listarCatalogos(sesion.actual()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR"})
    public ResponseEntity<CatalogoOperativoDetalle> consultarCatalogoOperativo(String codigo) {
        return ResponseEntity.of(catalogosCasoDeUso.consultarCatalogo(codigo, sesion.actual()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR"})
    public ResponseEntity<List<ElementoCatalogoOperativo>> listarElementosCatalogo(
            String codigo, Boolean activo, String termino) {
        return ResponseEntity.of(catalogosCasoDeUso.listarElementos(codigo, activo, termino, sesion.actual()));
    }

    @Override
    @Permiso("CATALOGO_EDITAR")
    @PermisoAlternativo({"AUDITORIA_GESTIONAR", "SISTEMAS_ADMIN"})
    public ResponseEntity<ElementoCatalogoOperativo> actualizarEstadoElementoCatalogo(
            String codigo, String id, EntradaActualizarElementoCatalogo entrada) {
        Traza.marcarCasoDeUso("H5.S2", codigo + ":" + id);
        return ResponseEntity.of(catalogosCasoDeUso.actualizarEstado(
                codigo,
                id,
                Boolean.TRUE.equals(entrada.getActivo()),
                entrada.getMotivo().trim(),
                sesion.actual()));
    }

    @Override
    @Permiso("CATALOGO_EDITAR")
    @PermisoAlternativo({"AUDITORIA_GESTIONAR", "SISTEMAS_ADMIN"})
    public ResponseEntity<ElementoCatalogoOperativo> crearElementoCatalogo(
            String codigo, EntradaCrearElementoCatalogo entrada) {
        Traza.marcarCasoDeUso("H5.S2", codigo);
        var campos = new CamposDeElementoCatalogo(
                entrada.getCodigo(),
                entrada.getNombre().trim(),
                entrada.getDescripcion().trim(),
                entrada.getOrden(),
                !Boolean.FALSE.equals(entrada.getActivo()));
        return catalogosCasoDeUso
                .crear(codigo, campos, entrada.getMotivo().trim(), sesion.actual())
                .map(e -> ResponseEntity.status(HttpStatus.CREATED).body(e))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("CATALOGO_EDITAR")
    @PermisoAlternativo({"AUDITORIA_GESTIONAR", "SISTEMAS_ADMIN"})
    public ResponseEntity<ElementoCatalogoOperativo> editarElementoCatalogo(
            String codigo, String id, EntradaEditarElementoCatalogo entrada) {
        Traza.marcarCasoDeUso("H5.S2", codigo + ":" + id);
        var campos = new CamposDeElementoCatalogo(
                null, entrada.getNombre().trim(), entrada.getDescripcion().trim(), entrada.getOrden(), true);
        return ResponseEntity.of(catalogosCasoDeUso.editar(
                codigo, id, campos, entrada.getVersion(), entrada.getMotivo().trim(), sesion.actual()));
    }

    @Override
    @Permiso("CATALOGO_EDITAR")
    @PermisoAlternativo({"AUDITORIA_GESTIONAR", "SISTEMAS_ADMIN"})
    public ResponseEntity<ElementoCatalogoOperativo> darDeBajaElementoCatalogo(
            String codigo, String id, EntradaBajaElementoCatalogo entrada) {
        Traza.marcarCasoDeUso("H5.S2", codigo + ":" + id);
        return ResponseEntity.of(
                catalogosCasoDeUso.darDeBaja(codigo, id, entrada.getMotivo().trim(), sesion.actual()));
    }

    // ==========================================
    // Bitácora de Auditoría Inmutable
    // ==========================================

    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<PaginaDeBitacora> consultarBitacora(
            String entidad,
            String accion,
            UUID actorUsuarioId,
            OffsetDateTime desde,
            OffsetDateTime hasta,
            Integer limite,
            OffsetDateTime antesDe,
            UUID antesDeId) {
        PaginaDeBitacora pagina = bitacoraCasoDeUso.listar(
                entidad,
                accion,
                actorUsuarioId,
                desde,
                hasta,
                limite,
                antesDe,
                antesDeId,
                sesion.actual(),
                OrigenDeLaPeticion.ip(),
                veLoReservado());
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<EventoBitacora> consultarEventoBitacora(UUID id) {
        return bitacoraCasoDeUso
                .buscarPorId(id, sesion.actual(), OrigenDeLaPeticion.ip(), veLoReservado())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ==========================================
    // Ejercicio de Derechos (CU-07)
    // ==========================================

    @Override
    @Permiso("DATOS_SENSIBLES_LEER")
    public ResponseEntity<SalidaDerechos> ejercerDerechos(UUID idempotencyKey, EntradaDerechos cuerpo) {
        Traza.marcarCasoDeUso("CU-07", String.valueOf(cuerpo.getUsuarioId()));

        var salida = cu07.ejecutar(
                new CU07EjercerDerechos.EntradaDerechos(
                        cuerpo.getUsuarioId(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getDescripcion(),
                        cuerpo.getUltimaActividad()),
                sesion.actual());

        SalidaDerechos respuesta = new SalidaDerechos(
                salida.solicitudId(),
                salida.fechaLimiteLegal(),
                SalidaDerechos.EstadoEnum.fromValue(salida.estado()),
                salida.datosRetenidosPorLey());
        salida.procesoAnonimizacionId().ifPresent(respuesta::setProcesoAnonimizacionId);
        if (salida.estrategia() != null) {
            respuesta.setEstrategia(SalidaDerechos.EstrategiaEnum.fromValue(salida.estrategia()));
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    /** El deber de reserva: el detalle de los controles sobre personas es de Cumplimiento, no de toda la auditoria. */
    private boolean veLoReservado() {
        return sesion.permisos().contains("OPERACIONES_RELEVANTES_VER");
    }
}
