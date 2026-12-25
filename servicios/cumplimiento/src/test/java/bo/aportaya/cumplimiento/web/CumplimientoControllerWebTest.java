package bo.aportaya.cumplimiento.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato;
import bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes;
import bo.aportaya.cumplimiento.aplicacion.CU54RegistrarRiesgoOperativo;
import bo.aportaya.cumplimiento.aplicacion.CU55GestionarIncidente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * El contrato HTTP de {@code /cumplimiento}.
 *
 * <p>Cinco permisos, y los tres del final —analista, riesgos, seguridad— corresponden a
 * tres funciones que la norma exige separadas. Que el participante no pueda elevarse su
 * propio nivel de diligencia es el más importante de los tres: sería subirse los
 * límites solo.
 *
 * <p>Los <b>plazos</b> regulatorios de CU-54 y CU-55 se fijan en {@link CumplimientoPlazosWebTest}.
 */
@PruebaWeb(CumplimientoController.class)
class CumplimientoControllerWebTest {

    private static final UUID USUARIO = UUID.fromString("c1000000-0000-4000-8000-000000000001");
    private static final UUID CONTRATO = UUID.fromString("c1000000-0000-4000-8000-000000000002");
    private static final String CLAVE = "c1000000-0000-4000-8000-0000000000ff";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU02ElevarDiligencia cu02;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision cu02Segunda;

    @MockitoBean
    private CU03DeclararPep cu03;

    @MockitoBean
    private CU05AceptarContrato cu05;

    @MockitoBean
    private CU05ConsultarContratosVigentes contratosVigentes;

    @MockitoBean
    private CU54RegistrarRiesgoOperativo cu54;

    @MockitoBean
    private CU55GestionarIncidente cu55;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.ConsultarBandejasLft bandejasLft;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar cu44;

    @MockitoBean
    private bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor decisionLft;

    @Nested
    @DisplayName("CU-05 y CU-02 · nadie se eleva su propio nivel de diligencia")
    class Adhesion {

        @Test
        @DisplayName("CU-05 · aceptar el contrato devuelve el HASH de la evidencia y cuándo se aceptó")
        void aceptarContrato() throws Exception {
            when(cu05.ejecutar(any(), any()))
                    .thenReturn(new CU05AceptarContrato.SalidaAceptacion(
                            UUID.fromString("c1000000-0000-4000-8000-00000000000a"),
                            "ab".repeat(32),
                            OffsetDateTime.of(2026, 3, 15, 14, 30, 0, 0, ZoneOffset.UTC)));

            mvc.perform(
                            post("/cumplimiento/contratos/{id}/aceptaciones", CONTRATO)
                                    .with(Sesiones.como("PARTICIPANTE"))
                                    .header("Idempotency-Key", CLAVE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                    {"usuarioId":"11111111-1111-4111-8111-111111111111","version":3,
                                     "consentimientos":[]}
                                    """))
                    .andExpect(status().isCreated())
                    // El hash es la evidencia de QUE texto acepto: sin el, una version
                    // posterior del contrato reemplaza en silencio lo que se firmo.
                    .andExpect(jsonPath("$.hashEvidencia").value("ab".repeat(32)))
                    .andExpect(jsonPath("$.aceptadoEn").exists());
        }

        @Test
        @DisplayName("CU-02 · un PARTICIPANTE no puede elevar su propio nivel de diligencia")
        void nadieSeElevaSolo() throws Exception {
            // Elevar la diligencia sube los limites de operacion. Que lo pudiera pedir
            // el propio interesado seria subirse el techo sin que nadie lo evalue.
            mvc.perform(post("/cumplimiento/usuarios/{id}/diligencia", USUARIO)
                            .with(Sesiones.como("PARTICIPANTE"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu02);
        }

        @Test
        @DisplayName(
                "CU-02 · el aprobador sale del token: un cuerpo con aprobadaPor o segundaRevisionPor se rechaza con 400 y no llega al caso de uso (contrato 2.0.0)")
        void elAprobadorNoVieneDelCuerpo() throws Exception {
            for (String campo : new String[] {"aprobadaPor", "segundaRevisionPor"}) {
                mvc.perform(post("/cumplimiento/usuarios/{id}/diligencia", USUARIO)
                                .with(Sesiones.como("ANALISTA_CUMPLIMIENTO"))
                                .header("Idempotency-Key", CLAVE)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"nivelDestino\":\"ESTANDAR\",\"documentos\":[],\"" + campo
                                        + "\":\"11111111-1111-4111-8111-111111111111\"}"))
                        .andExpect(status().isBadRequest());
            }
            verifyNoInteractions(cu02);
        }

        @Test
        @DisplayName("CU-02 · la segunda revision exige permiso de analista, y quien la da es el actor del token")
        void segundaRevisionSoloDelAnalista() throws Exception {
            var ruta = "/cumplimiento/diligencias/{id}/segunda-revision";
            mvc.perform(post(ruta, USUARIO).with(Sesiones.como("PARTICIPANTE")).header("Idempotency-Key", CLAVE))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu02Segunda);

            when(cu02Segunda.ejecutar(any(), any()))
                    .thenReturn(new CU02ElevarDiligencia.SalidaDiligencia(USUARIO, "COMPLETA", List.of(), List.of()));
            mvc.perform(post(ruta, USUARIO)
                            .with(Sesiones.como("ANALISTA_CUMPLIMIENTO"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("COMPLETA"));
        }

        @Test
        @DisplayName("CU-02 · los límites nuevos viajan con la moneda de su tope (contrato 1.1.0)")
        void limitesNuevosConMoneda() throws Exception {
            when(cu02.ejecutar(any(), any()))
                    .thenReturn(new CU02ElevarDiligencia.SalidaDiligencia(
                            UUID.fromString("c1000000-0000-4000-8000-00000000000b"),
                            "COMPLETA",
                            java.util.List.of(),
                            java.util.List.of(
                                    new CU02ElevarDiligencia.TopeNuevo("APORTE", "700.00", "USD", "SEMANA"),
                                    new CU02ElevarDiligencia.TopeNuevo("APORTE", "9000.00", "BOB", "ANIO"))));

            mvc.perform(
                            post("/cumplimiento/usuarios/{id}/diligencia", USUARIO)
                                    .with(Sesiones.como("ANALISTA_CUMPLIMIENTO"))
                                    .header("Idempotency-Key", CLAVE)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            """
                                    {"nivelDestino":"ESTANDAR","documentos":[]}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.limitesNuevos[0].monto").value("700.00"))
                    .andExpect(jsonPath("$.limitesNuevos[0].moneda").value("USD"))
                    .andExpect(jsonPath("$.limitesNuevos[1].moneda").value("BOB"));
        }

        @Test
        @DisplayName("CU-03 · declarar PEP es del propio usuario: el analista no declara por él")
        void elAnalistaNoDeclaraPorElUsuario() throws Exception {
            mvc.perform(post("/cumplimiento/usuarios/{id}/pep", USUARIO)
                            .with(Sesiones.como("ANALISTA_CUMPLIMIENTO"))
                            .header("Idempotency-Key", CLAVE)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"esPep\":true}"))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(cu03);
        }
    }

    // Las colas del backoffice (carril A · H9) cuelgan del controlador: sin este doble no carga.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private TableroDeCumplimientoWeb tableroDeCumplimiento;

    // Las acciones del backoffice (carril A · H9) cuelgan de los controladores: sin este doble no cargan.
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private AccionesDeCumplimientoWeb accionesDeCumplimiento;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private AfectadosPorIncidenteWeb afectadosPorIncidente;
}
