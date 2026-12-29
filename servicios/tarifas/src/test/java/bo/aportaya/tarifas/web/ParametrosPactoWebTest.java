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

/** CU-132 · el pacto de la lectura del parametro vigente con sus consumidores. */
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
class ParametrosPactoWebTest {

    private static final UUID VERSION = UUID.fromString("c1320000-0000-4000-8000-000000000002");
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
