package bo.aportaya.tarifas.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision;
import bo.aportaya.tarifas.aplicacion.CU33DevolverComision;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-33 · devolver una comision con cuatro ojos reales (P-13, R-TAR-22): dos peticiones, dos personas, cada una con su
 * propio token. El contrato 3.0.0 no declara ningun aprobador en el cuerpo: lo toma del token.
 */
@PruebaWeb(ComisionesController.class)
class DevolucionesCuatroOjosWebTest {

    private static final UUID DEVENGO = UUID.fromString("b5000000-0000-4000-8000-000000000002");
    private static final String CLAVE = "b5000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU30CotizarComision cu30;

    @MockitoBean
    private CU31DevengarComision cu31;

    @MockitoBean
    private CU33DevolverComision cu33;

    @Test
    @DisplayName("CU-33 · REV1-R2-01 · el rol del token (RESPONSABLE_RIESGOS, el que tiene REVERSO_AUTORIZAR) llega"
            + " intacto al ContextoSesion del caso de uso: de ahi sale app.rol")
    void elRolDelTokenLlegaAlCasoDeUso() throws Exception {
        // El Jwt lo arma spring-security-test (sin firma) pero recorre el conversor y SesionDeLaPeticion reales. Que
        // ese rol fije app.rol y que con el la devolucion emita su nota lo prueba CU33RolRealTest contra PostgreSQL
        // con svc_tarifas.
        var devolucion = UUID.randomUUID();
        when(cu33.solicitar(any(), any()))
                .thenReturn(new CU33DevolverComision.SalidaSolicitud(devolucion, "SOLICITADA"));

        mvc.perform(post("/comisiones/{id}/devoluciones", DEVENGO)
                        .with(Sesiones.enSesion(
                                Sesiones.USUARIO, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SOLICITUD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.devolucionId").value(devolucion.toString()))
                .andExpect(jsonPath("$.estado").value("SOLICITADA"));

        var ctx = ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        verify(cu33).solicitar(any(), ctx.capture());
        org.assertj.core.api.Assertions.assertThat(ctx.getValue().rol()).isEqualTo("RESPONSABLE_RIESGOS");
        org.assertj.core.api.Assertions.assertThat(ctx.getValue().usuarioId()).isEqualTo(Sesiones.USUARIO);
    }

    private static final String SOLICITUD =
            """
            {"motivo":"RECLAMO_PROCEDENTE","detalle":"Reclamo procedente",
             "monto":{"monto":"18.00","moneda":"BOB"},"forma":"ABONO_BILLETERA"}
            """;

    private static final UUID DEVOLUCION = UUID.fromString("b5000000-0000-4000-8000-000000000009");
    private static final UUID SOLICITA = UUID.fromString("b5000000-0000-4000-8000-0000000000a1");
    private static final UUID AUTORIZA = UUID.fromString("b5000000-0000-4000-8000-0000000000a2");

    private org.springframework.test.web.servlet.ResultActions autorizar(
            org.springframework.test.web.servlet.request.RequestPostProcessor quien) throws Exception {
        return mvc.perform(
                post("/comisiones/devoluciones/{id}/autorizacion", DEVOLUCION).with(quien));
    }

    @Test
    @DisplayName(
            "CU-33 · cuatro ojos · correcto: otra persona, con su token, autoriza y la devolucion se ejecuta (200)")
    void otraPersonaAutoriza() throws Exception {
        var nota = UUID.randomUUID();
        when(cu33.solicitadaPor(eq(DEVOLUCION), any())).thenReturn(SOLICITA);
        when(cu33.autorizar(eq(DEVOLUCION), any()))
                .thenReturn(new CU33DevolverComision.SalidaDevolucion(
                        DEVOLUCION, nota, "CUF-PRUEBA", true, Dinero.de("0.00", Moneda.BOB)));

        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notaCreditoId").value(nota.toString()));

        var ctx = ArgumentCaptor.forClass(bo.aportaya.plataforma.dominio.ContextoSesion.class);
        verify(cu33).autorizar(eq(DEVOLUCION), ctx.capture());
        org.assertj.core.api.Assertions.assertThat(ctx.getValue().usuarioId()).isEqualTo(AUTORIZA);
    }

    @Test
    @DisplayName("CU-33 · cuatro ojos · invalido: quien solicito no autoriza, ni desde otra sesion (422 AP-CU33-04)")
    void mismaPersonaNoAutoriza() throws Exception {
        when(cu33.solicitadaPor(eq(DEVOLUCION), any())).thenReturn(SOLICITA);

        autorizar(Sesiones.enSesion(SOLICITA, UUID.randomUUID(), "RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-CU33-04"));
        verify(cu33, never()).autorizar(any(), any());
    }

    @Test
    @DisplayName("CU-33 · cuatro ojos · invalido: sin REVERSO_AUTORIZAR no se autoriza (403) y sin token tampoco (401)")
    void autorizarSinPermisoNiToken() throws Exception {
        autorizar(Sesiones.enSesion(AUTORIZA, UUID.randomUUID(), "PARTICIPANTE", "BILLETERA_OPERAR"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/comisiones/devoluciones/{id}/autorizacion", DEVOLUCION))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu33);
    }

    @Test
    @DisplayName(
            "CU-33 · cuatro ojos · limite: un autorizante en el cuerpo es un campo no declarado (400) y no se solicita nada")
    void autorizanteEnElCuerpo() throws Exception {
        mvc.perform(post("/comisiones/{id}/devoluciones", DEVENGO)
                        .with(Sesiones.como("RESPONSABLE_RIESGOS", "REVERSO_AUTORIZAR"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SOLICITUD.replace(
                                "\"forma\":\"ABONO_BILLETERA\"",
                                "\"forma\":\"ABONO_BILLETERA\",\"autorizadaPor\":\"" + AUTORIZA + "\"")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(cu33);
    }
}
