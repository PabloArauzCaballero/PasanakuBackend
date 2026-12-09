package bo.aportaya.aportes.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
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
 * El contrato HTTP de {@code /aportes}: por donde entra el dinero.
 *
 * <p>Lo que se fija aca y no en {@code CU21Test}: que el <b>reintento se distinga en el
 * estado HTTP</b>. El caso de uso ya garantiza que dos cobros con la misma clave
 * producen un solo pago; lo que el cliente necesita ademas es poder saber cual de las
 * dos cosas paso, y eso vive en el {@code 201} contra el {@code 200}. Si las dos
 * respondieran igual, un cliente que reintenta por timeout no podria distinguir «se
 * acredito recien» de «ya estaba», y la unica salida seria preguntar — que es
 * exactamente lo que la clave de idempotencia existe para evitar.
 */
@PruebaWeb(AportesController.class)
class AportesControllerWebTest {

    private static final UUID OBLIGACION = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001");
    private static final UUID PAGO = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000002");
    private static final UUID PARTICIPANTE = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000003");
    private static final String CLAVE = "bbbbbbbb-0000-4000-8000-0000000000ff";

    private static final String COBRO =
            """
            {
              "monto": {"monto": "350.00", "moneda": "BOB"},
              "canal": "BILLETERA_MOVIL",
              "referenciaProveedor": "REF-000123"
            }
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU21CobrarAporte cu21;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.CU21PagarConSaldo conSaldo;

    @MockitoBean
    private ConsultarEstadoDelParticipante estados;

    @MockitoBean
    private bo.aportaya.aportes.aplicacion.HechosDeGrupos grupos;

    private static final java.util.UUID DUENO = java.util.UUID.fromString("a2100000-0000-4000-8000-000000000001");
    private static final java.util.UUID PERIODO = java.util.UUID.fromString("a2100000-0000-4000-8000-000000000002");

    /** Por omision: la obligacion es de quien paga y el periodo esta abierto; cada caso cambia lo suyo. */
    @org.junit.jupiter.api.BeforeEach
    void admisible() {
        when(cu21.contextoDe(any(), any()))
                .thenReturn(java.util.Optional.of(new CU21CobrarAporte.ContextoDeObligacion(DUENO, PERIODO)));
        when(grupos.admisibilidad(DUENO, PERIODO))
                .thenReturn(java.util.Optional.of(
                        new bo.aportaya.aportes.aplicacion.HechosDeGrupos.Admisibilidad(true, true)));
    }

    // El recaudo del periodo tiene su propia prueba (RecaudoWebTest).
    @MockitoBean
    private bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo generarObligaciones;

    @MockitoBean
    private ConsultarRecaudoDelPeriodo recaudos;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static CU21CobrarAporte.SalidaCobro salida(boolean esNuevo) {
        return new CU21CobrarAporte.SalidaCobro(PAGO, OBLIGACION, "PAGADO", bob("0.00"), esNuevo);
    }

    private org.springframework.test.web.servlet.ResultActions cobrar(String cuerpo) throws Exception {
        return mvc.perform(post("/aportes/obligaciones/{id}/pagos", OBLIGACION)
                .with(Sesiones.como("PARTICIPANTE", "BILLETERA_OPERAR"))
                .header("Idempotency-Key", CLAVE)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Nested
    @DisplayName("POST /aportes/obligaciones/{id}/pagos — RETIRADO (D28)")
    class CobrarRetirado {

        @Test
        @DisplayName("correcto · 410 AP-CU21-11 con el cuerpo viejo, y no se cobra ni se consulta nada")
        void responde410SinEfecto() throws Exception {
            cobrar(COBRO)
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU21-11"));
            verifyNoInteractions(cu21, conSaldo, grupos);
        }

        @Test
        @DisplayName("limite · 410 con cualquier canal valido del contrato (incluidos los manuales retirados)")
        void ignoraElCanal() throws Exception {
            cobrar(COBRO.replace("BILLETERA_MOVIL", "EFECTIVO_AL_ORGANIZADOR"))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU21-11"));
            verifyNoInteractions(cu21, conSaldo, grupos);
        }

        @Test
        @DisplayName("invalido · un cuerpo que ni el esquema acepta: 400 y no se cobra (la validacion va antes)")
        void cuerpoFueraDelEsquema() throws Exception {
            cobrar("{\"canal\":\"TRUEQUE\"}").andExpect(status().isBadRequest());
            verifyNoInteractions(cu21, conSaldo, grupos);
        }

        @Test
        @DisplayName("invalido · sin sesion: 401, a quien no puede invocarla no se le cuenta que existio")
        void sinSesion() throws Exception {
            mvc.perform(post("/aportes/obligaciones/{id}/pagos", OBLIGACION)
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(COBRO))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(cu21, conSaldo);
        }

        @Test
        @DisplayName("invalido · sin BILLETERA_OPERAR: 403")
        void sinPermiso() throws Exception {
            mvc.perform(post("/aportes/obligaciones/{id}/pagos", OBLIGACION)
                            .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(COBRO))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu21, conSaldo);
        }
    }

    // El controlador tambien responde el recaudo diario (CU-51, carril A · H8): sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario recaudosDiarios;

    // El controlador tambien responde la primera cuota (R-GRP-20): sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota primeraCuota;
}
