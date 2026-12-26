package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * F1.L1.M11 (ANF-DEFECTO-001, ANF-FLUJO-QR-001): el cobro de la cuota no toma del cliente ni el monto, ni el canal,
 * ni la referencia, ni el recargo, ni el proveedor. {@code pagarCuotaConSaldo} solo admite la confirmacion de la persona;
 * {@code cobrarAporte}, que se retira, solo acepta lo que el servidor habria fijado.
 */
@PruebaWeb(AportesController.class)
class PagoConSaldoWebTest {

    private static final UUID OBLIGACION = UUID.fromString("c1100000-0000-4000-8000-000000000001");
    private static final UUID PAGO = UUID.fromString("c1100000-0000-4000-8000-000000000002");
    private static final UUID DUENO = UUID.fromString("c1100000-0000-4000-8000-000000000003");
    private static final UUID PERIODO = UUID.fromString("c1100000-0000-4000-8000-000000000004");
    private static final String CLAVE = "c1100000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.PagarCuotaConfirmada conSaldo;

    @MockitoBean
    private HechosDeGrupos grupos;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    @MockitoBean
    private GenerarObligacionesDelPeriodo calendario;

    @MockitoBean
    private ConsultarRecaudoDiario recaudosDiarios;

    @MockitoBean
    private ConsultarPrimeraCuota primeraCuota;

