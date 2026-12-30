package bo.aportaya.cumplimiento.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52ResponderReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarBandejaDeReclamos;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.aplicacion.ConsultarMisReclamos;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** H3.S7.M1 · el contrato HTTP de {@code POST /reclamos/propios}. Lo que hace contra la base: {@code CU52ReclamoPropioTest}. */
@PruebaWeb(ReclamosController.class)
class ReclamoPropioWebTest {

    private static final String CLAVE = "a3000000-0000-4000-8000-0000000000ee";
    private static final UUID ID = UUID.fromString("a3000000-0000-4000-8000-0000000000d2");
    private static final OffsetDateTime PLAZO = OffsetDateTime.of(2026, 12, 18, 23, 59, 0, 0, ZoneOffset.UTC);
    private static final String CUERPO =
            "{\"categoria\":\"SERVICIO\",\"producto\":\"REPUTACION\",\"descripcion\":\"Mi calificacion esta mal\","
                    + "\"canalIngreso\":\"APP\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ConsultarEfectoDelReclamo efecto;

    @MockitoBean
    private ConsultarBandejaDeReclamos bandeja;

    @MockitoBean
    private CU52AtenderReclamo cu52;

    @MockitoBean
    private CU52ResponderReclamo respuestas;

    @MockitoBean
    private ConsultarMisReclamos mios;

    private org.springframework.test.web.servlet.ResultActions pedir(String cuerpo) throws Exception {
        return mvc.perform(post("/reclamos/propios")
                .with(Sesiones.como("PARTICIPANTE"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static CU52AtenderReclamo.Ingreso ingreso(boolean repetido) {
        return new CU52AtenderReclamo.Ingreso(
                new CU52AtenderReclamo.SalidaReclamo(ID, "REC-2026-abcd1234", PLAZO, 5, "INGRESADO"), repetido);
    }

    @Test
    @DisplayName("201 con la persona del TOKEN y su clave; 200 si es el reintento del mismo pedido")
    void ingresaYRepite() throws Exception {
        when(cu52.ingresar(any(), any(), any())).thenReturn(ingreso(false)).thenReturn(ingreso(true));

        pedir(CUERPO)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reclamoId").value(ID.toString()));
        pedir(CUERPO).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("INGRESADO"));

        var entrada = ArgumentCaptor.forClass(CU52AtenderReclamo.EntradaReclamo.class);
        verify(cu52, org.mockito.Mockito.times(2))
                .ingresar(entrada.capture(), eq(Sesiones.USUARIO + ":" + CLAVE), any());
        assertThat(entrada.getValue().usuarioId())
                .as("la persona sale del token")
                .isEqualTo(Sesiones.USUARIO);
        assertThat(entrada.getValue().puntoReclamoCodigo()).isEqualTo("PR-APP");
    }

    @Test
    @DisplayName("400: un usuarioId en el cuerpo no es del contrato (nadie reclama a nombre de otro)")
    void noAceptaUsuarioEnElCuerpo() throws Exception {
        pedir(CUERPO.replace("{", "{\"usuarioId\":\"" + UUID.randomUUID() + "\","))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu52);
    }

    @Test
    @DisplayName("422 AP-CU52-09: un importe sin moneda; 400: categoria fuera de las seis")
    void validaElCuerpo() throws Exception {
        pedir(CUERPO.replace("}", ",\"montoReclamado\":\"18.00\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU52-09"));
        pedir(CUERPO.replace("SERVICIO", "OTROS")).andExpect(status().isBadRequest());
        verifyNoInteractions(cu52);
    }

    @Test
    @DisplayName("sin sesion 401 y sin permiso de participante 403: el caso de uso no se toca")
    void sinSesionOSinPermiso() throws Exception {
        mvc.perform(post("/reclamos/propios")
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/reclamos/propios")
                        .with(Sesiones.sinPermisos())
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu52);
    }

    @Test
    @DisplayName("mis reclamos: la persona sale del token, el cursor solo si hay mas y nunca viaja quien lo atiende")
    void misReclamos() throws Exception {
        var mio = new ConsultarMisReclamos.MiReclamo(
                ID,
                "REC-2026-abcd1234",
                "SERVICIO",
                "la app",
                "Texto",
                new java.math.BigDecimal("18.5"),
                "BOB",
                "EN_ANALISIS",
                PLAZO.minusDays(7),
                PLAZO,
                false,
                false,
                null,
                null,
                null);
        var items = java.util.List.of(mio);
        when(mios.listar(org.mockito.ArgumentMatchers.anyInt(), any(), any(), any()))
                .thenReturn(new ConsultarMisReclamos.Pagina(items, true))
                .thenReturn(new ConsultarMisReclamos.Pagina(items, false));
        var pedido = get("/reclamos/propios").with(Sesiones.como("PARTICIPANTE"));

        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].montoReclamado").value("18.50"))
                .andExpect(jsonPath("$.items[0].responsableId").doesNotExist())
                .andExpect(jsonPath("$.proximoId").value(ID.toString()));
        mvc.perform(pedido).andExpect(jsonPath("$.proximoId").isEmpty());

        var ctx = ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        verify(mios, org.mockito.Mockito.times(2)).listar(eq(20), any(), any(), ctx.capture());
        assertThat(ctx.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
    }

    @Test
    @DisplayName("mis reclamos: sin sesion 401, sin permiso 403, limite fuera de rango 400")
    void misReclamosNegativas() throws Exception {
        mvc.perform(get("/reclamos/propios")).andExpect(status().isUnauthorized());
        mvc.perform(get("/reclamos/propios").with(Sesiones.sinPermisos())).andExpect(status().isForbidden());
        mvc.perform(get("/reclamos/propios?limite=51").with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(mios);
    }
}
