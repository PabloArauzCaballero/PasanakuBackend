package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU143AltaDeSocioConKyb;
import bo.aportaya.publicidad.socios.aplicacion.CargarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.CribarExpediente;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * H2.S1.M1 · el contrato HTTP del expediente KYB (abrir, bandeja, ficha) y su matriz negativa: sin sesion 401, el
 * portal o un participante 403 (BFLA: es del backoffice), el desenlace del caso de uso con su estado (409, 404, 400) y
 * la respuesta minima (sin correo ni telefono del socio). Lo que hace contra la base: CU143*Test. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class ExpedienteDeSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000c1");
    static final String OPERADOR = "OPERADOR_PUBLICIDAD";
    static final String CUERPO = "{\"razonSocial\":\"Comercio de prueba\",\"nit\":\"1234567\",\"matriculaSeprec\":"
            + "\"SEPREC-1\",\"domicilioLegal\":\"Calle de prueba 1\",\"emailContacto\":\"contacto@ejemplo.bo\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU143AltaDeSocioConKyb cu143;

    @MockitoBean
    private ExpedientesDeSocio expedientes;

    @MockitoBean
    private CargarExpediente cargar;

    @MockitoBean
    private CribarExpediente cribar;

    @Test
    @DisplayName("abrir sin sesión: 401")
    void abrirSinSesion() throws Exception {
        mvc.perform(post("/socios/expedientes")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu143);
    }

    @Test
    @DisplayName("abrir con PORTAL_SOCIO: 403 (BFLA, el expediente es del backoffice)")
    void abrirDesdeElPortal() throws Exception {
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu143);
    }

    @Test
    @DisplayName(
            "abrir: 201 con el expediente BORRADOR, faltantes, versión, y la cuenta y el documento del beneficiario enmascarados")
    void abrirCreado() throws Exception {
        when(cu143.abrir(any(), anyString(), any())).thenReturn(VistaDeExpediente.vista());
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.estadoSocio").value("POSTULADO"))
                .andExpect(jsonPath("$.faltantes[0]").value("DOCUMENTO_NIT"))
                .andExpect(jsonPath("$.cuentaBancaria.enmascarado").value("****4321"))
                .andExpect(jsonPath("$.abiertoPorMi").value(true))
                // E7: el contacto del negocio sale solo aca, al operador, porque es quien lo corrige.
                .andExpect(jsonPath("$.emailContacto").value("contacto@ejemplo.bo"))
                .andExpect(jsonPath("$.version").value(3))
                .andExpect(jsonPath("$.pasoActual").value("DOCUMENTOS"))
                .andExpect(jsonPath("$.beneficiarios[0].documentoEnmascarado").value("***567"))
                .andExpect(jsonPath("$.beneficiarios[0].porcentaje").value("60"))
                .andExpect(jsonPath("$.beneficiarios[0].documento").doesNotExist());
    }

    @Test
    @DisplayName("abrir con NIT repetido: 409 AP-CU143-01")
    void abrirNitRepetido() throws Exception {
        when(cu143.abrir(any(), anyString(), any())).thenThrow(ErrorDeSocio.conflicto("AP-CU143-01", "repetido"));
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-01"));
    }

    @Test
    @DisplayName("abrir con un NIT con letras o un campo desconocido: 400 sin llegar al caso de uso")
    void abrirEntradaMala() throws Exception {
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("1234567", "12AB567")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES"))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("}", ",\"estado\":\"ACTIVO\"}")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu143);
    }

    @Test
    @DisplayName("abrir sin Idempotency-Key: 400")
    void abrirSinClave() throws Exception {
        mvc.perform(post("/socios/expedientes")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu143);
    }

    @Test
    @DisplayName("bandeja: 200 con su cursor; desde el portal 403")
    void bandeja() throws Exception {
        var fila = new ExpedientesDeSocio.Fila(
                new bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Resumen(
                        SOCIO,
                        "Comercio de prueba",
                        "BORRADOR",
                        VistaDeExpediente.vista().ficha().creadoEn(),
                        UUID.randomUUID(),
                        true),
                3);
        when(expedientes.listar(eq("BORRADOR"), eq(false), eq(10), isNull(), any()))
                .thenReturn(new ExpedientesDeSocio.Pagina(List.of(fila), Optional.of("c1")));
        mvc.perform(get("/socios/expedientes?estado=BORRADOR&limite=10")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].faltantes").value(3))
                .andExpect(jsonPath("$.items[0].sinAdministrador").value(true))
                .andExpect(jsonPath("$.proximoCursor").value("c1"));
        mvc.perform(get("/socios/expedientes").with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ficha de un socio que no existe: 404 AP-VAL-05")
    void fichaInexistente() throws Exception {
        when(expedientes.consultar(eq(SOCIO), any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/expedientes/" + SOCIO).with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-05"));
    }

    @Test
    @DisplayName(
            "designar representante: 200; sin KYC 409 AP-CU143-04; identidad caída 503 AP-CU143-08; desde el portal 403")
    void designar() throws Exception {
        UUID usuario = UUID.randomUUID();
        String cuerpo = "{\"usuarioId\":\"" + usuario + "\",\"version\":3}";
        when(cargar.designarRepresentante(eq(SOCIO), eq(usuario), isNull(), eq(3), any()))
                .thenReturn(VistaDeExpediente.vista())
                .thenThrow(ErrorDeSocio.conflicto("AP-CU143-04", "sin kyc"))
                .thenThrow(ErrorDeSocio.noDisponible("AP-CU143-08", "caido"));
        for (int i = 0; i < 3; i++) {
            var r = mvc.perform(put("/socios/expedientes/" + SOCIO + "/representante-legal")
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo)
                    .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")));
            switch (i) {
                case 0 -> r.andExpect(status().isOk());
                case 1 ->
                    r.andExpect(status().isConflict())
                            .andExpect(jsonPath("$.codigo").value("AP-CU143-04"));
                default ->
                    r.andExpect(status().isServiceUnavailable())
                            .andExpect(jsonPath("$.codigo").value("AP-CU143-08"));
            }
        }
        mvc.perform(put("/socios/expedientes/" + SOCIO + "/representante-legal")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo)
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("cribado: 200 con el resultado; sin representante 409 AP-CU143-05; sin sesión 401")
    void cribado() throws Exception {
        when(cribar.solicitar(eq(SOCIO), anyString(), any()))
                .thenReturn(VistaDeExpediente.vista())
                .thenThrow(new ErrorDeSocio(
                        409, "AP-CU143-05", "falta", java.util.Map.of("faltantes", List.of("REPRESENTANTE_LEGAL"))));
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/cribado")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isOk());
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/cribado")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detalle.faltantes[0]").value("REPRESENTANTE_LEGAL"));
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/cribado").header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("resolver: 200; quien abrió 403 AP-CU143-06; con faltantes 409 AP-CU143-05; decisión desconocida 400")
    void resolver() throws Exception {
        when(cu143.resolver(eq(SOCIO), eq("APROBAR"), isNull(), eq(3), any()))
                .thenReturn(VistaDeExpediente.vista())
                .thenThrow(ErrorDeSocio.rolInsuficiente("AP-CU143-06"))
                .thenThrow(new ErrorDeSocio(
                        409, "AP-CU143-05", "falta", java.util.Map.of("faltantes", List.of("CRIBADO"))));
        for (int i = 0; i < 3; i++) {
            var r = mvc.perform(post("/socios/expedientes/" + SOCIO + "/decision")
                    .header("Idempotency-Key", UUID.randomUUID())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"decision\":\"APROBAR\",\"version\":3}")
                    .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")));
            switch (i) {
                case 0 -> r.andExpect(status().isOk());
                case 1 ->
                    r.andExpect(status().isForbidden())
                            .andExpect(jsonPath("$.codigo").value("AP-CU143-06"));
                default ->
                    r.andExpect(status().isConflict())
                            .andExpect(jsonPath("$.detalle.faltantes[0]").value("CRIBADO"));
            }
        }
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/decision")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":3,\"decision\":\"QUIZAS\"}")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("decidir sin decir qué versión se miró: 400, y no se decide nada")
    void resolverSinVersion() throws Exception {
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/decision")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APROBAR\"}")
                        .with(Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(cu143);
    }

    @MockitoBean
    private bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio coincidencias;

    @Test
    @DisplayName(
            "coincidencias: la bandeja es del oficial y la participación de cumplimiento; el resto 403, sin sesión 401, y el oficial mira la ficha sin poder cambiarla")
    void coincidencias() throws Exception {
        UUID cribado = UUID.randomUUID();
        when(coincidencias.pendientes(any(), any(), any()))
                .thenReturn(new bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio.Pagina(
                        List.of(new bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio(
                                cribado,
                                SOCIO,
                                "Comercio de prueba",
                                false,
                                "Persona Duena",
                                "1000001",
                                true,
                                false,
                                true,
                                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC))),
                        java.util.Optional.empty()));
        when(coincidencias.intervino(any(), any(), any())).thenReturn(true);
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO");
        var comercial = Sesiones.como(OPERADOR, "PUBLICIDAD_ANUNCIANTES");
        String interna = "/socios/interno/" + SOCIO + "/participacion/" + UUID.randomUUID();
        mvc.perform(get("/socios/coincidencias").with(oficial))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].sobre").value("BENEFICIARIO"))
                .andExpect(jsonPath("$.items[0].estado").value("ESPERA_DATOS"))
                .andExpect(jsonPath("$.items[0].documentoEnmascarado").value("***001"));
        mvc.perform(get(interna).with(Sesiones.como("SERVICIO_CUMPLIMIENTO", "SERVICIO_CUMPLIMIENTO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intervino").value(true));
        mvc.perform(get("/socios/coincidencias").with(comercial)).andExpect(status().isForbidden());
        mvc.perform(get(interna).with(oficial)).andExpect(status().isForbidden());
        mvc.perform(get(interna).with(Sesiones.como("SERVICIO_NUCLEO_FINANCIERO", "SERVICIO_NUCLEO_FINANCIERO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/coincidencias")).andExpect(status().isUnauthorized());
        when(coincidencias.ver(any(), any())).thenThrow(ErrorDeSocio.noEncontrado());
        mvc.perform(get("/socios/coincidencias/" + cribado).with(oficial)).andExpect(status().isNotFound());
        mvc.perform(get("/socios/coincidencias/" + cribado).with(comercial)).andExpect(status().isForbidden());
        mvc.perform(get("/socios/coincidencias/" + cribado)).andExpect(status().isUnauthorized());
        when(expedientes.consultar(any(), any(), any())).thenReturn(VistaDeExpediente.vista());
        mvc.perform(get("/socios/expedientes/" + SOCIO).with(oficial)).andExpect(status().isOk());
        mvc.perform(post("/socios/expedientes/" + SOCIO + "/decision")
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APROBAR\",\"version\":3}")
                        .with(oficial))
                .andExpect(status().isForbidden());
    }
}
