package bo.aportaya.nucleofinanciero.web;

import static org.assertj.core.api.Assertions.assertThat;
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

import bo.aportaya.nucleofinanciero.aplicacion.AvisoDePagoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13LiberarRetencionDelMercado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU15EmitirExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.Accion;
import bo.aportaya.nucleofinanciero.aplicacion.CU174ResolverRecargaSinAcreditar.EnBandeja;
import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMisRetiros;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMovimientosBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldo;
import bo.aportaya.nucleofinanciero.dominio.MotivoSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.RecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.ResolucionDeRecarga;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-174 · la bandeja de Tesoreria por HTTP: quien puede, que se valida y que no sale. */
@PruebaWeb(BilleteraController.class)
@MockitoBean(
        types = {
            bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera.class,
            FondeoDeLaBilletera.class,
            MovimientosDeLaBilletera.class,
            QrDeLaBilletera.class,
            CU174ResolverRecargaSinAcreditar.class,
            AvisoDePagoDeRecarga.class,
            ConsultarMisRetiros.class,
            ConsultarRetiro.class,
            ConsultarRecarga.class,
            BandejaDeRecargas.class,
            ConsultarSaldo.class,
            ConsultarMovimientosBilletera.class,
            CU11RetirarSaldo.class,
            CU13RetenerSaldo.class,
            CU13LiberarRetencionDelMercado.class,
            CU14ReversarTransaccion.class,
            bo.aportaya.nucleofinanciero.aplicacion.CU14RechazarReverso.class,
            CU15EmitirExtracto.class,
            CU17BloquearPorAutoridad.class
        })
class RecargasSinAcreditarWebTest {

    private static final UUID ANA = UUID.fromString("ffffffff-0000-4000-8000-0000000000a1");
    private static final UUID BETO = UUID.fromString("ffffffff-0000-4000-8000-0000000000b2");
    private static final UUID RECARGA = UUID.fromString("ffffffff-0000-4000-8000-000000000174");
    private static final UUID PROPUESTA = UUID.fromString("ffffffff-0000-4000-8000-000000000175");
    private static final UUID CUENTA = UUID.fromString("ffffffff-0000-4000-8000-000000000176");
    private static final String PERMISO = "TESORERIA_OPERAR";
    private static final String CUERPO = "{\"accion\":\"ANULAR\",\"motivo\":\"El extracto no muestra ese ingreso\"}";
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-25T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CU174ResolverRecargaSinAcreditar cu174;

    @Autowired
    private AvisoDePagoDeRecarga avisos;

    private static ResolucionDeRecarga propuesta() {
        return new ResolucionDeRecarga(
                PROPUESTA, RECARGA, "ANULAR", "El extracto no muestra ese ingreso", "PENDIENTE", ANA, AHORA);
    }

