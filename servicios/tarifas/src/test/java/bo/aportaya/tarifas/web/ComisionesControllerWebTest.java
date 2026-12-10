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
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-30, CU-31 y CU-33 · cotizar una comisión, devengarla y devolverla.
 *
 * <p>Lo que se fija acá es la promesa de la cotización: <b>el usuario ve el desglose en
 * lenguaje llano ANTES de aceptar</b>, y el total que ve es el que se le cobra. Una
 * cotización sin desglose obliga a aceptar un número sin saber de qué está hecho; y si
 * el impuesto no viajara separado, el usuario no podría distinguir lo que cobra la
 * plataforma de lo que se lleva el fisco.
 *
 * <p>Y la separación que sostiene el control: <b>devolver una comisión exige
 * REVERSO_AUTORIZAR</b>, no el permiso con el que se cobró.
 */
@PruebaWeb(ComisionesController.class)
class ComisionesControllerWebTest {

    private static final UUID COTIZACION = UUID.fromString("b5000000-0000-4000-8000-000000000001");
    private static final UUID DEVENGO = UUID.fromString("b5000000-0000-4000-8000-000000000002");
    private static final UUID REFERENCIA = UUID.fromString("b5000000-0000-4000-8000-000000000003");
    private static final String CLAVE = "b5000000-0000-4000-8000-0000000000ff";

