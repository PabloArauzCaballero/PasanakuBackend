package bo.aportaya.erp.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU101Presupuestar;
import bo.aportaya.erp.aplicacion.CU102AltaDeTercero;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta;
import bo.aportaya.erp.aplicacion.CU105DepreciarActivo;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura.ArchivoSubido;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CU-212 · Quien sube, quien descarga y como sale el archivo. */
@PruebaWeb(ErpController.class)
class ArchivoDeFacturaWebTest {

    private static final UUID DOCUMENTO = UUID.fromString("f0000000-0000-4000-8000-000000000011");
    private static final String CLAVE = "f0000000-0000-4000-8000-0000000000ee";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU100AbrirCerrarPeriodo cu100;

    @MockitoBean
    private CU101Presupuestar cu101;

    @MockitoBean
    private CU102AltaDeTercero cu102;

    @MockitoBean
    private CU103FacturaDeProveedor cu103;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103AprobarFactura aprobarFactura;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor autores;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU210AnularDocumento cu210;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU211FijarTopeDeCompra topes;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU102CuentaDeProveedor cuentas;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura archivos;

    @MockitoBean
    private CU104CobrarCuenta cu104;

    @MockitoBean
    private CU105DepreciarActivo cu105;

    @MockitoBean
    private CU106GenerarEstadoFinanciero cu106;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero descarga;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros generados;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.CU103OpcionesDeGasto opciones;

    @MockitoBean
    private bo.aportaya.erp.aplicacion.ConsultarListadosDeErp listados;

    private static final String RUTA = "/erp/facturas-de-proveedor/{id}/archivos";
    private static final String HUELLA = "a".repeat(64);
    private static final byte[] PAPEL = "%PDF-1.7 sintetico".getBytes(StandardCharsets.US_ASCII);
    private static final ArchivoSubido GUARDADO = new ArchivoSubido(
            UUID.fromString("f0000000-0000-4000-8000-000000000012"),
            "application/pdf",
            PAPEL.length,
            OffsetDateTime.parse("2026-12-20T14:00:00Z"));

    private static org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> subida(
            RequestPostProcessor sesion) {
        var pedido = multipart(RUTA, DOCUMENTO)
                .file(new MockMultipartFile("archivo", "Juana Sintetica.pdf", "text/html", PAPEL))
                .header("Idempotency-Key", CLAVE);
        return sesion == null ? pedido : pedido.with(sesion);
    }

    @Test
    @DisplayName("201 y 200 · Contabilidad sube; la respuesta no dice donde quedo ni su huella")
    void subeYLista() throws Exception {
        when(archivos.subir(eq(DOCUMENTO), any(), anyLong(), any())).thenReturn(List.of(GUARDADO));
        when(archivos.listar(eq(DOCUMENTO), any())).thenReturn(List.of(GUARDADO));
        var contabilidad = Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR");
        mvc.perform(subida(contabilidad))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].tipoContenido").value("application/pdf"))
                .andExpect(jsonPath("$.items[0].clave").doesNotExist())
                .andExpect(jsonPath("$.items[0].hash").doesNotExist());
        verify(archivos).subir(eq(DOCUMENTO), any(), eq((long) PAPEL.length), any());
        mvc.perform(get(RUTA, DOCUMENTO).with(Sesiones.como("AUDITOR_INTERNO", "CONTABILIDAD_ERP_REPORTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    @DisplayName("200 · la descarga sale como adjunto, sin cache y con su huella")
    void descarga() throws Exception {
        when(archivos.descargar(eq(DOCUMENTO), eq(GUARDADO.id()), any()))
                .thenReturn(new bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura.Descarga(
                        "F-1", "application/pdf", HUELLA, PAPEL));
        mvc.perform(get(RUTA + "/{archivo}", DOCUMENTO, GUARDADO.id())
                        .with(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PAPEL))
                .andExpect(header().string("Content-Disposition", "attachment"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().string("X-Hash-Contenido", HUELLA));
    }

    @Test
    @DisplayName("503 · con el almacen caido se dice cuando volver a probar")
    void almacenCaido() throws Exception {
        when(archivos.subir(any(), any(), anyLong(), any()))
                .thenThrow(new ServicioNoDisponible(CodigoError.de(212, 5), "No contesta", 30));
        mvc.perform(subida(Sesiones.como("CONTABILIDAD", "CONTABILIDAD_ERP_CUENTAS_POR_PAGAR")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.codigo").value("AP-CU212-05"));
    }

    @Test
    @DisplayName("401 y 403 · sin token, o con otro permiso, no se sube, no se lista y no se descarga")
    void sinPermiso() throws Exception {
        mvc.perform(subida(null)).andExpect(status().isUnauthorized());
        mvc.perform(post(RUTA, DOCUMENTO).header("Idempotency-Key", CLAVE)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA, DOCUMENTO)).andExpect(status().isUnauthorized());
        // Tesoreria lo ve para pagar; no lo sube.
        mvc.perform(subida(Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_PAGAR")))
                .andExpect(status().isForbidden());
        var cobranza = Sesiones.como("TESORERIA", "CONTABILIDAD_ERP_COBRAR");
        mvc.perform(get(RUTA, DOCUMENTO).with(cobranza)).andExpect(status().isForbidden());
        mvc.perform(get(RUTA + "/{archivo}", DOCUMENTO, GUARDADO.id()).with(cobranza))
                .andExpect(status().isForbidden());
        verifyNoInteractions(archivos);
    }
}
