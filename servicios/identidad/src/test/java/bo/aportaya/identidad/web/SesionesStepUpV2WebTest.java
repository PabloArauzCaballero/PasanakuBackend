package bo.aportaya.identidad.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.EmitirAcceso;
import bo.aportaya.identidad.aplicacion.RenovarSesion;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * EJEC-13 · {@code POST /sesiones/desafios} con la atadura del step-up v2 (contrato step-up-jwt.md §v2): el controlador
 * pasa los cinco campos al caso de uso tal cual, el contrato rechaza lo mal formado con 400 y la atadura incoherente con
 * 422 AP-CU04-12, sin llegar al caso de uso. Vive aparte de {@link SesionesStepUpWebTest} por tamano.
 */
@PruebaWeb(
        value = SesionesController.class,
        properties = {
            "aportaya.acceso.intentos-maximos=5",
            "aportaya.acceso.duracion-bloqueo=PT15M",
            "aportaya.acceso.vigencia-sesion=PT15M",
        })
@org.springframework.context.annotation.Import({CookieDeRefresco.class, ModuloDeMontoEstricto.class})
class SesionesStepUpV2WebTest {

    private static final String ENTREGA = "eeeeeeee-0000-4000-8000-000000000022";
    private static final String CUENTA = "cccccccc-0000-4000-8000-000000000018";

