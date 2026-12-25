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

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El contrato HTTP de {@code /pagos}: devolver dinero, disputarlo y elegir por donde
 * cobrar.
 *
 * <p>Cuatro operaciones y cuatro permisos <b>distintos</b>, y esa es la afirmacion que
 * se prueba: pedir un reembolso, aprobarlo, registrar una disputa y dar de alta un
 * proveedor de pago son actos de cuatro personas diferentes. Que quien pide un
 * reembolso pueda aprobarlo es la definicion de no tener control interno, y sin la
 * guardia funcionando la anotacion no lo impedia.
 */
@PruebaWeb(PagosController.class)
class PagosControllerWebTest {

    private static final UUID PAGO = UUID.fromString("ffffffff-0000-4000-8000-000000000001");
    private static final UUID REEMBOLSO = UUID.fromString("ffffffff-0000-4000-8000-000000000002");
    private static final UUID DISPUTA = UUID.fromString("ffffffff-0000-4000-8000-000000000003");
    private static final String CLAVE = "ffffffff-0000-4000-8000-0000000000ff";

    private static final String REEMBOLSO_PEDIDO =
            """
            {"monto":{"monto":"350.00","moneda":"BOB"},"motivo":"DUPLICADO"}
            """;

    private static final String DISPUTA_PEDIDA =
            """
            {"tipo":"CONTRACARGO","descripcion":"El titular desconoce el cargo",
             "montoDisputado":{"monto":"350.00","moneda":"BOB"},
             "referenciaDelProveedor":"REF-000123"}
            """;

    @Autowired
    private MockMvc mvc;

    // Sistemas › Proveedores y Webhooks: comparte controlador.
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPlataformaDePagos consultarPlataforma;

    @MockitoBean
    private CU19ReembolsarPago cu19;

    @MockitoBean
    private CU99EnrutarProveedor cu99;

    @MockitoBean
    private CU100RecibirWebhookPasarela cu100;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Nested
    @DisplayName("Pedir un reembolso y aprobarlo son dos actos de dos personas")
    class SegregacionDelReembolso {

        @Test
        @DisplayName("201 al pedirlo, con lo que queda disponible del pago")
        void pedirReembolso() throws Exception {
            when(cu19.esPagoDelSolicitante(any(), any())).thenReturn(true);
            when(cu19.solicitar(any(), any()))
                    .thenReturn(new CU19ReembolsarPago.SalidaSolicitud(REEMBOLSO, "SOLICITADO", bob("0.00")));

            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.reembolsoId").value(REEMBOLSO.toString()))
                    .andExpect(jsonPath("$.estado").value("SOLICITADO"))
                    .andExpect(jsonPath("$.disponibleRestante.monto").value("0.00"));
        }

