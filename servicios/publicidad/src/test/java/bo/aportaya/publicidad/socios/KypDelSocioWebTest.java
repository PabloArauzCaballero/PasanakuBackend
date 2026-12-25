package bo.aportaya.publicidad.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU165PaquetesDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.CargarExpediente;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.web.SociosController;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * E7 · el contrato HTTP de lo nuevo del alta (editar, beneficiarios, revision, paquetes y reenvio) y su matriz negativa:
 * sin sesion 401, el portal en rutas del operador 403, otro negocio 404, version vieja 409, cuerpo invalido 400. Lo que
 * hace contra la base: CU143CargarExpedienteTest, CU145PermisosDelUsuarioTest y CU165PaquetesDeSocioTest. Datos SINTETICOS.
 */
@PruebaWeb(SociosController.class)
class KypDelSocioWebTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000c1");
    static final UUID PAQUETE = UUID.fromString("5a000000-0000-4000-8000-0000000000d1");
    static final UUID REP = UUID.fromString("5a000000-0000-4000-8000-0000000000e1");
    static final String EDICION =
            "{\"version\":3,\"razonSocial\":\"Comercio de prueba\",\"nit\":\"1234567\",\"matriculaSeprec\":"
                    + "\"SEPREC-1\",\"domicilioLegal\":\"Calle de prueba 1\",\"emailContacto\":\"contacto@ejemplo.bo\"}";
    static final String BENEFICIARIOS =
            "{\"version\":3,\"beneficiarios\":[{\"nombre\":\"Persona Duena\",\"documento\":\"1234567\","
                    + "\"criterio\":\"PARTICIPACION\",\"porcentaje\":\"60.00\",\"expuestoPoliticamente\":false}]}";
    static final String CONTENIDO =
            "\"nombre\":\"Paquete\",\"descripcion\":\"De prueba\",\"maxProductos\":5,\"incluyeChat\":true,"
                    + "\"incluyePublicidad\":false,\"incluyeImportacion\":true,\"todasLasCategorias\":false,\"categorias\":[\"HOGAR\"]";
    static final String PAQUETE_NUEVO = "{\"codigo\":\"PRUEBA\"," + CONTENIDO + "}";
    static final String PAQUETE_EDITADO = "{\"version\":0,\"estado\":\"ACTIVO\"," + CONTENIDO + "}";
    static final String HABILITAR = "{\"paqueteId\":\"" + PAQUETE + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CargarExpediente cargar;

    @MockitoBean
    private CU165PaquetesDeSocio paquetes;

    @MockitoBean
    private CU145UsuariosDelSocio usuarios;

    static PaqueteDeSocio paquete() {
        return new PaqueteDeSocio(
                PAQUETE,
                "PRUEBA",
                "Paquete",
                "De prueba",
                5,
                null,
                3,
                true,
                false,
                true,
                false,
                Set.of("HOGAR"),
                "ACTIVO",
                0,
                2);
    }

    static MockHttpServletRequestBuilder con(MockHttpServletRequestBuilder r, String cuerpo) {
        return r.header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    static MockHttpServletRequestBuilder operador(MockHttpServletRequestBuilder r) {
        return r.with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES"));
    }

    static MockHttpServletRequestBuilder portal(MockHttpServletRequestBuilder r) {
        return r.with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"));
    }

    @Test
    @DisplayName(
            "editar el expediente: 200; versión vieja 409 AP-CU143-13; sin versión 400; portal 403; sin sesión 401")
    void editar() throws Exception {
        when(cargar.editar(eq(SOCIO), any(), eq(3), any()))
                .thenReturn(ExpedienteDeSocioWebTest.vista())
                .thenThrow(ErrorDeSocio.versionVieja("AP-CU143-13"));
        mvc.perform(operador(con(patch("/socios/expedientes/" + SOCIO), EDICION)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));
        mvc.perform(operador(con(patch("/socios/expedientes/" + SOCIO), EDICION)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-13"));
        mvc.perform(operador(con(patch("/socios/expedientes/" + SOCIO), EDICION.replace("\"version\":3,", ""))))
                .andExpect(status().isBadRequest());
        mvc.perform(portal(con(patch("/socios/expedientes/" + SOCIO), EDICION))).andExpect(status().isForbidden());
        mvc.perform(con(patch("/socios/expedientes/" + SOCIO), EDICION)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName(
            "beneficiarios: 200 con el porcentaje exacto; cascada mal 422 AP-CU143-14; criterio desconocido 400; portal 403")
    void beneficiarios() throws Exception {
        when(cargar.declararBeneficiarios(
                        eq(SOCIO),
                        argThat(l -> l != null
                                && l.size() == 1
                                && l.get(0).porcentaje().equals(new java.math.BigDecimal("60.00"))),
                        eq(3),
                        any()))
                .thenReturn(ExpedienteDeSocioWebTest.vista())
                .thenThrow(new ErrorDeSocio(422, "AP-CU143-14", "no cumple", java.util.Map.of()));
        String ruta = "/socios/expedientes/" + SOCIO + "/beneficiarios";
        mvc.perform(operador(con(put("/socios/expedientes/" + SOCIO + "/beneficiarios"), BENEFICIARIOS)))
                .andExpect(status().isOk());
        mvc.perform(operador(con(put(ruta), BENEFICIARIOS)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-14"));
        mvc.perform(operador(con(put(ruta), BENEFICIARIOS.replace("PARTICIPACION", "AMISTAD"))))
                .andExpect(status().isBadRequest());
        mvc.perform(portal(con(put("/socios/expedientes/" + SOCIO + "/beneficiarios"), BENEFICIARIOS)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("enviar a revisión: 200; incompleto 409 con lo que falta; portal 403")
    void revision() throws Exception {
        when(cargar.enviarARevision(eq(SOCIO), anyInt(), any()))
                .thenReturn(ExpedienteDeSocioWebTest.vista())
                .thenThrow(new ErrorDeSocio(
                        409, "AP-CU143-05", "falta", java.util.Map.of("faltantes", List.of("DOCUMENTO_NIT"))));
        mvc.perform(operador(con(post("/socios/expedientes/" + SOCIO + "/revision"), "{\"version\":3}")))
                .andExpect(status().isOk());
        mvc.perform(operador(con(post("/socios/expedientes/" + SOCIO + "/revision"), "{\"version\":3}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detalle.faltantes[0]").value("DOCUMENTO_NIT"));
        mvc.perform(portal(con(post("/socios/expedientes/" + SOCIO + "/revision"), "{\"version\":3}")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("paquetes: el operador los lista, crea y edita; el portal no los administra (403); sin sesión 401")
    void administrarPaquetes() throws Exception {
        when(paquetes.listar(any())).thenReturn(List.of(paquete()));
        when(paquetes.categorias(any())).thenReturn(List.of(new PaqueteDeSocio.Categoria("HOGAR", "Hogar")));
        when(paquetes.crear(any(), anyString(), any())).thenReturn(paquete());
        when(paquetes.editar(any(), any())).thenThrow(ErrorDeSocio.versionVieja("AP-CU165-02"));
        mvc.perform(operador(get("/socios/paquetes")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].codigo").value("PRUEBA"))
                .andExpect(jsonPath("$.items[0].negocios").value(2))
                .andExpect(jsonPath("$.categoriasDisponibles[0].nombre").value("Hogar"));
        mvc.perform(operador(con(post("/socios/paquetes"), PAQUETE_NUEVO))).andExpect(status().isCreated());
        mvc.perform(operador(con(post("/socios/paquetes"), PAQUETE_NUEVO.replace(":5,", ":0,"))))
                .andExpect(status().isBadRequest());
        mvc.perform(operador(con(patch("/socios/paquetes/" + PAQUETE), PAQUETE_EDITADO)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU165-02"));
        mvc.perform(portal(get("/socios/paquetes"))).andExpect(status().isForbidden());
        mvc.perform(portal(con(post("/socios/paquetes"), PAQUETE_NUEVO))).andExpect(status().isForbidden());
        mvc.perform(portal(con(patch("/socios/paquetes/" + PAQUETE), PAQUETE_EDITADO)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/socios/paquetes")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("el paquete de un negocio: el suyo 200, el ajeno 404; habilitarlo es del operador (portal 403)")
    void paqueteDelNegocio() throws Exception {
        var vigente = new PaqueteDeSocio.Vigente(
                paquete(), OffsetDateTime.of(2026, 12, 25, 12, 0, 0, 0, ZoneOffset.UTC), 1, 2);
        when(paquetes.ver(eq(SOCIO), any(), eq(false))).thenReturn(vigente).thenThrow(ErrorDeSocio.noEncontrado());
        when(paquetes.habilitar(eq(SOCIO), eq(PAQUETE), any(), anyString(), any()))
                .thenReturn(vigente)
                .thenThrow(ErrorDeSocio.conflicto("AP-CU165-04", "sin aprobar"));
        mvc.perform(portal(get("/socios/" + SOCIO + "/paquete")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uso.productos").value(1))
                .andExpect(jsonPath("$.uso.usuarios").value(2));
        mvc.perform(portal(get("/socios/" + SOCIO + "/paquete"))).andExpect(status().isNotFound());
        mvc.perform(operador(con(put("/socios/" + SOCIO + "/paquete"), HABILITAR)))
                .andExpect(status().isOk());
        mvc.perform(operador(con(put("/socios/" + SOCIO + "/paquete"), HABILITAR)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU165-04"));
        mvc.perform(portal(con(put("/socios/" + SOCIO + "/paquete"), HABILITAR)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName(
            "reenviar la invitación: 200 con su estado; usuario de otro negocio 404; sin sesión 401; un participante 403")
    void reenviar() throws Exception {
        when(usuarios.reenviar(eq(SOCIO), eq(REP), anyString(), any(), eq(false)))
                .thenReturn(UsuariosDelSocioWebTest.usuario("VENTAS", "ACTIVO"))
                .thenThrow(ErrorDeSocio.noEncontrado());
        String ruta = "/socios/" + SOCIO + "/usuarios/" + REP + "/reenvio";
        mvc.perform(portal(post("/socios/" + SOCIO + "/usuarios/" + REP + "/reenvio")
                        .header("Idempotency-Key", UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceso").exists());
        mvc.perform(portal(post("/socios/" + SOCIO + "/usuarios/" + REP + "/reenvio")
                        .header("Idempotency-Key", UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mvc.perform(post(ruta).header("Idempotency-Key", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mvc.perform(post(ruta).header("Idempotency-Key", UUID.randomUUID()).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("un cuerpo inválido no llega al caso de uso")
    void invalidos() throws Exception {
        mvc.perform(operador(con(put("/socios/" + SOCIO + "/paquete"), "{}"))).andExpect(status().isBadRequest());
        mvc.perform(operador(con(patch("/socios/expedientes/" + SOCIO), EDICION.replace("1234567", "abc"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(paquetes, cargar);
    }
}
