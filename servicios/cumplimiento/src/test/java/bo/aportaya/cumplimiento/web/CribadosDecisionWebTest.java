package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CU-143 (E7) · decidir una coincidencia por HTTP: los cuatro ojos, el pedido de datos y la liberacion de una confirmada, con
 * su matriz negativa. Los casos de uso son dobles declarados; contra la base, {@code cribados/CU143DecidirCoincidenciaTest}.
 */
@PruebaWeb(CribadosController.class)
class CribadosDecisionWebTest {

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas salidas;

    @MockitoBean
    private bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas controlDePersonas;

    @MockitoBean
    private bo.aportaya.cumplimiento.web.CribadosDePersonasWeb personasWeb;

    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-000000000001";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID CRIBADO = UUID.fromString("00000000-0000-4000-8000-0000000000cc");
    private static final String RESOLUCION =
            "{\"decision\":\"DESCARTADA\",\"fundamento\":\"homonimo sin relacion\",\"evidencia\":\"cedula revisada\"}";
    private static final OffsetDateTime CREADO = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU143CribarContraparte cribar;

    @MockitoBean
    private CU143ConsultarCribado consultar;

    @MockitoBean
    private CU143DecidirCoincidencia decidir;

    private static FichaDeCribado ficha(String resultado, int coincidencias, OffsetDateTime resuelto) {
        return new FichaDeCribado(
                CRIBADO,
                "PERSONA_JURIDICA",
                SOCIO,
                resultado,
                coincidencias,
                "DOBLE-DECLARADO-A2-11",
                true,
                resuelto,
                CREADO,
                null);
    }

    private static MockHttpServletRequestBuilder resolverCon(String cuerpo) {
        return post("/cribados/" + CRIBADO + "/resolucion")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName("el oficial resuelve: 200 con DESCARTADA y resueltoEn; el fundamento no vuelve en la respuesta")
    void resolver200() throws Exception {
        when(decidir.resolver(eq(CRIBADO), eq("DESCARTADA"), any(), any(), any()))
                .thenReturn(Optional.of(ficha("DESCARTADA", 1, CREADO.plusHours(1))));

        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("DESCARTADA"))
                .andExpect(jsonPath("$.resueltoEn").exists())
                .andExpect(content().string(Matchers.not(Matchers.containsString("homonimo"))));
    }

    @Test
    @DisplayName("cuatro ojos: quien intervino recibe 403 AP-CU143-18; si no se sabe, 503 con Retry-After")
    void cuatroOjos() throws Exception {
        when(decidir.resolver(any(), any(), any(), any(), any())).thenThrow(new CU143DecidirCoincidencia.Intervino());
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-18"));
        Mockito.reset(decidir);
        when(decidir.resolver(any(), any(), any(), any(), any()))
                .thenThrow(new CU143DecidirCoincidencia.NoSeSupoQuienIntervino());
        mvc.perform(resolverCon(RESOLUCION).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-08"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Retry-After", "30"));
    }

    @Test
    @DisplayName(
            "pedir datos: el oficial 200; fuera de la lista, sin datos o sin motivo 400; otro rol 403; sin sesión 401")
    void pedirDatos() throws Exception {
        String valido = "{\"datos\":[\"DOMICILIO\"],\"fundamento\":\"Falta comparar el domicilio\"}";
        when(decidir.pedirDatos(eq(CRIBADO), eq(java.util.List.of("DOMICILIO")), any(), any()))
                .thenReturn(Optional.of(ficha("COINCIDENCIA_POTENCIAL", 1, null)));
        mvc.perform(pedirDatosCon(valido).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("COINCIDENCIA_POTENCIAL"));
        Mockito.clearInvocations(decidir);
        for (String invalido : new String[] {
            "{\"datos\":[],\"fundamento\":\"Falta comparar el domicilio\"}",
            "{\"datos\":[\"PORQUE_ESTA_EN_LA_LISTA\"],\"fundamento\":\"Falta comparar el domicilio\"}",
            "{\"datos\":[\"DOMICILIO\"]}"
        }) {
            mvc.perform(pedirDatosCon(invalido).with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER")))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(pedirDatosCon(valido).with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(pedirDatosCon(valido)).andExpect(status().isUnauthorized());
        verifyNoInteractions(cribar);
        Mockito.verify(decidir, Mockito.never()).pedirDatos(any(), any(), any(), any());
    }

    private static MockHttpServletRequestBuilder pedirDatosCon(String cuerpo) {
        return post("/cribados/" + CRIBADO + "/pedidos-de-datos")
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
    }

    @Test
    @DisplayName(
            "liberar una confirmada: 200 al oficial, 403 AP-CU143-18 si es parte del negocio; 400 sin motivo, 403 a los demas y 401 sin sesion")
    void liberar() throws Exception {
        String cuerpo = "{\"fundamento\":\"Resolucion judicial sintetica\",\"evidencia\":\"Expediente 1\"}";
        var oficial = Sesiones.como("OFICIAL_CUMPLIMIENTO", "CRIBADO_RESOLVER");
        when(decidir.liberar(eq(CRIBADO), any(), any(), any()))
                .thenReturn(Optional.of(new FichaDeCribado(
                        CRIBADO,
                        "PERSONA_JURIDICA",
                        SOCIO,
                        "CONFIRMADA",
                        1,
                        "DOBLE-DECLARADO-A2-11",
                        true,
                        CREADO,
                        CREADO,
                        CREADO)))
                .thenThrow(new CU143DecidirCoincidencia.Intervino());
        java.util.function.Function<String, MockHttpServletRequestBuilder> pedido =
                c -> post("/cribados/{id}/liberacion", CRIBADO)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(c);
        mvc.perform(pedido.apply(cuerpo)).andExpect(status().isUnauthorized());
        for (var otro : java.util.List.of("SERVICIO_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES", "PARTICIPANTE")) {
            mvc.perform(pedido.apply(cuerpo).with(Sesiones.como(otro))).andExpect(status().isForbidden());
        }
        mvc.perform(pedido.apply("{\"fundamento\":\"corto\",\"evidencia\":\"Expediente 1\"}")
                        .with(oficial))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(decidir);
        mvc.perform(pedido.apply(cuerpo).with(oficial))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("CONFIRMADA"))
                .andExpect(jsonPath("$.liberadoEn").exists());
        mvc.perform(pedido.apply(cuerpo).with(oficial))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU143-18"));
    }

    @Test
    @DisplayName("freno de una contraparte: lo lee solo publicidad, sin cuál ni por qué; el resto 403 y sin sesión 401")
    void freno() throws Exception {
        when(consultar.frenada(eq(SOCIO), any())).thenReturn(true);
        mvc.perform(get("/cribados/contrapartes/{referenciaId}/freno", SOCIO)
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$.referenciaId").value(SOCIO.toString()))
                .andExpect(jsonPath("$.frenado").value(true));
        for (String otro :
                new String[] {"OFICIAL_CUMPLIMIENTO", "SERVICIO_NUCLEO_FINANCIERO", "PARTICIPANTE", "PORTAL_SOCIO"}) {
            mvc.perform(get("/cribados/contrapartes/{referenciaId}/freno", SOCIO)
                            .with(Sesiones.como(otro)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/cribados/contrapartes/{referenciaId}/freno", SOCIO)).andExpect(status().isUnauthorized());
    }
}