        @Test
        @DisplayName("quien lo pidio NO puede aprobarlo: aprobar exige REVERSO_AUTORIZAR")
        void quienPideNoAprueba() throws Exception {
            mvc.perform(post("/pagos/reembolsos/{id}/aprobacion", REEMBOLSO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu19);
        }

        @Test
        @DisplayName("con REVERSO_AUTORIZAR, la aprobacion responde 200 y devuelve la obligacion tocada")
        void aprobarConSuPermiso() throws Exception {
            when(cu19.aprobar(eq(REEMBOLSO), any()))
                    .thenReturn(new CU19ReembolsarPago.SalidaEjecucion(REEMBOLSO, "EJECUTADO", PAGO, "PENDIENTE"));

            mvc.perform(post("/pagos/reembolsos/{id}/aprobacion", REEMBOLSO)
                            .with(Sesiones.como("ADMIN_PLATAFORMA", "REVERSO_AUTORIZAR"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("EJECUTADO"))
                    // Devolver dinero reabre la obligacion: si no se dijera, el
                    // participante quedaria al dia sin haber pagado.
                    .andExpect(jsonPath("$.estadoObligacion").value("PENDIENTE"));
        }

        @Test
        @DisplayName(
                "F1.L1.M07 · otro usuario u otro grupo: el reembolso de un pago ajeno es 404 y no se solicita nada")
        void reembolsoDePagoAjeno() throws Exception {
            when(cu19.esPagoDelSolicitante(any(), any())).thenReturn(false);
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.comoOtro("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO))
                    .andExpect(status().isNotFound());
            verify(cu19, org.mockito.Mockito.never()).solicitar(any(), any());
        }

        @Test
        @DisplayName("F1.L1.M07 · sin BILLETERA_OPERAR es 403 y sin token es 401, sin llegar al caso de uso")
        void reembolsoSinPermisoNiToken() throws Exception {
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(cu19);
        }

        @Test
        @DisplayName("F1.L1.M01 · un reembolso de -50.00 es 400 con el error en el campo monto, sin solicitar nada")
        void reembolsoNegativo() throws Exception {
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO.replace("350.00", "-50.00")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("AP-VAL-01"))
                    .andExpect(jsonPath("$.detalle['monto.monto']").exists());
            verifyNoInteractions(cu19);
        }

        @Test
        @DisplayName("B-01 · R1-04 · un reembolso de 0.00 pasa el contrato y el rechazo de CU-19 sale como 422"
                + " AP-CU19-02, no como 500 ni como el AP-BD-03 de la base")
        void reembolsoDeCero() throws Exception {
            // El caso de uso esta mockeado: esto prueba la capa web (contrato + mapeo de ErrorDeNegocio). Que CU-19
            // rechace el 0.00 antes de la base lo prueba CU19RechazosTest contra PostgreSQL real.
            when(cu19.esPagoDelSolicitante(any(), any())).thenReturn(true);
            when(cu19.solicitar(any(), any()))
                    .thenThrow(new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                            bo.aportaya.plataforma.dominio.CodigoError.de(19, 2),
                            "El monto a reembolsar tiene que ser mayor que cero."));
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO.replace("350.00", "0.00")))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("AP-CU19-02"));
        }

