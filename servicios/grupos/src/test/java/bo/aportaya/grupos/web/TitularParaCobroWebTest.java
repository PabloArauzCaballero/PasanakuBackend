package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import bo.aportaya.grupos.infraestructura.TitularParaCobroRepositorio;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-21 · {@code consultarTitularParaCobro}: la mitad PRODUCTORA del pacto {@code aportes-grupos-titular-para-cobro.json}. La
 * consumidora es {@code TitularParaCobroPorHttpTest}, en aportes, sobre el mismo archivo.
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
class TitularParaCobroWebTest {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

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

    private static com.fasterxml.jackson.databind.JsonNode interaccion(String id) throws Exception {
        var p = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(p.resolve("contratos/pactos"))) {
            p = p.getParent();
        }
        for (var i : JSON.readTree(p.resolve("contratos/pactos/aportes-grupos-titular-para-cobro.json")
                        .toFile())
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new AssertionError("el pacto no tiene " + id);
    }

    private static String ruta(String id) throws Exception {
        return interaccion(id).at("/peticion/ruta").asText();
    }

    @ParameterizedTest(name = "correcto y limite · {0}: aportes recibe exactamente el ejemplo del pacto")
    @ValueSource(strings = {"periodo-abierto", "periodo-cancelado"})
    void cumpleElPacto(String id) throws Exception {
        var e = interaccion(id).at("/respuesta/ejemplo");
        when(consultas.titularParaCobro(
                        eq(UUID.fromString(e.path("participanteId").asText())),
                        eq(UUID.fromString(e.path("periodoId").asText())),
                        any()))
                .thenReturn(Optional.of(new TitularParaCobroRepositorio.TitularParaCobro(
                        UUID.fromString(e.path("usuarioId").asText()),
                        e.path("periodoAbierto").asBoolean(),
                        e.path("grupoNombre").asText(),
                        e.path("periodoNumero").asInt())));

        var cuerpo = mvc.perform(get(ruta(id)).with(Sesiones.como("PARTICIPANTE", "SERVICIO_APORTES")))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(JSON.readTree(cuerpo)).isEqualTo(e);
    }

    @Test
    @DisplayName("limite · ya no participa: 404 sin cuerpo")
    void yaNoParticipa() throws Exception {
        when(consultas.titularParaCobro(any(), any(), any())).thenReturn(Optional.empty());

        mvc.perform(get(ruta("ya-no-participa")).with(Sesiones.como("PARTICIPANTE", "SERVICIO_APORTES")))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @ParameterizedTest(name = "invalido · {0} con {1}: 403 y no se lee nada")
    @CsvSource({
        "PARTICIPANTE, BILLETERA_OPERAR",
        "ORGANIZADOR, GRUPO_ADMINISTRAR",
        "PARTICIPANTE, SERVICIO_GARANTIA",
        "PARTICIPANTE, SERVICIO_NUCLEO_FINANCIERO",
        "OPERADOR, ENTREGA_EJECUTAR"
    })
    void soloAportes(String rol, String permiso) throws Exception {
        mvc.perform(get("/grupos/participantes/" + UUID.randomUUID() + "/periodos/" + UUID.randomUUID()
                                + "/titular-para-cobro")
                        .with(Sesiones.como(rol, permiso)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(consultas);
    }

    @Test
    @DisplayName("invalido · sin token 401; un id mal formado 400; ninguno llega a la consulta")
    void sinTokenYMalFormado() throws Exception {
        mvc.perform(get(ruta("periodo-abierto"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/grupos/participantes/x/periodos/" + UUID.randomUUID() + "/titular-para-cobro")
                        .with(Sesiones.como("PARTICIPANTE", "SERVICIO_APORTES")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(consultas);
    }
}
