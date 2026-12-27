package bo.aportaya.nucleofinanciero.socios;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.dominio.CierreDeClave;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CerrarClaveDeRetiro;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.web.BilleterasDeSocioController;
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
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-149 (lote L2): la matriz web del retiro del socio y de su lista, con la bandera encendida y el caso de uso doble.
 * La matriz de la billetera y de la cuenta del negocio esta en {@code BilleterasDeSocioControllerWebTest}.
 */
@PruebaWeb(value = BilleterasDeSocioController.class, properties = "aportaya.socios.retiros.habilitados=true")
@Import(BanderaDeRetirosDeSocio.class)
@MockitoBean(
        types = {
            CU148ConsultarBilleteraDeSocio.class,
            CU149CuentaDelNegocioDeSocio.class,
            CU149RetirarSaldoDelSocio.class,
            CerrarClaveDeRetiro.class
        })
class RetirosDeSocioWebTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU149RetirarSaldoDelSocio retiros;

    @Autowired
    private CerrarClaveDeRetiro cierres;

    private static final String RETIRO = "{\"monto\":{\"monto\":\"300.00\",\"moneda\":\"BOB\"},"
            + "\"evidenciaMfa\":\"step-up-sintetico-valido-0001\"}";

    private static CU149RetirarSaldoDelSocio.Solicitado solicitado() {
        var cero = Dinero.cero(Moneda.BOB);
        var monto = Dinero.de("300.00", Moneda.BOB);
        return new CU149RetirarSaldoDelSocio.Solicitado(
                new bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro(
                        UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                        "AUTORIZADA",
                        cero,
                        monto,
                        UUID.fromString("00000000-0000-4000-8000-0000000000ef")),
                monto,
                "****1234",
                java.time.OffsetDateTime.parse("2026-12-05T10:15:30Z"));
    }

    @Test
    @DisplayName("CU-149 · retiro del ADMIN: 201 con costo 0.00, neto y destino enmascarado")
    void retiroCreado() throws Exception {
        when(retiros.solicitar(eq(SOCIO), any(), eq("step-up-sintetico-valido-0001"), any(), anyBoolean(), any()))
                .thenReturn(solicitado());

        mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000010")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RETIRO)
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("AUTORIZADA"))
                .andExpect(jsonPath("$.costoRetiro.monto").value("0.00"))
                .andExpect(jsonPath("$.montoNeto.monto").value("300.00"))
                .andExpect(jsonPath("$.destinoEnmascarado").value("****1234"));
    }

    @Test
    @DisplayName("CU-149 · retiro: VENTAS 403 AP-CU149-02; cuenta sin verificar 409 AP-CU149-03; sin step-up 422")
    void retiroRechazos() throws Exception {
        when(retiros.solicitar(eq(SOCIO), any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new ErrorDeSocio(HttpStatus.FORBIDDEN, CodigoError.de(149, 2), "rol"))
                .thenThrow(new ErrorDeSocio(HttpStatus.CONFLICT, CodigoError.de(149, 3), "sin verificar"))
                .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(CodigoError.de(11, 2), "mfa"));
        var pedido = post("/billeteras-de-socio/{id}/retiros", SOCIO)
                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000011")
                .contentType(MediaType.APPLICATION_JSON)
                .content(RETIRO)
                .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"));

        mvc.perform(pedido)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU149-02"));
        mvc.perform(pedido)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("AP-CU149-03"));
        mvc.perform(pedido)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU11-02"));
    }

    @Test
    @DisplayName(
            "CU-149 · cerrar la clave: HECHA con su importe, CERRADA sin nada mas; VENTAS 403 AP-CU149-02; de otro negocio 404; sin permiso 403")
    void cerrarClaveDeRetiroDeSocio() throws Exception {
        when(cierres.cerrar(eq(SOCIO), any(), any()))
                .thenReturn(new CierreDeClave.Hecha(
                        UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                        "PAGADA",
                        Dinero.de("300.00", Moneda.BOB),
                        java.time.OffsetDateTime.parse("2026-12-05T10:15:30Z")))
                .thenReturn(new CierreDeClave.Cerrada())
                .thenThrow(new ErrorDeSocio(HttpStatus.FORBIDDEN, CodigoError.de(149, 2), "rol"))
                .thenThrow(new ErrorDeSocio(HttpStatus.NOT_FOUND, CodigoError.de(148, 3), "no representa"));
        var pedido = post("/billeteras-de-socio/{id}/retiros/claves/cierre", SOCIO)
                .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000014")
                .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"));

        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("HECHA"))
                .andExpect(jsonPath("$.estado").value("PAGADA"))
                .andExpect(jsonPath("$.monto.monto").value("300.00"));
        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("CERRADA"))
                .andExpect(jsonPath("$.monto").doesNotExist());
        mvc.perform(pedido)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU149-02"));
        mvc.perform(pedido).andExpect(status().isNotFound());
        mvc.perform(post("/billeteras-de-socio/{id}/retiros/claves/cierre", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000014")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CU-149 · retiro: limite 0.00 → 400 AP-VAL-01 con el campo, sin caso de uso; 0.01 → 201 (H4 de R0)")
    void retiroDeCero() throws Exception {
        mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000013")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":{\"monto\":\"0.00\",\"moneda\":\"BOB\"},"
                                + "\"evidenciaMfa\":\"step-up-sintetico-valido-0001\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                .andExpect(jsonPath("$.detalle['monto.monto']").exists());
        org.mockito.Mockito.verifyNoInteractions(retiros);

        when(retiros.solicitar(eq(SOCIO), eq(Dinero.de("0.01", Moneda.BOB)), any(), any(), anyBoolean(), any()))
                .thenReturn(solicitado());
        mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000014")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":{\"monto\":\"0.01\",\"moneda\":\"BOB\"},"
                                + "\"evidenciaMfa\":\"step-up-sintetico-valido-0001\"}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("CU-149 · retiro: sin evidenciaMfa en el cuerpo → 400 sin llegar al caso de uso; sin sesion 401")
    void retiroInvalido() throws Exception {
        mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000012")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monto\":{\"monto\":\"300.00\",\"moneda\":\"BOB\"}}")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .header("Idempotency-Key", "aaaaaaaa-0000-4000-8000-000000000012")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RETIRO))
                .andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(retiros);
    }

    @Test
    @DisplayName("CU-149 · listar retiros: 200 con destino enmascarado y cursor; ATENCION 403 AP-CU148-01")
    void listarRetiros() throws Exception {
        var fila = new bo.aportaya.nucleofinanciero.socios.dominio.RetiroDelSocio(
                UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
                "PAGADA",
                new java.math.BigDecimal("300.00"),
                new java.math.BigDecimal("0.00"),
                new java.math.BigDecimal("300.00"),
                "BOB",
                Optional.of("****1234"),
                OffsetDateTime.parse("2026-12-05T12:00:00Z"),
                Optional.of(OffsetDateTime.parse("2026-12-05T13:00:00Z")));
        when(retiros.listar(eq(SOCIO), eq(20), any(), any()))
                .thenReturn(new CU149RetirarSaldoDelSocio.Pagina(java.util.List.of(fila), Optional.of("cursor-r")))
                .thenThrow(new ErrorDeSocio(HttpStatus.FORBIDDEN, CodigoError.de(148, 1), "rol"));
        var pedido = get("/billeteras-de-socio/{id}/retiros", SOCIO).with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO"));

        mvc.perform(pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].estado").value("PAGADA"))
                .andExpect(jsonPath("$.items[0].costoRetiro.monto").value("0.00"))
                .andExpect(jsonPath("$.items[0].destinoEnmascarado").value("****1234"))
                .andExpect(jsonPath("$.items[0].pagadoEn").exists())
                .andExpect(jsonPath("$.proximoCursor").value("cursor-r"));
        mvc.perform(pedido)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("AP-CU148-01"));
        mvc.perform(get("/billeteras-de-socio/{id}/retiros", SOCIO)
                        .param("limite", "51")
                        .with(Sesiones.como("ANUNCIANTE", "PORTAL_SOCIO")))
                .andExpect(status().isBadRequest());
    }
}
