package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.aplicacion.CU36ResolverPrecio;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual.CargadaAMano;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual.Panorama;
import bo.aportaya.tarifas.aplicacion.ConsultarCostosDeProveedor;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarioVigente;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.dominio.CotizacionManual.Correccion;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Condicion 102 en el borde: dos personas con su token, permiso de Tesoreria y cuerpo validado. Datos sinteticos. */
@PruebaWeb(TarifasController.class)
@Import(CotizacionesDelDolarWeb.class)
@MockitoBean(
        types = {
            ParametrosWeb.class,
            ConsultarCostosDeProveedor.class,
            ConsultarTarifarioVigente.class,
            ConsultarTarifarios.class,
            CU34PublicarTarifario.class,
            CU35CerrarLiquidacion.class,
            CU36ResolverPrecio.class,
        })
class CotizacionesDelDolarWebTest {

    @MockitoBean
    private PropuestasWeb propuestasWeb;

    private static final UUID ID = UUID.fromString("c1020000-0000-4000-8000-000000000001");
    private static final String CLAVE = "c1020000-0000-4000-8000-0000000000ff";
    private static final String PERMISO = "TESORERIA_OPERAR";
    private static final String CUERPO =
            """
            {"fecha":"2026-12-24","bolivianosPorDolar":"6.97","fuenteNombre":"Boletin impreso","fuenteUrl":"https://ejemplo.invalid/b"}
            """;
    private static final String MOTIVO = "{\"motivo\":\"No coincide con el boletin\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CargarCotizacionManual cargar;

