package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.SaldoDeSocio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MKT Ola 2 (CU-148 y CU-149): la matriz de acceso de {@link BilleterasDeSocioController} mientras sus rutas son transitorias (501). Fija lo que el
 * lote L2 no puede romper al implementarlas: sin sesion 401, sin el permiso (o con el del otro lado: portal contra
 * operador, persona contra servicio) 403, y con el permiso correcto la ruta existe. El lote reemplaza cada 501 por la
 * matriz completa de su caso de uso (BOLA por socio, roles ADMIN/VENTAS/ATENCION, idempotencia, errores del contrato).
 */
@PruebaWeb(BilleterasDeSocioController.class)
@MockitoBean(types = ConsultarBilleteraDeSocio.class)
class BilleterasDeSocioControllerWebTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ConsultarBilleteraDeSocio billetera;

    @Test
    @DisplayName("sin sesion: la billetera del socio responde 401")
    void caso01() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("participante sin PORTAL_SOCIO: 403")
    void caso02() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
    }

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private static ConsultarBilleteraDeSocio.Billetera billeteraDe(String disponible) {
        Dinero cero = Dinero.cero(Moneda.BOB);
        return new ConsultarBilleteraDeSocio.Billetera(
                SOCIO,
                Optional.of(UUID.fromString("00000000-0000-4000-8000-0000000000cc")),
                Moneda.BOB,
                SaldoDeSocio.de(Dinero.de(disponible, Moneda.BOB), cero, cero, Dinero.de("45.00", Moneda.BOB)),
                true,
                OffsetDateTime.parse("2026-12-05T12:00:00Z"));
    }

    @Test
    @DisplayName("CU-148 · ADMIN/VENTAS: 200 con disponible, por liberar y en retiro como cadena con moneda")
    void billeteraOk() throws Exception {
        when(billetera.consultar(eq(SOCIO), any())).thenReturn(billeteraDe("150.50"));

        mvc.perform(get("/billeteras-de-socio/{id}", SOCIO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible.monto").value("150.50"))
                .andExpect(jsonPath("$.disponible.moneda").value("BOB"))
                .andExpect(jsonPath("$.porLiberar.monto").value("45.00"))
                .andExpect(jsonPath("$.enRetiro.monto").value("0.00"))
                .andExpect(jsonPath("$.retirosHabilitados").value(true));
    }

    @Test
    @DisplayName("CU-148 · ATENCION 403 AP-CU148-01; otro socio 404; publicidad caida 503 AP-CU148-02 sin importes")
    void billeteraRechazos() throws Exception {
        when(billetera.consultar(eq(SOCIO), any()))
                .thenThrow(new ErrorDeSocio(HttpStatus.FORBIDDEN, CodigoError.de(148, 1), "rol"))
                .thenThrow(new ErrorDeSocio(HttpStatus.NOT_FOUND, CodigoError.de(148, 3), "no"))
                .thenThrow(new ErrorDeSocio(HttpStatus.SERVICE_UNAVAILABLE, CodigoError.de(148, 2), "caido"));
        var pedido = get("/billeteras-de-socio/{id}", SOCIO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"));

        mvc.perform(pedido)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU148-01"));
        mvc.perform(pedido)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.disponible").doesNotExist());
        mvc.perform(pedido)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.codigo").value("AP-CU148-02"))
                .andExpect(jsonPath("$.disponible").doesNotExist())
                .andExpect(jsonPath("$.porLiberar").doesNotExist());
    }

    @Test
    @DisplayName("CU-148 · movimientos: 200 paginado; sin PORTAL_SOCIO 403 y no llega al caso de uso")
    void movimientos() throws Exception {
        when(billetera.movimientos(eq(SOCIO), any(), any(), eq(2), any(), any()))
                .thenReturn(new ConsultarBilleteraDeSocio.Pagina(java.util.List.of(), Optional.of("cursor-x")));

        mvc.perform(get("/billeteras-de-socio/{id}/movimientos", SOCIO)
                        .param("limite", "2")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.proximoCursor").value("cursor-x"));
        mvc.perform(get("/billeteras-de-socio/{id}/movimientos", SOCIO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billeteras-de-socio/{id}/movimientos", SOCIO)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("BFLA: el usuario del portal no verifica la cuenta del negocio")
    void caso04() throws Exception {
        mvc.perform(post("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria/verificacion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFICAR\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("operador: verificar la cuenta del negocio existe (501)")
    void caso05() throws Exception {
        mvc.perform(post("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria/verificacion")
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"VERIFICAR\"}")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isNotImplemented());
    }

    @Test
    @DisplayName("BFLA: el operador no retira por el socio")
    void caso06() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/retiros")
                        .with(Sesiones.como("OPERADOR_PUBLICIDAD", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("permiso alternativo: SERVICIO_PUBLICIDAD consulta la cuenta del negocio (501)")
    void caso07() throws Exception {
        mvc.perform(get("/billeteras-de-socio/00000000-0000-4000-8000-0000000000aa/cuenta-bancaria")
                        .with(Sesiones.como("SERVICIO_PUBLICIDAD")))
                .andExpect(status().isNotImplemented());
    }
}