        @Test
        @DisplayName("F1.L1.M01 · limite: un reembolso de 0.01 pasa el contrato")
        void reembolsoDeUnCentavo() throws Exception {
            when(cu19.esPagoDelSolicitante(any(), any())).thenReturn(true);
            when(cu19.solicitar(any(), any()))
                    .thenReturn(new CU19ReembolsarPago.SalidaSolicitud(REEMBOLSO, "SOLICITADO", bob("0.00")));
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO.replace("350.00", "0.01")))
                    .andExpect(status().isCreated());
        }

        @Test
        @DisplayName("400: un motivo de reembolso que el contrato no enumera")
        void motivoFueraDelContrato() throws Exception {
            mvc.perform(post("/pagos/{id}/reembolsos", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(REEMBOLSO_PEDIDO.replace("DUPLICADO", "PORQUE_SI")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu19);
        }
    }

    @Nested
    @DisplayName("POST /pagos/{id}/disputas — es de soporte, y es idempotente")
    class Disputas {

        @Test
        @DisplayName("201 la primera vez, 200 cuando la disputa ya estaba abierta")
        void registrarDisputaEsIdempotente() throws Exception {
            var limite = OffsetDateTime.of(2026, 4, 15, 12, 0, 0, 0, ZoneOffset.UTC);

            when(cu19.registrarDisputa(any(), any()))
                    .thenReturn(new CU19ReembolsarPago.SalidaDisputa(DISPUTA, limite, true));
            mvc.perform(post("/pagos/{id}/disputas", PAGO)
                            .with(Sesiones.como("SOPORTE"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(DISPUTA_PEDIDA))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.esNueva").value(true))
                    .andExpect(jsonPath("$.disputaId").value(DISPUTA.toString()));

            when(cu19.registrarDisputa(any(), any()))
                    .thenReturn(new CU19ReembolsarPago.SalidaDisputa(DISPUTA, limite, false));
            mvc.perform(post("/pagos/{id}/disputas", PAGO)
                            .with(Sesiones.como("SOPORTE"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(DISPUTA_PEDIDA))
                    // Registrar dos veces la misma disputa no abre dos: el segundo
                    // intento devuelve la que hay, y el estado lo dice.
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esNueva").value(false))
                    .andExpect(jsonPath("$.disputaId").value(DISPUTA.toString()));
        }

        @Test
        @DisplayName("un participante no registra disputas: es un acto de soporte")
        void elParticipanteNoRegistraDisputas() throws Exception {
            mvc.perform(post("/pagos/{id}/disputas", PAGO)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(DISPUTA_PEDIDA))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu19);
        }

        @Test
        @DisplayName("400: falta la referencia del proveedor, que el contrato exige")
        void faltaLaReferencia() throws Exception {
            mvc.perform(
                            post("/pagos/{id}/disputas", PAGO)
                                    .with(Sesiones.como("SOPORTE"))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                    {"tipo":"CONTRACARGO","descripcion":"x",
                                     "montoDisputado":{"monto":"350.00","moneda":"BOB"}}
                                    """))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu19);
        }
    }

    @Test
    @DisplayName("dar de alta un proveedor de pago es de ADMIN_PLATAFORMA, y de nadie mas")
    void altaDeProveedorEsDelAdministrador() throws Exception {
        mvc.perform(post("/pagos/proveedores")
                        .with(Sesiones.como("SOPORTE", "BILLETERA_OPERAR", "REVERSO_AUTORIZAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu99);
    }

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.ReembolsosPendientes pendientes;

    @Test
    @DisplayName("pendientes: con REVERSO_AUTORIZAR 200; sin el 403, sin token 401; limite o cursor malos 400")
    void pendientes() throws Exception {
        var ruta = "/pagos/reembolsos/pendientes";
        var conPermiso = Sesiones.como("RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))).andExpect(status().isForbidden());
        for (String malo : new String[] {"?limite=101", "?limite=0", "?despuesDe=2026-12-25T10:00:00Z"}) {
            mvc.perform(get(ruta + malo).with(conPermiso)).andExpect(status().isBadRequest());
        }
        org.mockito.Mockito.verifyNoInteractions(pendientes);

        org.mockito.Mockito.when(pendientes.listar(
                        org.mockito.ArgumentMatchers.isNull(),
                        org.mockito.ArgumentMatchers.isNull(),
                        org.mockito.ArgumentMatchers.eq(25),
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(new bo.aportaya.aportes.aplicacion.ReembolsosPendientes.Pagina(java.util.List.of(), false));
        mvc.perform(get(ruta).with(conPermiso))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU19RechazarReembolso rechazar;

    @Test
    @DisplayName("rechazo: 204 con el permiso; sin token 401, sin permiso 403, motivo corto o campo de mas 400")
    void rechazo() throws Exception {
        var ruta = "/pagos/reembolsos/00000000-0000-4000-8000-0000000000aa/rechazo";
        var bien = "{\"motivo\":\"No corresponde: estaba bien cobrado.\"}";
        var conPermiso = Sesiones.enSesion(
                Sesiones.USUARIO, java.util.UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR");
        mvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(bien))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(ruta)
                        .with(Sesiones.como("AUDITOR", "AUDITORIA_LEER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isForbidden());
        for (String mal : new String[] {"{\"motivo\":\"no va\"}", bien.replace("}", ",\"autorizadaPor\":\"x\"}")}) {
            mvc.perform(post(ruta)
                            .with(conPermiso)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mal))
                    .andExpect(status().isBadRequest());
        }
        org.mockito.Mockito.verifyNoInteractions(rechazar);
        mvc.perform(post(ruta)
                        .with(conPermiso)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isNoContent());
        org.mockito.Mockito.verify(rechazar)
                .rechazar(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(true),
                        org.mockito.ArgumentMatchers.any());
        // Un participante entra a retirar el suyo, y el caso de uso se entera de que no es del cargo.
        mvc.perform(post(ruta)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bien))
                .andExpect(status().isNoContent());
        org.mockito.Mockito.verify(rechazar)
                .rechazar(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq(false),
                        org.mockito.ArgumentMatchers.any());
    }
}