    private static final String CUERPO =
            """
            {"codigoTarifario":"TAR-2026","hechoGenerador":"RETIRO",
             "referenciaTipo":"ORDEN_RETIRO",
             "referenciaId":"b5000000-0000-4000-8000-000000000003",
             "montoBase":{"monto":"1000.00","moneda":"BOB"}}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU30CotizarComision cu30;

    @MockitoBean
    private CU31DevengarComision cu31;

    @MockitoBean
    private CU33DevolverComision cu33;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private org.springframework.test.web.servlet.ResultActions cotizar(String cuerpo) throws Exception {
        return mvc.perform(post("/comisiones/cotizaciones")
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Nested
    @DisplayName("CU-30 · la cotización que el usuario ve antes de aceptar")
    class Cotizar {

        @Test
        @DisplayName("CU-30 · 201 con comisión, impuesto y total SEPARADOS, y el desglose en llano")
        void cotizacionConDesglose() throws Exception {
            when(cu30.cotizar(any(), any()))
                    .thenReturn(new CU30CotizarComision.SalidaCotizacion(
                            COTIZACION,
                            bob("15.00"),
                            bob("1.95"),
                            bob("16.95"),
                            List.of(
                                    new CalculoDeComision.LineaDesglose(
                                            "COMISION", "1,5 % del monto retirado", bob("15.00")),
                                    new CalculoDeComision.LineaDesglose("IVA", "13 % sobre la comision", bob("1.95"))),
                            OffsetDateTime.of(2026, 3, 15, 15, 0, 0, 0, ZoneOffset.UTC),
                            true));

            cotizar(CUERPO)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.cotizacionId").value(COTIZACION.toString()))
                    // Separados: si viajara solo el total, el usuario no podria
                    // distinguir lo que cobra la plataforma de lo que se lleva el fisco.
                    .andExpect(jsonPath("$.montoComision.monto").value("15.00"))
                    .andExpect(jsonPath("$.montoImpuesto.monto").value("1.95"))
                    .andExpect(jsonPath("$.montoTotal.monto").value("16.95"))
                    // En lenguaje llano: es lo que se lee antes de aceptar.
                    .andExpect(jsonPath("$.desglose[0].detalle").value("1,5 % del monto retirado"))
                    .andExpect(jsonPath("$.desglose[1].monto.monto").value("1.95"))
                    // Y hasta cuando vale: una cotizacion sin vencimiento se acepta
                    // meses despues con el tarifario viejo.
                    .andExpect(jsonPath("$.validaHasta").exists());
        }

        @Test
        @DisplayName("CU-30 · 200 cuando el reintento devuelve la cotización que ya existía")
        void reintento() throws Exception {
            when(cu30.cotizar(any(), any()))
                    .thenReturn(new CU30CotizarComision.SalidaCotizacion(
                            COTIZACION, bob("15.00"), bob("1.95"), bob("16.95"), List.of(), null, false));

            cotizar(CUERPO)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esNueva").value(false));
        }

        @Test
        @DisplayName("CU-30 · la clave de la CABECERA y el monto base llegan intactos al cálculo")
        void loQueLlegaAlCalculo() throws Exception {
            when(cu30.cotizar(any(), any()))
                    .thenReturn(new CU30CotizarComision.SalidaCotizacion(
                            COTIZACION, bob("15.00"), bob("1.95"), bob("16.95"), List.of(), null, true));

            cotizar(CUERPO).andExpect(status().isCreated());

            var capturada = ArgumentCaptor.forClass(CU30CotizarComision.EntradaCotizacion.class);
            verify(cu30).cotizar(capturada.capture(), any());
            var entrada = capturada.getValue();

            org.assertj.core.api.Assertions.assertThat(entrada.claveIdempotencia())
                    .isEqualTo(CLAVE);
            org.assertj.core.api.Assertions.assertThat(entrada.montoBase()).isEqualByComparingTo(bob("1000.00"));
            org.assertj.core.api.Assertions.assertThat(entrada.codigoTarifario())
                    .isEqualTo("TAR-2026");
            org.assertj.core.api.Assertions.assertThat(entrada.referenciaId()).isEqualTo(REFERENCIA);
            // Sin descuento ni grupo declarados, llegan vacios y no nulos.
            org.assertj.core.api.Assertions.assertThat(entrada.descuento()).isEmpty();
            org.assertj.core.api.Assertions.assertThat(entrada.grupoId()).isEmpty();
        }

        @Test
        @DisplayName("CU-30 · 400: un tipo de referencia que el contrato no enumera")
        void referenciaFueraDelContrato() throws Exception {
            cotizar(CUERPO.replace("ORDEN_RETIRO", "UNA_APUESTA")).andExpect(status().isBadRequest());
            verifyNoInteractions(cu30);
        }

        @Test
        @DisplayName("CU-30 · 400: sin monto base no hay nada que cotizar")
        void faltaElMontoBase() throws Exception {
            cotizar(
                            """
                            {"codigoTarifario":"TAR-2026","hechoGenerador":"RETIRO",
                             "referenciaTipo":"ORDEN_RETIRO",
                             "referenciaId":"b5000000-0000-4000-8000-000000000003"}
                            """)
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu30);
        }

        @Test
        @DisplayName("CU-30 · aceptar la cotización contesta si quedó aceptada")
        void aceptar() throws Exception {
            when(cu30.aceptar(eq(COTIZACION), any())).thenReturn(true);

            mvc.perform(post("/comisiones/cotizaciones/{id}/aceptacion", COTIZACION)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aceptada").value(true));
        }
    }

    @Test
    @DisplayName("CU-33 · devolver una comisión exige REVERSO_AUTORIZAR: cobrarla no alcanza")
    void devolverNoSeHaceConElPermisoDeCobrar() throws Exception {
        // Quien cobra la comision no puede ademas devolverla: seria poder mover el
        // ingreso de la plataforma en los dos sentidos sin que nadie mas firme.
        mvc.perform(post("/comisiones/{id}/devoluciones", DEVENGO)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(cu33);
    }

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

    @Test
    @DisplayName("CU-30 · aceptar una cotización exige BILLETERA_OPERAR: quien no la tiene recibe 403 y nada se acepta")
    void aceptarCotizacionSinPermiso() throws Exception {
        mvc.perform(post("/comisiones/cotizaciones/{id}/aceptacion", COTIZACION)
                        .with(Sesiones.como("PARTICIPANTE", "REVERSO_AUTORIZAR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/comisiones/cotizaciones/{id}/aceptacion", COTIZACION))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu30);
    }

    @Test
    @DisplayName(
            "CU-31 · anotar el cobro de una comisión exige BILLETERA_OPERAR: otro permiso recibe 403 y no se cobra")
    void anotarCobroSinPermiso() throws Exception {
        mvc.perform(post("/comisiones/devengos/{id}/cobros", DEVENGO)
                        .with(Sesiones.como("PARTICIPANTE", "REVERSO_AUTORIZAR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formaCobro\":\"DEBITO_BILLETERA\",\"exitoso\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/comisiones/devengos/{id}/cobros", DEVENGO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(cu31);
    }
}
