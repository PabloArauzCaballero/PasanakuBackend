package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.GestionarCatalogosOperativos;
import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.web.generado.AuditoriaApi;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoDetalle;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import bo.aportaya.auditoria.web.generado.modelo.DerechoAtendido;
import bo.aportaya.auditoria.web.generado.modelo.DetalleDeDerecho;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaActualizarElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaBajaElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaBorradoDeDatos;
import bo.aportaya.auditoria.web.generado.modelo.EntradaCrearElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaDerechos;
import bo.aportaya.auditoria.web.generado.modelo.EntradaEditarElementoCatalogo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaMiDerecho;
import bo.aportaya.auditoria.web.generado.modelo.EntradaRespuestaDeDerecho;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.auditoria.web.generado.modelo.MiDerecho;
import bo.aportaya.auditoria.web.generado.modelo.MisDerechos;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeBitacora;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeDerechos;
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
    private final DerechosDeDatosWeb derechos;
    private final SesionDeLaPeticion sesion;

    public AuditoriaController(
            GestionarCatalogosOperativos catalogosCasoDeUso,
            ConsultarBitacora bitacoraCasoDeUso,
            DerechosDeDatosWeb derechos,
            SesionDeLaPeticion sesion) {
        this.catalogosCasoDeUso = catalogosCasoDeUso;
        this.bitacoraCasoDeUso = bitacoraCasoDeUso;
        this.derechos = derechos;
        this.sesion = sesion;
    }

    // ==========================================
    // Catálogos Operativos (H5.S2)
    // ==========================================

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR", "LECTURA_GENERAL"})
    public ResponseEntity<List<CatalogoOperativoResumen>> listarCatalogosOperativos() {
        return ResponseEntity.ok(catalogosCasoDeUso.listarCatalogos(sesion.actual()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR", "LECTURA_GENERAL"})
    public ResponseEntity<CatalogoOperativoDetalle> consultarCatalogoOperativo(String codigo) {
        return ResponseEntity.of(catalogosCasoDeUso.consultarCatalogo(codigo, sesion.actual()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CATALOGO_EDITAR", "CATALOGO_DATOS_EDITAR", "LECTURA_GENERAL"})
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
    @PermisoAlternativo("LECTURA_GENERAL")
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
                veReservado());
        return ResponseEntity.ok(pagina);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo("LECTURA_GENERAL")
    public ResponseEntity<EventoBitacora> consultarEventoBitacora(UUID id) {
        return bitacoraCasoDeUso
                .buscarPorId(id, sesion.actual(), OrigenDeLaPeticion.ip(), veReservado())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** Ademas de AUDITORIA_LEER. Sin el, lo reservado es como si no existiera: ni una fila, ni un 403. */
    private boolean veReservado() {
        return sesion.permisos().contains("BITACORA_RESERVADA_LEER");
    }

    // ==========================================
    // Ejercicio de Derechos (CU-07)
    // ==========================================

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<MisDerechos> listarMisDerechos() {
        return ResponseEntity.ok(derechos.mios());
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<MiDerecho> pedirMiDerecho(UUID idempotencyKey, EntradaMiDerecho cuerpo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(derechos.pedirElMio(idempotencyKey, cuerpo));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<PaginaDeDerechos> listarDerechos(
            Boolean abiertas, Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        return ResponseEntity.ok(derechos.cola(abiertas, limite, despuesDe, despuesDeId));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<SalidaDerechos> ejercerDerechos(UUID idempotencyKey, EntradaDerechos cuerpo) {
        return ResponseEntity.status(HttpStatus.CREATED).body(derechos.abrirParaOtro(idempotencyKey, cuerpo));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<DetalleDeDerecho> consultarDerecho(UUID solicitudId) {
        return ResponseEntity.ok(derechos.abrir(solicitudId));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<DerechoAtendido> responderDerecho(
            UUID solicitudId, UUID idempotencyKey, EntradaRespuestaDeDerecho cuerpo) {
        return ResponseEntity.ok(derechos.responder(solicitudId, cuerpo));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<DerechoAtendido> proponerBorradoDeDatos(
            UUID solicitudId, UUID idempotencyKey, EntradaBorradoDeDatos cuerpo) {
        return ResponseEntity.ok(derechos.proponerBorrado(solicitudId, cuerpo));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<DerechoAtendido> confirmarBorradoDeDatos(UUID solicitudId, UUID idempotencyKey) {
        return ResponseEntity.ok(derechos.confirmarBorrado(solicitudId));
    }

    @Override
    @Permiso("DERECHOS_DATOS_ATENDER")
    public ResponseEntity<DerechoAtendido> descartarBorradoDeDatos(UUID solicitudId, UUID idempotencyKey) {
        return ResponseEntity.ok(derechos.descartarBorrado(solicitudId));
    }
}