    /** R10-26 · P-25: un acto de entregas sin plata, con su recurso y sin monto ni moneda. */
    private static String sinMonto(String audiencia, String acto, String recurso) {
        return "{\"proposito\":\"ADMIN\",\"audiencia\":\"" + audiencia + "\",\"acto\":\"" + acto + "\""
                + (recurso == null ? "" : ",\"recurso\":\"" + recurso + "\"") + "}";
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU04Autenticar cu04;

    @MockitoBean
    private EmitirAcceso emitirAcceso;

    @MockitoBean
    private RenovarSesion renovarSesion;

    @MockitoBean
    private CU04StepUp cu04StepUp;

    private static String cuerpo(String audiencia, String acto, String monto, String moneda) {
        return "{\"proposito\":\"ADMIN\",\"audiencia\":\"" + audiencia + "\",\"acto\":\"" + acto + "\",\"recurso\":\""
                + ENTREGA + "\",\"monto\":\"" + monto + "\",\"moneda\":\"" + moneda + "\"}";
    }

    private org.springframework.test.web.servlet.ResultActions abrir(String json) throws Exception {
        return mvc.perform(post("/sesiones/desafios")
                .with(bo.aportaya.plataforma.pruebas.web.Sesiones.como("BACKOFFICE"))
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    @DisplayName("EJEC-13 · 201: el operador abre un desafio atado y el caso de uso recibe la atadura exacta")
    @SuppressWarnings("unchecked")
    void abreUnDesafioAtado() throws Exception {
        var desafio = UUID.fromString("cccccccc-0000-4000-8000-000000000013");
        when(cu04StepUp.abrir(eq("ADMIN"), any(Optional.class), any()))
                .thenReturn(new CU04StepUp.Desafio(desafio, Instant.parse("2026-12-02T12:05:00Z")));

        abrir(cuerpo("aportaya-entregas", "AUTORIZAR_ENTREGA", "1500.00", "BOB"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desafioId").value(desafio.toString()));

        ArgumentCaptor<Optional<AtaduraDeEvidencia>> atadura = ArgumentCaptor.forClass(Optional.class);
        verify(cu04StepUp).abrir(eq("ADMIN"), atadura.capture(), any());
        assertThat(atadura.getValue())
                .contains(new AtaduraDeEvidencia(
                        "aportaya-entregas",
                        "AUTORIZAR_ENTREGA",
                        UUID.fromString(ENTREGA),
                        new BigDecimal("1500.00"),
                        Moneda.BOB));
    }

    @Test
    @DisplayName("REV-13 M1 · 403: un PARTICIPANTE no obtiene evidencia de operador (ADMIN), atada o no")
    void participanteNoPideAdmin() throws Exception {
        for (String json : new String[] {
            cuerpo("aportaya-entregas", "AUTORIZAR_ENTREGA", "6000.00", "BOB"), "{\"proposito\":\"ADMIN\"}"
        }) {
            mvc.perform(post("/sesiones/desafios")
                            .with(bo.aportaya.plataforma.pruebas.web.Sesiones.como("PARTICIPANTE"))
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        }
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("REV-13 B2 · 400: el monto como NUMERO JSON se rechaza aunque su texto cumpla el patron")
    void montoNumericoEs400() throws Exception {
        for (String monto : new String[] {"6000.00", "6000.10", "0", "true"}) {
            abrir("{\"proposito\":\"ADMIN\",\"audiencia\":\"aportaya-entregas\",\"acto\":\"AUTORIZAR_ENTREGA\","
                            + "\"recurso\":\"" + ENTREGA + "\",\"monto\":" + monto + ",\"moneda\":\"BOB\"}")
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("REV-13 M1 · 403 por cada acto: un PARTICIPANTE no obtiene evidencia de ninguno de los 28 actos")
    void participanteNoPideNingunActo() throws Exception {
        String[] entregas = {"AUTORIZAR_ENTREGA", "EMITIR_DESEMBOLSO", "ANULAR_DESEMBOLSO"};
        String[] nucleo = {"APROBAR_RETIRO", "RECHAZAR_RETIRO"};
        int n = 0;
        for (String acto : entregas) {
            n += participante(cuerpo("aportaya-entregas", acto, "6000.00", "BOB"));
        }
        for (String acto : nucleo) {
            n += participante(cuerpo("aportaya-nucleo-financiero", acto, "6000.00", "BOB"));
        }
        n += participante(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", CUENTA));
        n += participante(sinMonto("aportaya-notificaciones", "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", CUENTA));
        for (var acto : bo.aportaya.identidad.dominio.ActoDeGobierno.values()) {
            String recurso = acto.conRecurso() ? ",\"recurso\":\"" + ENTREGA + "\"" : "";
            n += participante("{\"proposito\":\"ADMIN\",\"audiencia\":\"aportaya-identidad\",\"acto\":\"" + acto.name()
                    + "\"" + recurso + "}");
        }
        assertThat(n).isEqualTo(28);
        verifyNoInteractions(cu04StepUp);
    }

    private int participante(String json) throws Exception {
        mvc.perform(post("/sesiones/desafios")
                        .with(bo.aportaya.plataforma.pruebas.web.Sesiones.como("PARTICIPANTE"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-SEG-01"));
        return 1;
    }

    @Test
    @DisplayName("EJEC-13 · 400: monto sin dos decimales o con signo, moneda o audiencia fuera del contrato")
    void malFormadoEs400() throws Exception {
        abrir(cuerpo("aportaya-entregas", "AUTORIZAR_ENTREGA", "1500", "BOB")).andExpect(status().isBadRequest());
        abrir(cuerpo("aportaya-entregas", "AUTORIZAR_ENTREGA", "-1.00", "BOB")).andExpect(status().isBadRequest());
        abrir(cuerpo("aportaya-entregas", "AUTORIZAR_ENTREGA", "1500.00", "EUR"))
                .andExpect(status().isBadRequest());
        abrir(cuerpo("aportaya-grupos", "AUTORIZAR_ENTREGA", "1500.00", "BOB")).andExpect(status().isBadRequest());
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("EJEC-13 · 422 AP-CU04-12: atadura a medias o un acto de otra audiencia no llegan al caso de uso")
    void ataduraIncoherenteEs422() throws Exception {
        abrir("{\"proposito\":\"ADMIN\",\"acto\":\"AUTORIZAR_ENTREGA\",\"monto\":\"1500.00\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        abrir(cuerpo("aportaya-nucleo-financiero", "AUTORIZAR_ENTREGA", "1500.00", "BOB"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        abrir(cuerpo("aportaya-garantia", "AUTORIZAR_ENTREGA", "1500.00", "BOB"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("R10-26 · 201: el operador abre el desafio de P-25 (VERIFICAR_CUENTA_DESTINO, la cuenta, sin monto)")
    @SuppressWarnings("unchecked")
    void abreElDesafioDeP25() throws Exception {
        var desafio = UUID.fromString("cccccccc-0000-4000-8000-000000000025");
        when(cu04StepUp.abrir(eq("ADMIN"), any(Optional.class), any()))
                .thenReturn(new CU04StepUp.Desafio(desafio, Instant.parse("2026-12-02T12:05:00Z")));

        abrir(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", CUENTA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desafioId").value(desafio.toString()));

        ArgumentCaptor<Optional<AtaduraDeEvidencia>> atadura = ArgumentCaptor.forClass(Optional.class);
        verify(cu04StepUp).abrir(eq("ADMIN"), atadura.capture(), any());
        assertThat(atadura.getValue())
                .contains(new AtaduraDeEvidencia(
                        "aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", UUID.fromString(CUENTA), null, null));
    }

    @Test
    @DisplayName(
            "R10-26 · 422 AP-CU04-12: P-25 con monto, sin recurso o recurso vacio; otro acto de entregas sin monto")
    void p25IncoherenteEs422() throws Exception {
        abrir("{\"proposito\":\"ADMIN\",\"audiencia\":\"aportaya-entregas\",\"acto\":\"VERIFICAR_CUENTA_DESTINO\","
                        + "\"recurso\":\"" + CUENTA + "\",\"monto\":\"0.00\",\"moneda\":\"BOB\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        abrir(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        // Recurso vacio: el contrato lo declara uuid y Jackson lo lee como ausente; el dominio lo rechaza igual.
        abrir(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        for (String acto : new String[] {"AUTORIZAR_ENTREGA", "EMITIR_DESEMBOLSO", "ANULAR_DESEMBOLSO"}) {
            abrir(sinMonto("aportaya-entregas", acto, CUENTA))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        }
        abrir(sinMonto("aportaya-nucleo-financiero", "VERIFICAR_CUENTA_DESTINO", CUENTA))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("R10-26 · 400: acto desconocido o recurso que no es UUID quedan fuera del contrato")
    void p25MalFormadoEs400() throws Exception {
        abrir(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA", CUENTA)).andExpect(status().isBadRequest());
        abrir(sinMonto("aportaya-entregas", "VERIFICAR_CUENTA_DESTINO", "la-cuenta"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu04StepUp);
    }

    @Test
    @DisplayName("E6 · 201 con el acto de notificaciones; con otra audiencia, 422")
    @SuppressWarnings("unchecked")
    void cambiarProveedorDeMensajeria() throws Exception {
        when(cu04StepUp.abrir(eq("ADMIN"), any(Optional.class), any()))
                .thenReturn(new CU04StepUp.Desafio(UUID.fromString(CUENTA), Instant.parse("2026-12-25T12:05:00Z")));
        abrir(sinMonto("aportaya-notificaciones", "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", CUENTA))
                .andExpect(status().isCreated());
        abrir(sinMonto("aportaya-entregas", "CAMBIAR_PROVEEDOR_DE_MENSAJERIA", CUENTA))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU04-12"));
    }
}
