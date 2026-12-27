package bo.aportaya.nucleofinanciero.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET /billetera/{cuentaId}/saldo}: disponible y retenido separados, como cadena decimal.
 *
 * <p>Salio de {@code BilleteraControllerWebTest} cuando esa clase llego al tope de 300 lineas
 * del barrido; las aserciones son las mismas.
 */
@PruebaWeb(value = BilleteraController.class)
@org.springframework.context.annotation.Import(FondeoDeLaBilletera.class)
@org.springframework.test.context.bean.override.mockito.MockitoBean(
        types = bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado.class)
class BilleteraSaldoWebTest {
    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000001");
    private static final UUID TRANSACCION = UUID.fromString("eeeeeeee-0000-4000-8000-000000000002");
    private static final String CLAVE = "eeeeeeee-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    // EJEC10: la lectura de un retiro por id tiene su propia prueba (RetiroPorIdWebTest).

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro consultarRetiroPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga consultarRecargaPorId;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas bandejaDeRecargasMock;

    @MockitoBean
    private ConsultarSaldo saldos;

    @MockitoBean
    private CU10RecargarSaldo cu10;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor recargas;

    @MockitoBean
    private CU11RetirarSaldo cu11;

    @MockitoBean
    private ConsultarMovimientosBilletera consultasDeMovimientos;

    @MockitoBean
    private CU13RetenerSaldo cu13;

    @MockitoBean
    private CU14ReversarTransaccion cu14;

    @MockitoBean
    private CU15EmitirExtracto cu15;

    @MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera interesEnLaBilletera;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    protected bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso rechazarReverso;

    @MockitoBean
    private CU17BloquearPorAutoridad cu17;

    @MockitoBean
    private MovimientosDeLaBilletera movimientos;

    @MockitoBean
    private CotizadorDeComision cotizador;

    @MockitoBean
    private SegundoFactor segundoFactor;

    // El controlador delega recargas y retiros en FondeoDeLaBilletera: se usa el real, con sus colaboradores
    // doblados, para que "acreditar" siga probando el camino HTTP de punta a punta.
    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CotizarOperacion cotizaciones;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.CuentaPropia cuentaPropia;

    @MockitoBean
    private bo.aportaya.nucleofinanciero.aplicacion.OrdenesExistentes existentes;

