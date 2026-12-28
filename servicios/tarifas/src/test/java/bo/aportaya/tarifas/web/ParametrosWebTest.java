package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU132RegistroDeParametros;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.dominio.VersionDelParametro;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * CU-132 en el borde: quien propone y quien aprueba salen de su token, la segunda firma es de otra persona y el
 * contrato no acepta identidades ni valores fuera del patrón decimal. Matriz negativa: misma persona, rol insuficiente, sin
 * token, campo no declarado. Datos sintéticos.
 */
@PruebaWeb(TarifasController.class)
@Import(ParametrosWeb.class)
@MockitoBean(
        types = {
            ConsultarCostosDeProveedor.class,
            ConsultarTarifarioVigente.class,
            ConsultarTarifarios.class,
            CU34PublicarTarifario.class,
            CU35CerrarLiquidacion.class,
            CU36ResolverPrecio.class,
        })
class ParametrosWebTest {

    private static final UUID VERSION = UUID.fromString("c1320000-0000-4000-8000-000000000002");
    private static final String CLAVE = "c1320000-0000-4000-8000-0000000000ff";
    private static final String PERMISO = "TARIFARIO_ADMINISTRAR";
    private static final String DECIDIR = "TARIFARIO_PARAMETRO_DECIDIR";
    private static final String CUERPO =
            """
            {"valor":"5","vigenteDesde":"2026-12-01T00:00:00Z",
             "procedencia":{"fuente":"Acta sintética","referencia":"REF-PRUEBA-1","fecha":"2026-11-20"}}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PropuestasWeb propuestasWeb;

    @MockitoBean
    private CU132RegistroDeParametros cu132;

    private static VersionDelParametro version(String estado) {
        return new VersionDelParametro(
                VERSION,
                UUID.randomUUID(),
                "DIAS_DE_GRACIA",
                Optional.empty(),
                new BigDecimal("5.000000"),
                Optional.empty(),
                OffsetDateTime.parse("2026-12-01T00:00:00Z"),
                "Acta sintética",
                "REF-PRUEBA-1",
                LocalDate.parse("2026-11-20"),
                Sesiones.USUARIO,
                // Solo una version APROBADA tiene segunda firma; pendiente o rechazada, ninguna.
                "APROBADA".equals(estado) ? Optional.of(Sesiones.OTRO_USUARIO) : Optional.empty(),
                estado);
    }

    private ResultActions proponer(RequestPostProcessor quien, String cuerpo) throws Exception {
        return mvc.perform(post("/tarifas/parametros/{c}/versiones", "DIAS_DE_GRACIA")
                .with(quien)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private ResultActions aprobar(RequestPostProcessor quien) throws Exception {
        return mvc.perform(post("/tarifas/parametros/versiones/{v}/aprobacion", VERSION)
                .with(quien)
                .header("Idempotency-Key", CLAVE));
    }

    @Test
    @DisplayName("Correcto · propone con su token: 201, valor como cadena decimal, quien propuso y aprobador nulo")
    void propone() throws Exception {
        when(cu132.proponer(eq("DIAS_DE_GRACIA"), any(), eq(UUID.fromString(CLAVE)), any()))
                .thenReturn(version("PROPUESTA"));

        proponer(Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO), CUERPO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor").value("5.000000"))
                .andExpect(jsonPath("$.estado").value("PROPUESTA"))
                .andExpect(jsonPath("$.propuestoPor").value(Sesiones.USUARIO.toString()))
                .andExpect(jsonPath("$.aprobadoPor").isEmpty());
    }

    @Test
    @DisplayName("Correcto · el historial trae quien propuso y quien aprobo cada version (nulo si rechazada)")
    void historial() throws Exception {
        when(cu132.historial(eq("DIAS_DE_GRACIA"), any()))
                .thenReturn(java.util.List.of(version("APROBADA"), version("RECHAZADA")));

        mvc.perform(get("/tarifas/parametros/{codigo}/versiones", "DIAS_DE_GRACIA")
                        .with(Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("APROBADA"))
                .andExpect(jsonPath("$[1].estado").value("RECHAZADA"))
                .andExpect(jsonPath("$[0].propuestoPor").value(Sesiones.USUARIO.toString()))
                .andExpect(jsonPath("$[0].aprobadoPor").value(Sesiones.OTRO_USUARIO.toString()))
                .andExpect(jsonPath("$[1].propuestoPor").value(Sesiones.USUARIO.toString()))
                .andExpect(jsonPath("$[1].aprobadoPor").isEmpty());
    }

    @Test
    @DisplayName("Inválido · un proponente en el cuerpo es un campo no declarado (400) y no se registra nada")
    void identidadEnElCuerpo() throws Exception {
        proponer(
                        Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO),
                        CUERPO.replace("{\"valor\"", "{\"propuestoPor\":\"" + Sesiones.OTRO_USUARIO + "\",\"valor\""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu132);
    }

    @Test
    @DisplayName("Inválido · el valor con más de 6 decimales o negativo se rechaza en el borde (400)")
    void valorNoDecimalExacto() throws Exception {
        var quien = Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", PERMISO);
        proponer(quien, CUERPO.replace("\"5\"", "\"0.1234567\"")).andExpect(status().isBadRequest());
        proponer(quien, CUERPO.replace("\"5\"", "\"-1\"")).andExpect(status().isBadRequest());
        verifyNoInteractions(cu132);
    }

    @Test
    @DisplayName("Correcto · otra persona, con su token, aprueba (200) y la respuesta nombra a las dos")
    void otraPersonaAprueba() throws Exception {
        when(cu132.propuestaPor(eq(VERSION), any())).thenReturn(Sesiones.USUARIO);
        when(cu132.aprobar(eq(VERSION), any())).thenReturn(version("APROBADA"));

        aprobar(Sesiones.enSesion(Sesiones.OTRO_USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", DECIDIR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADA"))
                .andExpect(jsonPath("$.propuestoPor").value(Sesiones.USUARIO.toString()))
                .andExpect(jsonPath("$.aprobadoPor").value(Sesiones.OTRO_USUARIO.toString()));
    }

    @Test
    @DisplayName("Inválido · quien propuso no aprueba lo suyo, ni desde otra sesión (422 AP-CU132-03)")
    void mismaPersonaNoAprueba() throws Exception {
        when(cu132.propuestaPor(eq(VERSION), any())).thenReturn(Sesiones.USUARIO);

        aprobar(Sesiones.enSesion(Sesiones.USUARIO, UUID.randomUUID(), "ADMIN_PLATAFORMA", DECIDIR))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU132-03"));
        verify(cu132, never()).aprobar(any(), any());
    }

    @Test
    @DisplayName("Inválido · un token sin sesión no firma ninguno de los dos actos (401)")
    void tokenSinSesion() throws Exception {
        proponer(Sesiones.como("ADMIN_PLATAFORMA", PERMISO), CUERPO).andExpect(status().isUnauthorized());
        verify(cu132, never()).proponer(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · rol insuficiente recibe 403 en las tres rutas")
    void sinPermiso() throws Exception {
        mvc.perform(get("/tarifas/parametros").with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(get("/tarifas/parametros/{codigo}/versiones", "DIAS_DE_GRACIA")
                        .with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        proponer(Sesiones.sinPermisos(), CUERPO).andExpect(status().isForbidden());
        aprobar(Sesiones.comoOtro("ADMIN_PLATAFORMA", "TARIFARIO_PUBLICAR")).andExpect(status().isForbidden());
        aprobar(Sesiones.comoOtro("FINANCE_MANAGER", PERMISO)).andExpect(status().isForbidden());
        proponer(Sesiones.comoOtro("CONTABILIDAD", DECIDIR), CUERPO).andExpect(status().isForbidden());
        verifyNoInteractions(cu132);
    }

    @Test
    @DisplayName("Inválido · sin token recibe 401")
    void sinToken() throws Exception {
        mvc.perform(get("/tarifas/parametros")).andExpect(status().isUnauthorized());
        mvc.perform(get("/tarifas/parametros/{codigo}/versiones", "DIAS_DE_GRACIA"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/tarifas/parametros/versiones/{v}/aprobacion", VERSION)
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu132);
    }

    @Test
    @DisplayName("Inválido · proponer una versión de un parámetro exige TARIFARIO_ADMINISTRAR: otro permiso recibe 403")
    void proponerSinPermiso() throws Exception {
        proponer(Sesiones.como("PARTICIPANTE", "TARIFARIO_PUBLICAR"), "{}").andExpect(status().isForbidden());
        verifyNoInteractions(cu132);
    }

    // ---- F3.S8.M2 · lectura entre servicios: GET /tarifas/parametros/{codigo}/vigente ----

    @Test
    @DisplayName("Correcto · SERVICIO_GARANTIA y SERVICIO_ENTREGAS leen la version vigente, valor como cadena decimal")
    void vigenteParaLosServicios() throws Exception {
        when(cu132.vigentesDe(eq("DIAS_DE_GRACIA"), any())).thenReturn(java.util.List.of(version("APROBADA")));

        for (String servicio : new String[] {"SERVICIO_GARANTIA", "SERVICIO_ENTREGAS"}) {
            mvc.perform(get("/tarifas/parametros/{c}/vigente", "DIAS_DE_GRACIA")
                            .with(Sesiones.como("PARTICIPANTE", servicio)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].codigo").value("DIAS_DE_GRACIA"))
                    .andExpect(jsonPath("$[0].valor").value("5.000000"))
                    .andExpect(jsonPath("$[0].estado").value("APROBADA"));
        }
    }

    @Test
    @DisplayName("Inválido · sin versión vigente: 422 con el código que falta, nunca una lista vacía")
    void vigenteSinCargar() throws Exception {
        when(cu132.vigentesDe(eq("TASA_DE_RECARGO"), any()))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(132, 6),
                        "El parámetro TASA_DE_RECARGO no tiene una versión aprobada en vigor."));

        mvc.perform(get("/tarifas/parametros/{c}/vigente", "TASA_DE_RECARGO")
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_GARANTIA")))
                .andExpect(status().isUnprocessableEntity());
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "Límite · {0} con {1} no lee el parámetro vigente: 403")
    @org.junit.jupiter.params.provider.CsvSource({
        "PARTICIPANTE, BILLETERA_VER",
        "ADMIN_PLATAFORMA, TARIFARIO_ADMINISTRAR",
        "OPERADOR, ENTREGA_EJECUTAR",
        "PARTICIPANTE, SERVICIO_GRUPOS"
    })
    void vigenteSoloServicios(String rol, String permiso) throws Exception {
        mvc.perform(get("/tarifas/parametros/{c}/vigente", "DIAS_DE_GRACIA").with(Sesiones.como(rol, permiso)))
                .andExpect(status().isForbidden());
        verify(cu132, never()).vigentesDe(any(), any());
    }

    @Test
    @DisplayName("Inválido · sin token: 401 y no se lee nada")
    void vigenteSinToken() throws Exception {
        mvc.perform(get("/tarifas/parametros/{c}/vigente", "DIAS_DE_GRACIA")).andExpect(status().isUnauthorized());
        verifyNoInteractions(cu132);
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "Pacto de contrato (productor) · {0}")
    @org.junit.jupiter.params.provider.CsvSource({
        "garantia-tarifas-parametro-vigente.json, SERVICIO_GARANTIA",
        "entregas-tarifas-parametro-vigente.json, SERVICIO_ENTREGAS"
    })
    void pactoConLosConsumidores(String archivo, String servicio) throws Exception {
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (p != null && !java.nio.file.Files.isRegularFile(p.resolve("contratos/pactos/" + archivo))) {
            p = p.getParent();
        }
        org.assertj.core.api.Assertions.assertThat(p).as("existe el pacto").isNotNull();
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pacto = json.readTree(java.nio.file.Files.readString(p.resolve("contratos/pactos/" + archivo)));
        when(cu132.vigentesDe(any(), any())).thenReturn(java.util.List.of(version("APROBADA")));
        for (var interaccion : pacto.get("interacciones")) {
            if (interaccion.get("respuesta").get("estado").asInt() != 200) {
                continue;
            }
            var cuerpo = mvc.perform(
                            get(interaccion.get("peticion").get("ruta").asText().replace("{codigo}", "DIAS_DE_GRACIA"))
                                    .with(Sesiones.como("PARTICIPANTE", servicio)))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            var real = json.readTree(cuerpo).get(0);
            for (var campo : interaccion.get("respuesta").get("campos")) {
                org.assertj.core.api.Assertions.assertThat(real.has(campo.asText()))
                        .as("el productor responde el campo %s que el consumidor espera", campo.asText())
                        .isTrue();
            }
        }
    }
}
