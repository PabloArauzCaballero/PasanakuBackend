package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.publicidad.web.generado.SociosApi;
import bo.aportaya.publicidad.web.generado.modelo.DocumentoDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDecisionDeExpediente;
import bo.aportaya.publicidad.web.generado.modelo.EntradaExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRepresentanteLegal;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ImportacionDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientes;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * MKT Ola 2 (CU-143 y CU-144): el expediente KYB del socio y la carga del catalogo, con su permiso ya declarado y
 * 501 hasta que el lote L1 de {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente.
 * Aparte de {@link SociosController} para que ninguno de los dos pase el tope de 300 lineas del barrido; mismo patron
 * que {@code RutasDeLaTienda}: el controlador concreto la extiende.
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y la
 * sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote resuelve
 * ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
abstract class RutasDelExpedienteDeSocio implements SociosApi {

    private static final ResponseEntity<Object> PENDIENTE =
            ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> abrirExpedienteDeSocio(
            UUID idempotencyKey, EntradaExpedienteDeSocio entradaExpedienteDeSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> cargarImportacionDeCatalogo(
            UUID socioId, UUID idempotencyKey, MultipartFile planilla, MultipartFile imagenes) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> confirmarImportacionDeCatalogo(
            UUID socioId, UUID importacionId, UUID idempotencyKey) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<org.springframework.core.io.Resource> descargarDocumentoDeSocio(
            UUID socioId, UUID documentoId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<org.springframework.core.io.Resource> descargarPlantillaDeCatalogo(String formato) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> descartarImportacionDeCatalogo(
            UUID socioId, UUID importacionId, UUID idempotencyKey) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> designarRepresentanteLegal(
            UUID socioId, UUID idempotencyKey, EntradaRepresentanteLegal entradaRepresentanteLegal) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaginaDeExpedientes> listarExpedientesDeSocio(String estado, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> resolverExpedienteDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaDecisionDeExpediente entradaDecisionDeExpediente) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> solicitarCribadoDeSocio(UUID socioId, UUID idempotencyKey) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<DocumentoDeSocio> subirDocumentoDeSocio(
            UUID socioId, UUID idempotencyKey, String tipo, MultipartFile archivo) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> verExpedienteDeSocio(UUID socioId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> verImportacionDeCatalogo(
            UUID socioId, UUID importacionId, Boolean soloConErrores, Integer limite, String cursor) {
        return todaviaNo();
    }

    @SuppressWarnings("unchecked")
    static <T> ResponseEntity<T> todaviaNo() {
        return (ResponseEntity<T>) PENDIENTE;
    }
}