    @MockitoBean
    private QrDeLaBilletera qrDeLaBilletera;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("200 con disponible y retenido separados, los dos como cadena decimal")
    void consultarSaldo() throws Exception {
        when(saldos.ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new ConsultarSaldo.Salida(
                        CUENTA,
                        bob("1234.56"),
                        bob("200.00"),
                        OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC)));
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cuentaId").value(CUENTA.toString()))
                // Separados y no sumados: el retenido no se puede gastar, y un
                // «saldo» unico haria creer que si.
                .andExpect(jsonPath("$.disponible.monto").value("1234.56"))
                .andExpect(jsonPath("$.retenido.monto").value("200.00"))
                .andExpect(jsonPath("$.disponible.moneda").value("BOB"));
    }

    @Test
    @DisplayName("soloLibro: contesta lo del libro sin preguntarle a nadie por los pozos")
    void soloLibro() throws Exception {
        when(saldos.soloLibro(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new ConsultarSaldo.Salida(
                        CUENTA,
                        bob("99.99"),
                        bob("0.00"),
                        OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC)));
        mvc.perform(get("/billetera/{id}/saldo?soloLibro=true", CUENTA)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible.monto").value("99.99"))
                .andExpect(jsonPath("$.comprometidoEnPozos").doesNotExist())
                .andExpect(jsonPath("$.gastable").doesNotExist());
        org.mockito.Mockito.verify(saldos, org.mockito.Mockito.never())
                .ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
    }

    @Test
    @DisplayName(
            "F1.L6.M06: el contrato trae gastable (840.00) junto al comprometido; ausente cuando el libro es incoherente")
    void gastableEnElContrato() throws Exception {
        var corte = OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC);
        when(saldos.ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new ConsultarSaldo.Salida(
                        CUENTA, bob("1000.00"), bob("0.00"), corte, UUID.randomUUID(), bob("160.00"), bob("840.00")))
                .thenReturn(new ConsultarSaldo.Salida(
                        CUENTA, bob("100.00"), bob("0.00"), corte, UUID.randomUUID(), bob("100.01"), null));
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gastable.monto").value("840.00"))
                .andExpect(jsonPath("$.gastable.moneda").value("BOB"))
                .andExpect(jsonPath("$.comprometidoEnPozos.monto").value("160.00"));
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gastable").doesNotExist())
                .andExpect(jsonPath("$.comprometidoEnPozos.monto").value("100.01"));
    }

    @Test
    @DisplayName("400: un identificador de cuenta que no es un identificador")
    void cuentaQueNoEsUuid() throws Exception {
        mvc.perform(get("/billetera/{id}/saldo", "la-cuenta-de-al-lado")
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(saldos);
    }

    // ---- D2 (Pablo, 2026-12-08): la billetera ajena exige BILLETERA_VER_TERCEROS -------------------------------

    private static ConsultarSaldo.Salida unSaldo() {
        return new ConsultarSaldo.Salida(
                CUENTA, bob("10.00"), bob("0.00"), OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("D2: sin BILLETERA_VER_TERCEROS en el token, el saldo se pide como NO delegado")
    void sinElPermisoDeTercerosNoEsDelegado() throws Exception {
        when(saldos.ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(unSaldo());
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(saldos)
                .ejecutar(
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.eq(false),
                        org.mockito.ArgumentMatchers.eq("127.0.0.1"));
    }

    @Test
    @DisplayName("D2: con BILLETERA_VER_TERCEROS en el token (sin BILLETERA_VER) pasa la guardia y va como delegado")
    void conElPermisoDeTercerosVaComoDelegado() throws Exception {
        when(saldos.ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(unSaldo());
        mvc.perform(get("/billetera/{id}/saldo", CUENTA)
                        .with(Sesiones.como("OFICIAL_CUMPLIMIENTO", "BILLETERA_VER_TERCEROS")))
                .andExpect(status().isOk());
        org.mockito.Mockito.verify(saldos)
                .ejecutar(
                        any(),
                        any(),
                        org.mockito.ArgumentMatchers.eq(true),
                        org.mockito.ArgumentMatchers.eq("127.0.0.1"));
    }

    @Test
    @DisplayName("D2 · matriz negativa: sin token 401; sin ninguno de los dos permisos 403; otro permiso 403")
    void matrizNegativaDelSaldo() throws Exception {
        mvc.perform(get("/billetera/{id}/saldo", CUENTA)).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.sinPermisos()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/{id}/saldo", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/{id}/movimientos", CUENTA).with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/billetera/{id}/movimientos", CUENTA)).andExpect(status().isUnauthorized());
        verifyNoInteractions(saldos);
        verifyNoInteractions(consultasDeMovimientos);
    }

    @Test
    @DisplayName(
            "CU-134 · una cuenta suspendida (sesion restringida) ve su saldo: lo necesita para pagar lo que debe; mover plata, no")
    void sesionRestringida() throws Exception {
        when(saldos.ejecutar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any()))
                .thenReturn(new ConsultarSaldo.Salida(
                        CUENTA,
                        bob("100.00"),
                        bob("0.00"),
                        OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC)));

        mvc.perform(get("/billetera/{id}/saldo", CUENTA)
                        .with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andExpect(status().isOk());
        // Suspendido, un operador no conserva la vista de billeteras ajenas: se pide como quien ve solo lo suyo.
        mvc.perform(get("/billetera/{id}/saldo", CUENTA)
                .with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_VER_TERCEROS")));
        org.mockito.Mockito.verify(saldos, org.mockito.Mockito.never())
                .ejecutar(any(), any(), org.mockito.ArgumentMatchers.eq(true), any());
        mvc.perform(get("/billetera/{id}/movimientos", CUENTA)
                        .with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_VER", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
    }
}
