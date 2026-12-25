package bo.aportaya.grupos.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-21 · {@code titular-para-cobro}: mitad productora del pacto {@code aportes-grupos-titular-para-cobro.json}, el mismo archivo
 * que lee {@code TitularParaCobroPorHttpTest} en `aportes`. Solo con {@code SERVICIO_APORTES} (regla 98.6).
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(types = bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class)
@org.springframework.context.annotation.Import(RespuestasAOtrosServicios.class)
class TitularParaCobroPactoWebTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CanjearInvitacion canjearInvitacion;

    @MockitoBean
    private CU20CrearGrupo cu20;

    @MockitoBean
    private CU59CalcularPlazo cu59;

    @MockitoBean
    private CU64TraspasarCupo cu64;

    @MockitoBean
    private CU65Retirarse cu65;

    @MockitoBean
    private CU68Postular cu68;

    @MockitoBean
    private CU68AceptarIngreso cu68Decision;

    @MockitoBean
    private InvitacionesWeb invitaciones;

    @MockitoBean
    private AdmisionDelGrupo admision;

    @MockitoBean
    private CU69Invitar cu69;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @MockitoBean
    private IntegrantesDelGrupo integrantesDelGrupo;

    @MockitoBean
    private GruposDeBackoffice gruposDeBackoffice;

    private static JsonNode pacto() throws java.io.IOException {
        java.nio.file.Path raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper()
                .readTree(java.nio.file.Files.readString(
                        raiz.resolve("contratos/pactos/aportes-grupos-titular-para-cobro.json")));
    }

    @Test
    @DisplayName("pacto · cada interaccion acordada con aportes responde el estado y el cuerpo exactos")
    void cumpleElPacto() throws Exception {
        for (JsonNode i : pacto().path("interacciones")) {
            JsonNode ejemplo = i.path("respuesta").path("ejemplo");
            when(consultas.titularParaCobro(any(), any(), any()))
                    .thenReturn(
                            ejemplo.isMissingNode()
                                    ? Optional.empty()
                                    : Optional.of(new Consultas.TitularParaCobro(
                                            UUID.fromString(
                                                    ejemplo.path("usuarioId").asText()),
                                            ejemplo.path("periodoAbierto").asBoolean(),
                                            new Consultas.Rotulo(
                                                    ejemplo.path("grupoNombre").asText(),
                                                    ejemplo.path("periodoNumero")
                                                            .asInt()))));
            String identidad = i.path("peticion").path("identidad").asText();
            var r = mvc.perform(
                    get(i.path("peticion").path("ruta").asText()).with(Sesiones.como("PARTICIPANTE", identidad)));
            r.andExpect(status().is(i.path("respuesta").path("estado").asInt()));
            if (!ejemplo.isMissingNode()) {
                r.andExpect(content().json(ejemplo.toString(), org.springframework.test.json.JsonCompareMode.STRICT));
            } else if (i.path("respuesta").path("estado").asInt() == 404) {
                r.andExpect(content().string(""));
            }
        }
    }

    @ParameterizedTest(name = "invalido · {0} con {1}: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, PARTICIPANTE",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "PARTICIPANTE, SERVICIO_GRUPOS",
        "ORGANIZADOR, BILLETERA_OPERAR",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void soloAportes(String rol, String permiso) throws Exception {
        mvc.perform(get(
                                "/grupos/participantes/{p}/periodos/{q}/titular-para-cobro",
                                UUID.randomUUID(),
                                UUID.randomUUID())
                        .with(Sesiones.como(rol, permiso)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(
                        "/grupos/participantes/{p}/periodos/{q}/titular-para-cobro",
                        UUID.randomUUID(),
                        UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/participantes/no-es/periodos/{q}/titular-para-cobro", UUID.randomUUID())
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_APORTES")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
