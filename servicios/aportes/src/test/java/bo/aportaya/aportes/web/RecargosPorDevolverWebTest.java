package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.SalidaSolicitud;
import bo.aportaya.aportes.aplicacion.DevolverRecargoPorDescargo;
import bo.aportaya.aportes.dominio.RecargoImprocedente;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-19 · los recargos por devolver, por HTTP: quien puede y que sale. */
@PruebaWeb(PagosController.class)
class RecargosPorDevolverWebTest {

    private static final UUID ANA = UUID.fromString("ffffffff-0000-4000-8000-0000000000a1");
    private static final UUID PAGO = UUID.fromString("ffffffff-0000-4000-8000-000000000261");
    private static final UUID PEDIDO = UUID.fromString("ffffffff-0000-4000-8000-000000000262");
    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-25T12:00:00Z");
    private static final String RUTA = "/pagos/recargos-por-devolver";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99ActivarProveedor activarProveedor;

    @MockitoBean
    private DevolverRecargoPorDescargo recargos;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU173ResolverPagoSinAplicar cu173;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos plataforma;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19ReembolsarPago cu19;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19AprobarReembolso aprobar;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ReembolsosPendientes pendientes;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor cu99;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela cu100;

    @Test
    @DisplayName("la lista trae importe y pedido, sin decir de quien es")
    void lista() throws Exception {
        var item = new RecargoImprocedente(
                PAGO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                Dinero.de("10.00", Moneda.BOB),
                AHORA,
                "BILLETERA_MOVIL",
                Optional.of(new RecargoImprocedente.Pedido(PEDIDO, ANA, AHORA)));
        when(recargos.listar(eq(Optional.empty()), eq(50), any())).thenReturn(List.of(item));
        when(recargos.sePuedePedir(item)).thenReturn(true);

        mvc.perform(get(RUTA).with(Sesiones.de(ANA, "TESORERIA", "TESORERIA_OPERAR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].monto.monto").value("10.00"))
                .andExpect(jsonPath("$.items[0].sePuedePedir").value(true))
                .andExpect(jsonPath("$.items[0].pedida.reembolsoId").value(PEDIDO.toString()))
                .andExpect(jsonPath("$.items[0].usuarioId").doesNotExist());
    }

    @Test
    @DisplayName("pedir la devolucion responde 201 con la clave que mando el cliente")
    void pedir() throws Exception {
        UUID clave = UUID.randomUUID();
        when(recargos.pedir(eq(PAGO), eq(clave), any()))
                .thenReturn(new SalidaSolicitud(PEDIDO, "SOLICITADO", Dinero.de("0.00", Moneda.BOB)));

        mvc.perform(post(RUTA + "/{id}/devolucion", PAGO)
                        .with(Sesiones.enSesion(ANA, UUID.randomUUID(), "TESORERIA", "TESORERIA_OPERAR"))
                        .header("Idempotency-Key", clave))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reembolsoId").value(PEDIDO.toString()));
        verify(recargos).pedir(eq(PAGO), eq(clave), any());
    }

    @Test
    @DisplayName("rechaza sin sesion (401), a un participante y a quien solo audita al pedir (403)")
    void quienNoPuede() throws Exception {
        mvc.perform(get(RUTA)).andExpect(status().isUnauthorized());
        mvc.perform(get(RUTA).with(Sesiones.de(ANA, "PARTICIPANTE", "BILLETERA_OPERAR")))
                .andExpect(status().isForbidden());
        for (String permiso : List.of("BILLETERA_OPERAR", "AUDITORIA_LEER", "REVERSO_AUTORIZAR")) {
            mvc.perform(post(RUTA + "/{id}/devolucion", PAGO)
                            .with(Sesiones.de(ANA, "X", permiso))
                            .header("Idempotency-Key", UUID.randomUUID()))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(recargos);
    }
}
