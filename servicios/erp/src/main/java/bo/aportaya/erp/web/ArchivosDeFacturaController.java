package bo.aportaya.erp.web;

import static bo.aportaya.erp.web.PermisosDeContabilidad.COMPRA_GRANDE;
import static bo.aportaya.erp.web.PermisosDeContabilidad.PAGAR;
import static bo.aportaya.erp.web.PermisosDeContabilidad.REPORTES;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.web.generado.modelo.ArchivoDeFactura;
import bo.aportaya.erp.web.generado.modelo.ArchivosDeFactura;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/** CU-212 · El archivo de la factura. Abstracta por lo mismo que {@link ListadosDeErpController}. */
abstract class ArchivosDeFacturaController extends AnulacionesController {

    private final CU212ArchivoDeFactura cu212;
    private final ConsultarListadosDeErp listados;
    private final SesionDeLaPeticion sesion;

    protected ArchivosDeFacturaController(
            CU212ArchivoDeFactura cu212,
            CU210AnularDocumento cu210,
            ConsultarListadosDeErp listados,
            SesionDeLaPeticion sesion) {
        super(cu210, listados, sesion);
        this.cu212 = cu212;
        this.listados = listados;
        this.sesion = sesion;
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    public ResponseEntity<ArchivosDeFactura> subirArchivoDeFactura(
            UUID facturaId, UUID idempotencyKey, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-212", facturaId.toString());
        try (var contenido = archivo.getInputStream()) {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(mapear(cu212.subir(facturaId, contenido, archivo.getSize(), sesion.actual())));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    @PermisoAlternativo({PAGAR, REPORTES, COMPRA_GRANDE})
    public ResponseEntity<ArchivosDeFactura> listarArchivosDeFactura(UUID facturaId) {
        Traza.marcarCasoDeUso("CU-212", facturaId.toString());
        FacturasQueVeQuienPaga.exigirQueLeToque(facturaId, listados, sesion);
        return ResponseEntity.ok(mapear(cu212.listar(facturaId, sesion.actual())));
    }

    /** Siempre como descarga: el navegador no abre en nuestro sitio algo que subio una persona. */
    @Override
    @Permiso("CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")
    @PermisoAlternativo({PAGAR, REPORTES, COMPRA_GRANDE})
    public ResponseEntity<Resource> descargarArchivoDeFactura(UUID facturaId, UUID archivoId) {
        Traza.marcarCasoDeUso("CU-212", archivoId.toString());
        FacturasQueVeQuienPaga.exigirQueLeToque(facturaId, listados, sesion);
        var descarga = cu212.descargar(facturaId, archivoId, sesion.actual());
        return ResponseEntity.ok()
                .header(MapeoDeErp.CABECERA_DE_HASH, descarga.hash())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(MediaType.parseMediaType(descarga.tipo()))
                .body(new ByteArrayResource(descarga.contenido()));
    }

    private static ArchivosDeFactura mapear(List<CU212ArchivoDeFactura.ArchivoSubido> archivos) {
        return new ArchivosDeFactura()
                .items(archivos.stream()
                        .map(a -> new ArchivoDeFactura()
                                .archivoId(a.id())
                                .tipoContenido(ArchivoDeFactura.TipoContenidoEnum.fromValue(a.tipo()))
                                .tamanoBytes(a.bytes())
                                .subidoEn(a.subidoEn()))
                        .toList());
    }
}
