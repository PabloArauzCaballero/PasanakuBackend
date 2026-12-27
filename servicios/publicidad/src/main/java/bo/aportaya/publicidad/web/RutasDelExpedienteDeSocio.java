package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.LecturaPorTramos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb.EntradaExpediente;
import bo.aportaya.publicidad.socios.aplicacion.CU144CargarCatalogo;
import bo.aportaya.publicidad.socios.aplicacion.DocumentosDelExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.MotivoDeApertura;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.web.MapeoDeExpedientes;
import bo.aportaya.publicidad.socios.web.MapeoDeImportaciones;
import bo.aportaya.publicidad.socios.web.RutasDeKypDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.DocumentoDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaAperturaDeDocumento;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDecisionDeExpediente;
import bo.aportaya.publicidad.web.generado.modelo.EntradaExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ImportacionDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientes;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

/**
 * MKT Ola 2 (CU-143 y CU-144): el expediente KYB del socio y la carga del catalogo (lote L1 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md}). Delgado: traduce y delega en
 * {@code bo.aportaya.publicidad.socios}; el mapeo vive en {@code socios.web}.
 * Aparte de {@link SociosController} para que ninguno de los dos pase el tope de 300 lineas del barrido; mismo patron
 * que {@code RutasDeLaTienda}: el controlador concreto la extiende.
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y la
 * sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote resuelve
 * ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
abstract class RutasDelExpedienteDeSocio extends RutasDeKypDelSocio {

    private ObjectProvider<CU143AltaDeSocioConKyb> cu143;
    private ObjectProvider<ExpedientesDeSocio> expedientes;
    private ObjectProvider<DocumentosDelExpediente> documentos;
    private ObjectProvider<CU144CargarCatalogo> cu144;

    /** Por setter y {@link ObjectProvider}: los cortes web que no ejercitan estas rutas no declaran sus dobles. */
    @Autowired
    void conExpediente(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU143AltaDeSocioConKyb> cu143,
            ObjectProvider<ExpedientesDeSocio> expedientes,
            ObjectProvider<DocumentosDelExpediente> documentos,
            ObjectProvider<CU144CargarCatalogo> cu144) {
        this.sesion = sesion;
        this.cu143 = cu143;
        this.expedientes = expedientes;
        this.documentos = documentos;
        this.cu144 = cu144;
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> abrirExpedienteDeSocio(UUID idempotencyKey, EntradaExpedienteDeSocio e) {
        Traza.marcarCasoDeUso("CU-143", "abrir");
        var vista = cu143.getObject()
                .abrir(
                        new EntradaExpediente(
                                e.getRazonSocial(),
                                e.getNit(),
                                e.getMatriculaSeprec(),
                                e.getDomicilioLegal(),
                                e.getRubro(),
                                e.getEmailContacto(),
                                e.getTelefonoContacto()),
                        idempotencyKey.toString(),
                        sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeExpedientes.expediente(vista));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> cargarImportacionDeCatalogo(
            UUID socioId, UUID idempotencyKey, MultipartFile planilla, MultipartFile imagenes) {
        Traza.marcarCasoDeUso("CU-144", "cargar");
        var vista = cu144.getObject()
                .cargar(
                        socioId,
                        porLeer(planilla),
                        imagenes == null ? null : porLeer(imagenes),
                        idempotencyKey.toString(),
                        sesion.actual(),
                        operador());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeImportaciones.importacion(vista));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> confirmarImportacionDeCatalogo(
            UUID socioId, UUID importacionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-144", "confirmar");
        return ResponseEntity.ok(MapeoDeImportaciones.importacion(
                cu144.getObject().confirmar(socioId, importacionId, sesion.actual(), operador())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<org.springframework.core.io.Resource> descargarDocumentoDeSocio(
            UUID socioId, UUID documentoId) {
        Traza.marcarCasoDeUso("CU-143", "documento");
        return adjunto(
                documentoId, documentos.getObject().descargar(socioId, documentoId, ipDeOrigen(), sesion.actual()));
    }

    /** Los que pueden traer la cedula de una persona: los cargos de Cumplimiento, los mismos que abren las fotos de la verificacion. */
    @Override
    @Permiso("DOCUMENTO_IDENTIDAD_VER")
    public ResponseEntity<org.springframework.core.io.Resource> abrirDocumentoReservadoDeSocio(
            UUID socioId, UUID documentoId, EntradaAperturaDeDocumento e) {
        Traza.marcarCasoDeUso("CU-143", "documento-reservado");
        return adjunto(
                documentoId,
                documentos
                        .getObject()
                        .abrirReservado(
                                socioId,
                                documentoId,
                                new MotivoDeApertura(e.getMotivo()),
                                ipDeOrigen(),
                                sesion.actual()));
    }

    private static ResponseEntity<org.springframework.core.io.Resource> adjunto(
            UUID documentoId, DocumentosDelExpediente.Contenido contenido) {
        String extension =
                switch (contenido.tipoContenido()) {
                    case "application/pdf" -> "pdf";
                    case "image/jpeg" -> "jpg";
                    case "image/png" -> "png";
                    default -> "bin";
                };
        // Adjunto con nombre armado por el servidor y nosniff: el navegador no lo interpreta (R0-641 BAJA-2).
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contenido.tipoContenido()))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"documento-" + documentoId + "." + extension + "\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(contenido.abierto().bytes())
                .body(new org.springframework.core.io.InputStreamResource(
                        contenido.abierto().datos()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<org.springframework.core.io.Resource> descargarPlantillaDeCatalogo(String formato) {
        Traza.marcarCasoDeUso("CU-144", "plantilla");
        boolean xlsx = "XLSX".equals(formato);
        if (!xlsx && !"CSV".equals(formato)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Formato desconocido.", Map.of("campo", "formato"));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(xlsx ? PlanillaDeCatalogo.TIPO_XLSX : "text/csv;charset=UTF-8"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"plantilla-catalogo." + (xlsx ? "xlsx" : "csv") + "\"")
                .body(new ByteArrayResource(
                        xlsx ? PlanillaDeCatalogo.plantillaXlsx() : PlanillaDeCatalogo.plantillaCsv()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> descartarImportacionDeCatalogo(
            UUID socioId, UUID importacionId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-144", "descartar");
        return ResponseEntity.ok(MapeoDeImportaciones.importacion(
                cu144.getObject().descartar(socioId, importacionId, sesion.actual(), operador())));
    }

    /** Cumplimiento tambien la ve: llega desde aca al documento que solo el abre. */
    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    @PermisoAlternativo("DOCUMENTO_IDENTIDAD_VER")
    public ResponseEntity<PaginaDeExpedientes> listarExpedientesDeSocio(String estado, Integer limite, String cursor) {
        return ResponseEntity.ok(
                MapeoDeExpedientes.pagina(expedientes.getObject().listar(estado, limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ExpedienteDeSocio> resolverExpedienteDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaDecisionDeExpediente entradaDecisionDeExpediente) {
        Traza.marcarCasoDeUso("CU-143", "resolver");
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(cu143.getObject()
                .resolver(
                        socioId,
                        entradaDecisionDeExpediente.getDecision().getValue(),
                        entradaDecisionDeExpediente.getMotivo(),
                        entradaDecisionDeExpediente.getVersion(),
                        sesion.actual())));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<DocumentoDeSocio> subirDocumentoDeSocio(
            UUID socioId, UUID idempotencyKey, String tipo, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-143", "documento");
        var documento = documentos
                .getObject()
                .subir(socioId, tipo, porLeer(archivo), idempotencyKey.toString(), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeExpedientes.documento(documento));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    @PermisoAlternativo("DOCUMENTO_IDENTIDAD_VER")
    public ResponseEntity<ExpedienteDeSocio> verExpedienteDeSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-143", socioId.toString());
        return ResponseEntity.ok(MapeoDeExpedientes.expediente(
                expedientes.getObject().consultar(socioId, permisoConElQueEntra(), sesion.actual(), ipDeOrigen())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ImportacionDeCatalogo> verImportacionDeCatalogo(
            UUID socioId, UUID importacionId, Boolean soloConErrores, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-144", "ver");
        return ResponseEntity.ok(MapeoDeImportaciones.importacion(cu144.getObject()
                .ver(
                        socioId,
                        importacionId,
                        Boolean.TRUE.equals(soloConErrores),
                        limite,
                        cursor,
                        sesion.actual(),
                        operador())));
    }

    /** El que va al rastro de lectura: el de quien administra el alta o el de Cumplimiento, nunca uno que no tiene. */
    private String permisoConElQueEntra() {
        return sesion.permisos().contains("PUBLICIDAD_ANUNCIANTES")
                ? "PUBLICIDAD_ANUNCIANTES"
                : "DOCUMENTO_IDENTIDAD_VER";
    }

    /** El archivo subido, sin leerlo todavia; si el contenedor no entrega sus bytes, 400 (nunca un 500). */
    private static ArchivoPorLeer porLeer(MultipartFile archivo) {
        return archivo == null
                ? ArchivoPorLeer.de(null)
                : new ArchivoPorLeer(
                        archivo.getSize(),
                        () -> leido(() -> LecturaPorTramos.todo(archivo.getInputStream(), archivo.getSize())),
                        () -> leido(archivo::getInputStream));
    }

    private static <T> T leido(java.util.concurrent.Callable<T> lectura) {
        try {
            return lectura.call();
        } catch (Exception ilegible) {
            throw new ErrorDeSocio(400, "AP-VAL-02", "No pudimos leer el archivo enviado.", Map.of("campo", "archivo"));
        }
    }

    /** La IP de quien pide, para el rastro de lectura (regla 90.2.7); detras del gateway la pone el proxy. */
    static String ipDeOrigen() {
        var atributos = RequestContextHolder.getRequestAttributes();
        if (atributos instanceof ServletRequestAttributes servlet) {
            return servlet.getRequest().getRemoteAddr();
        }
        return "127.0.0.1";
    }
}
