package bo.aportaya.aportes.web;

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

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar.Accion;
import bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar.EnBandeja;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos;
import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.aportes.dominio.PagoSinAplicar;
import bo.aportaya.aportes.dominio.Resolucion;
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

/** CU-173 · la bandeja de Tesoreria por HTTP: quien puede, que se valida y que no sale. */
@PruebaWeb(PagosController.class)
class PagosSinAplicarWebTest {

    private static final UUID ANA = UUID.fromString("ffffffff-0000-4000-8000-0000000000a1");
    private static final UUID BETO = UUID.fromString("ffffffff-0000-4000-8000-0000000000b2");
    private static final UUID PAGO = UUID.fromString("ffffffff-0000-4000-8000-000000000173");
    private static final UUID PROPUESTA = UUID.fromString("ffffffff-0000-4000-8000-000000000174");
    private static final String PERMISO = "TESORERIA_OPERAR";
    private static final String CUERPO = "{\"accion\":\"ANULAR\",\"motivo\":\"El extracto no muestra ese ingreso\"}";
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-25T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activarProveedor;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobarReembolso;

    @MockitoBean
    private CU173ResolverPagoSinAplicar cu173;

    @MockitoBean
    private ConsultarPlataformaDePagos plataforma;

    @MockitoBean
    private CU19ReembolsarPago cu19;

    @MockitoBean
    private CU99EnrutarProveedor cu99;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100;

    private static Resolucion propuesta() {
        return new Resolucion(PROPUESTA, PAGO, "ANULAR", "El extracto no muestra ese ingreso", "PENDIENTE", ANA, AHORA);
    }

    @Test
    @DisplayName("la bandeja trae importe, motivo y propuesta; de quien pagó, solo que se sabe quién es")
    void bandeja() throws Exception {
        when(cu173.listar(eq("PENDIENTE"), eq(Optional.empty()), eq(50), any()))
                .thenReturn(List.of(new EnBandeja(
                        new PagoSinAplicar(
                                PAGO,
                                UUID.randomUUID(),
                                Optional.of(UUID.randomUUID()),
                                Optional.of(UUID.randomUUID()),
                                Optional.of(BETO),
                                Optional.of("QR-1"),
                                Optional.of(Dinero.de("500.00", Moneda.BOB)),
                                MotivoSinAplicar.CUOTA_CERRADA,
                                "PENDIENTE",
                                AHORA,
                                Optional.empty()),
                        Optional.of(propuesta()))));

        mvc.perform(get("/pagos/sin-aplicar").with(Sesiones.de(ANA, "TESORERIA", PERMISO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("500.00"))
                .andExpect(jsonPath("$.items[0].motivo").value("CUOTA_CERRADA"))
                .andExpect(jsonPath("$.items[0].sePuedeAplicar").value(true))
                .andExpect(jsonPath("$.items[0].propuesta.accion").value("ANULAR"))
                .andExpect(jsonPath("$.items[0].usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("rechaza sin sesión (401) y sin el permiso de Tesorería (403), en las cuatro operaciones")
    void quienNoPuede() throws Exception {
        var ajeno = Sesiones.de(BETO, "PARTICIPANTE", "BILLETERA_OPERAR");
        mvc.perform(get("/pagos/sin-aplicar")).andExpect(status().isUnauthorized());
        mvc.perform(get("/pagos/sin-aplicar").with(ajeno)).andExpect(status().isForbidden());
        mvc.perform(post("/pagos/sin-aplicar/{id}/resoluciones", PAGO)
                        .with(ajeno)
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        for (String acto : List.of("aprobacion", "rechazo")) {
            mvc.perform(post("/pagos/sin-aplicar/resoluciones/{id}/" + acto, PROPUESTA)
                            .with(ajeno)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"motivo\":\"No corresponde a esa cuota\"}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(cu173);
    }

    @Test
    @DisplayName("proponer exige motivo y rechaza un aprobador tipeado en el cuerpo (400), sin llegar al caso de uso")
    void cuerposInvalidos() throws Exception {
        for (String malo : List.of(
                "{\"accion\":\"ANULAR\",\"motivo\":\"corto\"}",
                "{\"accion\":\"DEVOLVER\",\"motivo\":\"Que vuelva a su saldo de la app\"}",
                "{\"accion\":\"ANULAR\",\"motivo\":\"El extracto no muestra ese ingreso\",\"aprobadaPor\":\"" + BETO
                        + "\"}")) {
            mvc.perform(post("/pagos/sin-aplicar/{id}/resoluciones", PAGO)
                            .with(Sesiones.de(ANA, "TESORERIA", PERMISO))
                            .header("Idempotency-Key", UUID.randomUUID())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(malo))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(cu173);
    }

    @Test
    @DisplayName("quien propuso no puede aprobar ni rechazar (AP-CU173-03); otra persona sí")
    void dosPersonas() throws Exception {
        when(cu173.proponer(eq(PAGO), eq(Accion.ANULAR), any(), any(), any())).thenReturn(propuesta());
        when(cu173.propuestaPor(eq(PROPUESTA), any())).thenReturn(ANA);
        mvc.perform(post("/pagos/sin-aplicar/{id}/resoluciones", PAGO)
                        .with(Sesiones.enSesion(ANA, UUID.randomUUID(), "TESORERIA", PERMISO))
                        .header("Idempotency-Key", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(PROPUESTA.toString()));

        mvc.perform(post("/pagos/sin-aplicar/resoluciones/{id}/aprobacion", PROPUESTA)
                        .with(Sesiones.enSesion(ANA, UUID.randomUUID(), "TESORERIA", PERMISO)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU173-03"));
        verify(cu173, never()).aprobar(any(), any());

        mvc.perform(post("/pagos/sin-aplicar/resoluciones/{id}/aprobacion", PROPUESTA)
                        .with(Sesiones.enSesion(BETO, UUID.randomUUID(), "TESORERIA", PERMISO)))
                .andExpect(status().isNoContent());
        verify(cu173).aprobar(eq(PROPUESTA), any());
    }
}
