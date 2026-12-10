package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.aplicacion.IngresoPropioDeReclamo;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * H3.S7.M1 · La persona reclama un error propio: {@code POST /reclamos/propios}.
 *
 * <p>Tres niveles del contrato (regla 65 no aplica: el caso de uso es real, aca esta mockeado solo
 * para aislar la ruta; lo que hace contra la base vive en {@code CU52ReclamoPropioTest}):
 * correcto (201, la persona sale del token), limite (monto con y sin moneda, solo lo obligatorio) e
 * invalido (sin permiso, sin token, campo de mas, categoria fuera del catalogo, monto mal formado).
 */
@PruebaWeb(ReclamosController.class)
class ReclamoPropioWebTest {

    private static final UUID RECLAMO = UUID.fromString("a3000000-0000-4000-8000-0000000000e1");
    private static final String CLAVE = "a3000000-0000-4000-8000-0000000000fe";
    private static final OffsetDateTime PLAZO = OffsetDateTime.of(2026, 12, 20, 23, 59, 0, 0, ZoneOffset.UTC);
    private static final String CUERPO =
            "{\"categoria\":\"SERVICIO\",\"producto\":\"REPUTACION\",\"descripcion\":\"Mi calificacion no refleja mis pagos.\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private IngresoPropioDeReclamo ingresoPropio;

    private static RequestPostProcessor participante() {
        return Sesiones.de(Sesiones.USUARIO, "PARTICIPANTE", "PARTICIPANTE");
    }

    private void cuPuedeIngresar() {
        when(ingresoPropio.ingresar(any(), any()))
                .thenReturn(new IngresoPropioDeReclamo.SalidaDeIngreso(
                        new CU52AtenderReclamo.SalidaReclamo(RECLAMO, "REC-2026-ab12cd34", PLAZO, 5, "INGRESADO"),
                        false));
    }

    @Test
    @DisplayName("201 (correcto): la persona del reclamo es la del token, por el punto de la app")
    void ingresaConLaPersonaDelToken() throws Exception {
        cuPuedeIngresar();

        mvc.perform(post("/reclamos/propios")
                        .with(participante())
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reclamoId").value(RECLAMO.toString()))
                .andExpect(jsonPath("$.estado").value("INGRESADO"))
                .andExpect(jsonPath("$.diasHabilesPlazo").value(5));

        verify(ingresoPropio)
                .ingresar(
                        eq(new CU52AtenderReclamo.EntradaReclamo(
                                Sesiones.USUARIO,
                                "PR-APP",
                                "SERVICIO",
                                "REPUTACION",
                                null,
                                "Mi calificacion no refleja mis pagos.",
                                "APP",
                                null)),
                        any());
    }

    @Test
    @DisplayName("200 (limite): el reintento del mismo envio devuelve el mismo reclamo, no abre otro")
    void reintento() throws Exception {
        when(ingresoPropio.ingresar(any(), any()))
                .thenReturn(new IngresoPropioDeReclamo.SalidaDeIngreso(
                        new CU52AtenderReclamo.SalidaReclamo(RECLAMO, "REC-2026-ab12cd34", PLAZO, 5, "INGRESADO"),
                        true));

        mvc.perform(post("/reclamos/propios")
                        .with(participante())
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reclamoId").value(RECLAMO.toString()));
    }

    @Test
    @DisplayName("201 (limite): un monto con su moneda viaja como decimal exacto, no como double")
    void montoConMoneda() throws Exception {
        cuPuedeIngresar();

        mvc.perform(
                        post("/reclamos/propios")
                                .with(participante())
                                .header("Idempotency-Key", CLAVE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"categoria\":\"COMISION\",\"producto\":\"APORTE\",\"descripcion\":\"Cobro de mas.\",\"montoReclamado\":\"18.10\",\"moneda\":\"BOB\"}"))
                .andExpect(status().isCreated());

        verify(ingresoPropio)
                .ingresar(
                        eq(new CU52AtenderReclamo.EntradaReclamo(
                                Sesiones.USUARIO,
                                "PR-APP",
                                "COMISION",
                                "APORTE",
                                new BigDecimal("18.10"),
                                "Cobro de mas.",
                                "APP",
                                "BOB")),
                        any());
    }

    @Test
    @DisplayName("422 AP-CU52-08 (invalido): un monto sin moneda no llega al caso de uso (A-7)")
    void montoSinMoneda() throws Exception {
        mvc.perform(
                        post("/reclamos/propios")
                                .with(participante())
                                .header("Idempotency-Key", CLAVE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"categoria\":\"COMISION\",\"producto\":\"APORTE\",\"descripcion\":\"x\",\"montoReclamado\":\"18.10\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU52-08"));
        verifyNoInteractions(ingresoPropio);
    }

    @Test
    @DisplayName(
            "400 (invalido): la persona no se elige en el cuerpo, la categoria sale del catalogo y el monto es decimal")
    void cuerpoInvalido() throws Exception {
        String[] cuerpos = {
            "{\"categoria\":\"SERVICIO\",\"producto\":\"X\",\"descripcion\":\"x\",\"usuarioId\":\"" + RECLAMO + "\"}",
            "{\"categoria\":\"INVENTADA\",\"producto\":\"X\",\"descripcion\":\"x\"}",
            "{\"categoria\":\"SERVICIO\",\"producto\":\"X\",\"descripcion\":\"\"}",
            "{\"categoria\":\"COMISION\",\"producto\":\"X\",\"descripcion\":\"x\",\"montoReclamado\":\"1e3\",\"moneda\":\"BOB\"}",
        };
        for (String c : cuerpos) {
            mvc.perform(post("/reclamos/propios")
                            .with(participante())
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(c))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(ingresoPropio);
    }

    @Test
    @DisplayName("403 / 401 (autorizacion negativa): sin PARTICIPANTE o sin token no se ingresa nada")
    void autorizacionNegativa() throws Exception {
        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.como("PUNTO_RECLAMO", "RECLAMO_VER", "RECLAMO_ATENDER"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/reclamos/propios")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(ingresoPropio);
    }
}