    @BeforeEach
    void admisible() {
        when(cu21.contextoDe(any(), any()))
                .thenReturn(Optional.of(new CU21CobrarAporte.ContextoDeObligacion(DUENO, PERIODO)));
        when(grupos.admisibilidad(DUENO, PERIODO))
                .thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(true, true)));
        when(conSaldo.pagar(anyString(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(new CU21CobrarAporte.SalidaCobro(
                        PAGO, OBLIGACION, "PAGADO", Dinero.cero(Moneda.BOB), true, "ACREDITADO"));
    }

    private static final String CONFIRMADO =
            "{\"cuentaBilleteraId\":\"c1100000-0000-4000-8000-000000000005\",\"evidenciaMfa\":\"evidencia\"}";

    private static MockHttpServletRequestBuilder conSaldo() {
        return post("/aportes/obligaciones/{id}/pago-con-saldo", OBLIGACION)
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private void nuncaSeCobro() {
        verify(conSaldo, never()).pagar(anyString(), any(), any(), anyBoolean(), any(), any(), any());
        verify(cu21, never()).acreditar(any(), any());
    }

    @Nested
    @DisplayName("POST /aportes/obligaciones/{id}/pago-con-saldo")
    class PagarConSaldo {

        @Test
        @DisplayName(
                "correcto · sin cuerpo: el caso de uso recibe la clave y que falta la confirmacion, que es quien la exige")
        void sinCuerpo() throws Exception {
            mvc.perform(conSaldo().with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.pagoId").value(PAGO.toString()))
                    .andExpect(jsonPath("$.estadoObligacion").value("PAGADO"));
            verify(conSaldo)
                    .pagar(
                            eq(CLAVE),
                            eq(OBLIGACION),
                            eq(Optional.empty()),
                            eq(true),
                            eq(Optional.empty()),
                            any(),
                            any());
        }

        @Test
        @DisplayName(
                "B-58 · correcto: el rotulo del periodo que informa grupos llega tal cual al caso de uso del cobro")
        void elRotuloDeGruposLlegaAlCobro() throws Exception {
            var rotulo = new HechosDeGrupos.Rotulo("Pasanaku sintetico B58", 2);
            var desde = java.time.Instant.parse("2026-11-02T08:30:00Z");
            when(grupos.admisibilidad(DUENO, PERIODO))
                    .thenReturn(Optional.of(
                            new HechosDeGrupos.Admisibilidad(true, true, Optional.of(rotulo), Optional.of(desde))));

            mvc.perform(conSaldo().with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isCreated());

            verify(conSaldo)
                    .pagar(
                            eq(CLAVE),
                            eq(OBLIGACION),
                            eq(Optional.empty()),
                            eq(true),
                            eq(Optional.of(rotulo)),
                            eq(Optional.of(desde)),
                            any());
        }

        @Test
        @DisplayName("CU-134 · correcto: una cuenta suspendida (sesion restringida) paga su cuota: 201")
        void cuentaSuspendidaPaga() throws Exception {
            mvc.perform(conSaldo().with(Sesiones.restringida("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("limite · `{}`, lo que manda la app anterior, es lo mismo que no mandar nada: «sin confirmar»")
        void cuerpoVacio() throws Exception {
            mvc.perform(conSaldo()
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .content("{}"))
                    .andExpect(status().isCreated());
            verify(conSaldo)
                    .pagar(
                            eq(CLAVE),
                            eq(OBLIGACION),
                            eq(Optional.empty()),
                            eq(true),
                            eq(Optional.empty()),
                            any(),
                            any());
        }

        @Test
        @DisplayName("invalido · una evidencia vacia es 400 y no se cobra")
        void evidenciaVacia() throws Exception {
            mvc.perform(conSaldo()
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .content(CONFIRMADO.replace(":\"evidencia\"", ":\"\"")))
                    .andExpect(status().isBadRequest());
            nuncaSeCobro();
        }

        @Test
        @DisplayName("correcto · con la confirmacion: 201 y llega tal cual al caso de uso")
        void confirmado() throws Exception {
            mvc.perform(conSaldo()
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .content(CONFIRMADO))
                    .andExpect(status().isCreated());
            verify(conSaldo)
                    .pagar(
                            eq(CLAVE),
                            eq(OBLIGACION),
                            eq(Optional.of(new bo.aportaya.aportes.aplicacion.ConfirmacionDePago.Presentada(
                                    UUID.fromString("c1100000-0000-4000-8000-000000000005"), "evidencia"))),
                            eq(true),
                            eq(Optional.empty()),
                            any(),
                            any());
        }

        @ParameterizedTest(name = "invalido · cuerpo {0} → 400 y no se cobra")
        @ValueSource(
                strings = {
                    "{\"monto\":{\"monto\":\"1.00\",\"moneda\":\"BOB\"}}",
                    "{\"canal\":\"QR_INTEROPERABLE\"}",
                    "{\"recargo\":{\"monto\":\"50.00\",\"moneda\":\"BOB\"}}",
                    "{\"referenciaProveedor\":\"REF-1\"}",
                    "{\"proveedorId\":\"c1100000-0000-4000-8000-000000000009\"}",
                    "{\"esManual\":true}",
                    "[]",
                    "\"1.00\""
                })
        void campoNoDeclarado(String cuerpo) throws Exception {
            mvc.perform(conSaldo()
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .content(cuerpo))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-02"));
            nuncaSeCobro();
        }

        @Test
        @DisplayName("invalido · la obligacion de otro: 422 AP-CU21-06 y no se cobra")
        void obligacionAjena() throws Exception {
            when(grupos.admisibilidad(DUENO, PERIODO))
                    .thenReturn(Optional.of(new HechosDeGrupos.Admisibilidad(false, true)));
            mvc.perform(conSaldo().with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU21-06"));
            nuncaSeCobro();
        }

        @Test
        @DisplayName("invalido · sin Idempotency-Key: 400 y el caso de uso ni se entera")
        void sinClave() throws Exception {
            mvc.perform(post("/aportes/obligaciones/{id}/pago-con-saldo", OBLIGACION)
                            .contentType(MediaType.APPLICATION_JSON)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu21);
        }

        @Test
        @DisplayName("invalido · sin sesion: 401")
        void sinSesion() throws Exception {
            mvc.perform(conSaldo()).andExpect(status().isUnauthorized());
            verifyNoInteractions(cu21);
        }

        @Test
        @DisplayName("invalido · sin BILLETERA_OPERAR: 403")
        void sinPermiso() throws Exception {
            mvc.perform(conSaldo().with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu21);
        }
    }
}
