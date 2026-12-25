package bo.aportaya.entregas.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.aplicacion.CU22LiquidarEntrega;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El contrato HTTP de {@code /entregas}: los tres pasos por los que sale el dinero.
 *
 * <p>Lo que hace CU-22 se prueba contra PostgreSQL real en {@code CU22Test}. Lo que se
 * prueba aca es lo otro: que la ruta exista, que el cuerpo se convierta bien en los
 * dos sentidos, que el monto viaje como cadena decimal y no como coma flotante, que
 * una entrada invalida muera <b>antes</b> del caso de uso, y que autorizar y ejecutar
 * exijan permisos distintos — que es como se sostiene R-SEG-04, quien autoriza no
 * ejecuta.
 */
@PruebaWeb(EntregasController.class)
class EntregasControllerWebTest {

    private static final UUID ENTREGA = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");
    private static final UUID GRUPO = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002");

    /** Toda operacion con efecto la exige: reintentar tiene que ser seguro. */
    private static final String CLAVE = "aaaaaaaa-0000-4000-8000-0000000000ff";

    /** El cuerpo de antes de 5.0.0: el cliente afirmaba bruto, recaudado y deducciones. */
    private static final String CUERPO_ANTIGUO =
            """
            {
              "grupoId": "aaaaaaaa-0000-4000-8000-000000000002",
              "periodoId": "aaaaaaaa-0000-4000-8000-000000000003",
              "turnoId": "aaaaaaaa-0000-4000-8000-000000000004",
              "cupoId": "aaaaaaaa-0000-4000-8000-000000000005",
              "beneficiarioId": "aaaaaaaa-0000-4000-8000-000000000006",
              "bruto": {"monto": "1200.00", "moneda": "BOB"},
              "recaudado": {"monto": "1200.00", "moneda": "BOB"},
              "deducciones": [],
              "metodoDesembolso": "TRANSFERENCIA_BANCARIA",
              "fechaProgramada": "2026-04-01"
            }
            """;

    @Autowired
    private MockMvc mvc;

    // EJEC10: las lecturas de entregas tienen su propia prueba (LecturaDeEntregasWebTest).

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarMiCobro consultarMiCobro;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.RetomarEntregaFallida retomas;

    @MockitoBean
    private bo.aportaya.entregas.aplicacion.ConsultarEntregas consultasDeEntregas;

    @MockitoBean
    private CU22LiquidarEntrega cu22;

    // El fondeo del pozo tiene su propia prueba (FondeoDelPozoWebTest).
    @MockitoBean
    private CU22EntregarPozoCompleto pozo;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Nested
    @DisplayName("POST /entregas — liquidar (retirada en 5.0.0)")
    class Liquidar {

        @Test
        @DisplayName(
                "rechaza (invalido) · H3.S1.M1: la liquidacion con importes del pedido ya no existe: 405 y no llama al caso de uso")
        void liquidacionRetirada() throws Exception {
            mvc.perform(post("/entregas")
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_EJECUTAR"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO_ANTIGUO))
                    .andExpect(status().isMethodNotAllowed());
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName(
                "rechaza (invalido) · sin sesion tampoco existe: la ruta no distingue entre quien puede y quien no")
        void sinSesion() throws Exception {
            mvc.perform(post("/entregas")
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO_ANTIGUO))
                    .andExpect(status().is4xxClientError());
            verifyNoInteractions(cu22);
        }
    }

    @Nested
    @DisplayName("R-SEG-04 — quien autoriza no ejecuta")
    class SegregacionDeFunciones {

        @Test
        @DisplayName("autorizar exige ENTREGA_AUTORIZAR, y ENTREGA_EJECUTAR no alcanza")
        void autorizarNoSeHaceConElPermisoDeEjecutar() throws Exception {
            mvc.perform(post("/entregas/{id}/autorizacion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_EJECUTAR")))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("ejecutar exige ENTREGA_EJECUTAR, y ENTREGA_AUTORIZAR no alcanza")
        void ejecutarNoSeHaceConElPermisoDeAutorizar() throws Exception {
            mvc.perform(post("/entregas/{id}/ejecucion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_AUTORIZAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"montoEntregado\":{\"monto\":\"1150.00\",\"moneda\":\"BOB\"}}"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName(
                "H3.S2.M1 · con el permiso, autorizar responde 410 AP-CU22-23: la autoriza el sistema, y no llega al caso de uso")
        void autorizarRetirado() throws Exception {
            mvc.perform(post("/entregas/{id}/autorizacion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_AUTORIZAR")))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU22-23"));
            // Sin llamada al caso de uso no hay AUTORIZADA, ni evento en el outbox, ni orden posible.
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("H3.S2.M1 · con cuerpo {evidenciaMfa} tambien es 410: el segundo factor ya no autoriza nada")
        void autorizarConEvidenciaRetirado() throws Exception {
            mvc.perform(post("/entregas/{id}/autorizacion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_AUTORIZAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"evidenciaMfa\":\"aaa.bbb.ccc\"}"))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU22-23"));
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("B-20 · un campo no declarado en el cuerpo de autorizar es 400 (lista blanca, regla 96.2.2)")
        void autorizarConCampoDeMas() throws Exception {
            mvc.perform(post("/entregas/{id}/autorizacion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_AUTORIZAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"evidenciaMfa\":\"x\",\"autorizadaPor\":\"otro\"}"))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("B-20 · sin token, autorizar es 401 y no llega al caso de uso")
        void autorizarSinToken() throws Exception {
            mvc.perform(post("/entregas/{id}/autorizacion", ENTREGA)).andExpect(status().isUnauthorized());
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName(
                "F1.L2.M08 · con el permiso, ejecutar responde 410 AP-CU22-11: la entrega no se cierra con un monto libre")
        void ejecutarRetirado() throws Exception {
            mvc.perform(post("/entregas/{id}/ejecucion", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_EJECUTAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"montoEntregado\":{\"monto\":\"1150.00\",\"moneda\":\"BOB\"}}"))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU22-11"));
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("D35 · con el permiso, refondear a mano responde 410 AP-CU22-25 y no llega al caso de uso")
        void refondearRetirado() throws Exception {
            mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                            .with(Sesiones.como("ORGANIZADOR", "ENTREGA_EJECUTAR"))
                            .header(
                                    "Idempotency-Key",
                                    java.util.UUID.randomUUID().toString()))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU22-25"));
            verifyNoInteractions(cu22);
        }

        @Test
        @DisplayName("D35 · sin el permiso, ni fondear ni refondear llegan al 410: 403")
        void sinPermisoEs403() throws Exception {
            mvc.perform(post("/entregas/{id}/refondeo", ENTREGA)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                            .header(
                                    "Idempotency-Key",
                                    java.util.UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu22);
        }
    }
}