    @Test
    @DisplayName("la bandeja trae importe, motivo, cuándo pagó y propuesta; de quién es la billetera, nada")
    void bandeja() throws Exception {
        when(cu174.listar(eq("PENDIENTE"), eq(Optional.empty()), eq(50), any()))
                .thenReturn(List.of(new EnBandeja(
                        new RecargaSinAcreditar(
                                RECARGA,
                                UUID.randomUUID(),
                                CUENTA,
                                "cobro-1",
                                Dinero.de("500.00", Moneda.BOB),
                                MotivoSinAcreditar.LIMITE_SUPERADO,
                                "PENDIENTE",
                                Optional.empty(),
                                AHORA.minusHours(3),
                                AHORA,
                                Optional.empty()),
                        Optional.of(propuesta()))));

        var respuesta = mvc.perform(
                        get("/billetera/recargas-sin-acreditar").with(Sesiones.de(ANA, "TESORERIA", PERMISO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("500.00"))
                .andExpect(jsonPath("$.items[0].motivo").value("LIMITE_SUPERADO"))
                .andExpect(jsonPath("$.items[0].pagadaEn").value("2026-12-25T09:00:00Z"))
                .andExpect(jsonPath("$.items[0].propuesta.accion").value("ANULAR"))
                .andReturn();
        assertThat(respuesta.getResponse().getContentAsString()).doesNotContain(CUENTA.toString());
    }

    @Test
    @DisplayName("rechaza sin sesión (401) y sin el permiso de Tesorería (403), en las cuatro operaciones")
    void quienNoPuede() throws Exception {
        var ajeno = Sesiones.de(BETO, "PARTICIPANTE", "BILLETERA_OPERAR");
        mvc.perform(get("/billetera/recargas-sin-acreditar")).andExpect(status().isUnauthorized());
        mvc.perform(get("/billetera/recargas-sin-acreditar").with(ajeno)).andExpect(status().isForbidden());
        mvc.perform(post("/billetera/recargas-sin-acreditar/{id}/resoluciones", RECARGA)
                        .with(ajeno)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        mvc.perform(post("/billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion", PROPUESTA)
                        .with(ajeno))
                .andExpect(status().isForbidden());
        mvc.perform(post("/billetera/recargas-sin-acreditar/resoluciones/{id}/rechazo", PROPUESTA)
                        .with(ajeno)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"No corresponde a esa recarga\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu174);
    }

    @Test
    @DisplayName("proponer exige motivo y rechaza un aprobador tipeado en el cuerpo (400), sin llegar al caso de uso")
    void cuerposInvalidos() throws Exception {
        for (String malo : List.of(
                "{\"accion\":\"ANULAR\",\"motivo\":\"corto\"}",
                "{\"accion\":\"APLICAR_A_LA_CUOTA\",\"motivo\":\"Que vuelva a su saldo de la app\"}",
                "{\"accion\":\"ANULAR\",\"motivo\":\"El extracto no muestra ese ingreso\",\"aprobadaPor\":\"" + BETO
                        + "\"}")) {
            mvc.perform(post("/billetera/recargas-sin-acreditar/{id}/resoluciones", RECARGA)
                            .with(Sesiones.de(ANA, "TESORERIA", PERMISO))
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu174);
    }

    @Test
    @DisplayName("quien propuso no puede aprobar ni rechazar (AP-CU174-03); otra persona sí")
    void dosPersonas() throws Exception {
        when(cu174.proponer(eq(RECARGA), eq(Accion.ANULAR), any(), any(), any()))
                .thenReturn(propuesta());
        when(cu174.propuestaPor(eq(PROPUESTA), any())).thenReturn(ANA);
        mvc.perform(post("/billetera/recargas-sin-acreditar/{id}/resoluciones", RECARGA)
                        .with(Sesiones.enSesion(ANA, UUID.randomUUID(), "TESORERIA", PERMISO))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(PROPUESTA.toString()));

        mvc.perform(post("/billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion", PROPUESTA)
                        .with(Sesiones.enSesion(ANA, UUID.randomUUID(), "TESORERIA", PERMISO)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU174-03"));
        verify(cu174, never()).aprobar(any(), any());

        mvc.perform(post("/billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion", PROPUESTA)
                        .with(Sesiones.enSesion(BETO, UUID.randomUUID(), "TESORERIA", PERMISO)))
                .andExpect(status().isNoContent());
        verify(cu174).aprobar(eq(PROPUESTA), any());
    }

    @Test
    @DisplayName(
            "el aviso de la pasarela entra sin sesión: 401 si no es auténtico, 503 si hay que insistir, 204 si ya está")
    void avisoDeLaPasarela() throws Exception {
        when(avisos.recibir(eq("PASARELA"), eq("cuerpo"), any(), any()))
                .thenReturn(
                        AvisoDePagoDeRecarga.Resultado.NO_AUTENTICO,
                        AvisoDePagoDeRecarga.Resultado.REINTENTAR,
                        AvisoDePagoDeRecarga.Resultado.RECIBIDO);

        mvc.perform(post("/billetera/avisos-de-recarga/{proveedorCodigo}", "PASARELA")
                        .contentType(MediaType.TEXT_PLAIN)
                        .header("X-Firma", "0".repeat(64))
                        .header("X-Timestamp", "1")
                        .content("cuerpo"))
                .andExpect(status().isUnauthorized());
        for (int esperado : List.of(503, 204)) {
            mvc.perform(post("/billetera/avisos-de-recarga/{proveedorCodigo}", "PASARELA")
                            .contentType(MediaType.TEXT_PLAIN)
                            .header("X-Firma", "0".repeat(64))
                            .header("X-Timestamp", "1")
                            .content("cuerpo"))
                    .andExpect(status().is(esperado));
        }
    }
}