    private static CotizacionManual cotizacion(String estado) {
        boolean resuelta = !"PEDIDA".equals(estado);
        return new CotizacionManual(
                ID,
                LocalDate.parse("2026-12-24"),
                new BigDecimal("6.970000"),
                "Boletin impreso",
                "https://ejemplo.invalid/b",
                estado,
                Sesiones.USUARIO,
                OffsetDateTime.parse("2026-12-24T12:00:00Z"),
                resuelta ? Optional.of(Sesiones.OTRO_USUARIO) : Optional.empty(),
                resuelta ? Optional.of(OffsetDateTime.parse("2026-12-24T13:00:00Z")) : Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    private static CargadaAMano comparada(String estado) {
        return new CargadaAMano(cotizacion(estado), Optional.of(new BigDecimal("-42.40")), true);
    }

    /** Lo que se contesta sale de comparar la cotizacion con la oficial. */
    @BeforeEach
    void compara() {
        when(cargar.comparada(any(), any())).thenAnswer(i -> comparada(((CotizacionManual) i.getArgument(0)).estado()));
    }

    private static RequestPostProcessor tesoreria(UUID quien) {
        return Sesiones.enSesion(quien, UUID.randomUUID(), "TESORERIA", PERMISO);
    }

    private ResultActions pedir(RequestPostProcessor quien, String cuerpo) throws Exception {
        return mvc.perform(post("/tarifas/cotizaciones-del-dolar")
                .with(quien)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("Correcto · el panorama trae la oficial, hasta cuando sirve, y si la carga la pidio quien mira")
    void panorama() throws Exception {
        when(cargar.panorama(any()))
                .thenReturn(new Panorama(
                        Optional.of(new TipoDeCambioOficial(
                                Moneda.USD, Moneda.BOB, new BigDecimal("12.10"), LocalDate.parse("2026-12-20"), "BCB")),
                        5,
                        List.of(comparada("PEDIDA"))));
        mvc.perform(get("/tarifas/cotizaciones-del-dolar").with(tesoreria(Sesiones.USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oficial.bolivianosPorDolar").value("12.10"))
                .andExpect(jsonPath("$.oficial.sirveHasta").value("2026-12-25"))
                .andExpect(jsonPath("$.cargadas[0].exigeMotivo").value(true))
                .andExpect(jsonPath("$.cargadas[0].desvioPorciento").value("-42.40"))
                .andExpect(jsonPath("$.cargadas[0].laPediVos").value(true));
        mvc.perform(get("/tarifas/cotizaciones-del-dolar").with(tesoreria(Sesiones.OTRO_USUARIO)))
                .andExpect(jsonPath("$.cargadas[0].laPediVos").value(false));
    }

    @Test
    @DisplayName("Correcto · pedir contesta 201 con el valor como cadena decimal")
    void pide() throws Exception {
        when(cargar.solicitar(any(), any(), any(), any())).thenReturn(cotizacion("PEDIDA"));
        pedir(tesoreria(Sesiones.USUARIO), CUERPO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bolivianosPorDolar").value("6.970000"))
                .andExpect(jsonPath("$.estado").value("PEDIDA"));
    }

    @Test
    @DisplayName("Correcto e inválido · la correccion viaja con su motivo; sin motivo, o corto, 400")
    void pideCorregir() throws Exception {
        when(cargar.solicitar(any(), any(), any(), any())).thenReturn(cotizacion("PEDIDA"));
        String corrige =
                CUERPO.replace("}", ",\"corrige\":{\"cotizacionId\":\"" + ID + "\",\"motivo\":\"Se corrio la coma\"}}");
        pedir(tesoreria(Sesiones.USUARIO), corrige).andExpect(status().isCreated());
        verify(cargar)
                .solicitar(
                        argThat(p -> p.corrige().equals(Optional.of(new Correccion(ID, "Se corrio la coma")))),
                        any(),
                        any(),
                        any());
        pedir(tesoreria(Sesiones.USUARIO), corrige.replace("Se corrio la coma", "corta"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Inválido · cero, con coma, sin https, sin fuente o con un campo de mas: 400 y no se pide nada")
    void cuerpoInvalido() throws Exception {
        for (String malo : List.of(
                CUERPO.replace("6.97", "0"),
                CUERPO.replace("6.97", "6,97"),
                CUERPO.replace("https", "http"),
                CUERPO.replace("Boletin impreso", ""),
                CUERPO.replace("{\"fecha\"", "{\"pedidaPor\":\"" + ID + "\",\"fecha\""))) {
            pedir(tesoreria(Sesiones.USUARIO), malo).andExpect(status().isBadRequest());
        }
        verify(cargar, never()).solicitar(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Correcto e inválido · otra persona autoriza y rechaza; quien la pidio recibe AP-CU30-10")
    void segundaFirma() throws Exception {
        when(cargar.pedidaPor(eq(ID), any())).thenReturn(Sesiones.USUARIO);
        when(cargar.autorizar(eq(ID), any(), any())).thenReturn(cotizacion("AUTORIZADA"));
        when(cargar.rechazar(eq(ID), any(), any())).thenReturn(cotizacion("RECHAZADA"));
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/autorizacion", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(tesoreria(Sesiones.USUARIO)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU30-10"));
        verify(cargar, never()).autorizar(any(), any(), any());
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/autorizacion", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO)
                        .with(tesoreria(Sesiones.OTRO_USUARIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("AUTORIZADA"));
        verify(cargar).autorizar(eq(ID), eq(Optional.of("No coincide con el boletin")), any());
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/rechazo", ID)
                        .header("Idempotency-Key", CLAVE)
                        .with(tesoreria(Sesiones.OTRO_USUARIO))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Inválido · autorizar sin token es 401 y sin el permiso de Tesoreria 403")
    void autorizarSinPermiso() throws Exception {
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/autorizacion", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/autorizacion", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(Sesiones.enSesion(Sesiones.OTRO_USUARIO, UUID.randomUUID(), "SOPORTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        verify(cargar, never()).autorizar(any(), any(), any());
    }

    @Test
    @DisplayName("Inválido · rechazar sin token es 401 y sin el permiso de Tesoreria 403")
    void rechazarSinPermiso() throws Exception {
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/rechazo", ID)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/tarifas/cotizaciones-del-dolar/{id}/rechazo", ID)
                        .header("Idempotency-Key", CLAVE)
                        .with(Sesiones.enSesion(Sesiones.OTRO_USUARIO, UUID.randomUUID(), "SOPORTE", "BILLETERA_VER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MOTIVO))
                .andExpect(status().isForbidden());
        verify(cargar, never()).rechazar(any(), any(), any());
    }
}
