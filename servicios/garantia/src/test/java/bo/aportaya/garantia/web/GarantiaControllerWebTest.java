package bo.aportaya.garantia.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverConCifrasDeSusDuenos;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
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
 * CU-29, CU-66 y CU-67 · devolver el fondo, reemplazar un cupo y disolver el grupo.
 *
 * <p>Las tres son operaciones de cierre, y todas terminan repartiendo plata. Lo que la
 * capa web fija es que <b>el reparto viaje completo y cuadrado</b>: quién aportó
 * cuánto, cuánto se devuelve y cuánto se cobra. Un total sin el detalle obliga a cada
 * participante a creer en la suma, y el sentido de un pasanaku es exactamente lo
 * contrario.
 */
@PruebaWeb(GarantiaController.class)
class GarantiaControllerWebTest {

    private static final UUID GRUPO = UUID.fromString("b3000000-0000-4000-8000-000000000001");
    private static final UUID FONDO = UUID.fromString("b3000000-0000-4000-8000-000000000002");
    private static final UUID DISOLUCION = UUID.fromString("b3000000-0000-4000-8000-000000000003");
    private static final UUID REEMPLAZO = UUID.fromString("b3000000-0000-4000-8000-000000000004");
    private static final UUID PARTICIPANTE = UUID.fromString("b3000000-0000-4000-8000-000000000005");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AdministradorDelGrupo administradorDelGrupo;

    @MockitoBean
    private CU66ReemplazarParticipante cu66;

    @MockitoBean
    private ReclamosEnCurso reclamosEnCurso;

    @MockitoBean
    private CU67DisolverGrupo cu67;

    @MockitoBean
    private CU67DisolverConCifrasDeSusDuenos disolver;

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Nested
    @DisplayName("CU-29 · devolver el fondo de garantía")
    class DevolverFondo {

        @Test
        @DisplayName(
                "F1.L2.M03 · devolver el fondo a pedido responde 410 AP-CU29-06: el cuerpo no decide la devolucion")
        void devolucionAPedidoRetirada() throws Exception {
            mvc.perform(post("/garantia/fondos/{grupoId}/devolucion", GRUPO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"grupoCerrado\":true,\"deudasVivas\":0}"))
                    .andExpect(status().isGone())
                    .andExpect(jsonPath("$.codigo").value("AP-CU29-06"));
        }

        @Test
        @DisplayName("CU-29 · 400: sin decir si el grupo está cerrado, que el contrato exige")
        void faltaElEstadoDelGrupo() throws Exception {
            mvc.perform(post("/garantia/fondos/{id}/devolucion", GRUPO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"deudasVivas\":0}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("CU-67 · disolver el grupo")
    class Disolucion {

        private static final String CUERPO =
                """
                {"causal":"MORA_GENERALIZADA","motivo":"seis de diez cupos en mora por tres periodos"}
                """;

        @Test
        @DisplayName("CU-67 · 201 con la masa repartida y la liquidación de cada participante")
        void disolucionCuadrada() throws Exception {
            when(disolver.iniciar(any(), any(), any(), any()))
                    .thenReturn(new CU67DisolverGrupo.SalidaDisolucion(
                            DISOLUCION,
                            "INICIADA",
                            bob("3000.00"),
                            bob("2000.00"),
                            bob("1000.00"),
                            List.of(new CuadreDeDisolucion.Liquidacion(
                                    PARTICIPANTE, bob("1200.00"), bob("0.00"), bob("1200.00"), bob("0.00"))),
                            true));

            mvc.perform(post("/garantia/grupos/{id}/disolucion", GRUPO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.masaARepartir.monto").value("3000.00"))
                    // A devolver y a cobrar por separado: en una disolucion hay quien
                    // recibe y quien todavia debe, y sumarlos escondería a los segundos.
                    .andExpect(jsonPath("$.totalADevolver.monto").value("2000.00"))
                    .andExpect(jsonPath("$.totalACobrar.monto").value("1000.00"))
                    .andExpect(jsonPath("$.liquidaciones[0].aDevolver.monto").value("1200.00"))
                    .andExpect(jsonPath("$.esNueva").value(true));
            // H1.S2.M2: al caso de uso solo llegan el grupo de la RUTA, la causal y el motivo; las cifras las leen sus
            // duenos.
            verify(disolver)
                    .iniciar(
                            org.mockito.ArgumentMatchers.eq(GRUPO),
                            org.mockito.ArgumentMatchers.eq("MORA_GENERALIZADA"),
                            org.mockito.ArgumentMatchers.eq("seis de diez cupos en mora por tres periodos"),
                            any());
            verifyNoInteractions(cu67);
        }

        @Test
        @DisplayName("CU-67 · iniciar dos veces la misma disolución responde 200, no abre otra")
        void disolucionRepetida() throws Exception {
            when(disolver.iniciar(any(), any(), any(), any()))
                    .thenReturn(new CU67DisolverGrupo.SalidaDisolucion(
                            DISOLUCION, "INICIADA", bob("0.00"), bob("0.00"), bob("0.00"), List.of(), false));

            mvc.perform(post("/garantia/grupos/{id}/disolucion", GRUPO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.esNueva").value(false));
        }

        @Test
        @DisplayName(
                "H1.S2.M2 · 400: un cuerpo que todavia trae las cifras (retiradas en 5.0.0) no llega al caso de uso")
        void lasCifrasYaNoSeMandan() throws Exception {
            for (String campo : new String[] {
                "\"totalAportado\":{\"monto\":\"12000.00\",\"moneda\":\"BOB\"}",
                "\"totalEntregado\":{\"monto\":\"9000.00\",\"moneda\":\"BOB\"}",
                "\"masaDisponible\":{\"monto\":\"3000.00\",\"moneda\":\"BOB\"}",
                "\"posiciones\":[]"
            }) {
                mvc.perform(post("/garantia/grupos/{id}/disolucion", GRUPO)
                                .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CUERPO.replace("}\n", "," + campo + "}\n")))
                        .andExpect(status().isBadRequest());
            }
            verifyNoInteractions(cu67);
            verifyNoInteractions(disolver);
        }

        @Test
        @DisplayName("CU-67 · 400: una causal de disolución que el contrato no enumera")
        void causalFueraDelContrato() throws Exception {
            mvc.perform(post("/garantia/grupos/{id}/disolucion", GRUPO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(CUERPO.replace("MORA_GENERALIZADA", "SE_PELEARON")))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(cu67);
        }

        @Test
        @DisplayName("CU-67 · el cierre deja constancia de cuándo se cerró")
        void cierre() throws Exception {
            when(cu67.cerrar(eq(DISOLUCION), any()))
                    .thenReturn(new CU67DisolverGrupo.SalidaCierre(
                            DISOLUCION, "CERRADA", OffsetDateTime.of(2026, 4, 1, 12, 0, 0, 0, ZoneOffset.UTC)));

            mvc.perform(post("/garantia/disoluciones/{id}/cierre", DISOLUCION)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CERRADA"))
                    .andExpect(jsonPath("$.cerradaEn").exists());
        }
    }

    @Nested
    @DisplayName("CU-66 · reemplazar un cupo caído")
    class Reemplazo {

        @Test
        @DisplayName("CU-66 · la ejecución dice qué deuda asume el entrante y cuál retiene el saliente")
        void laDeudaNoSeEvapora() throws Exception {
            when(cu66.ejecutar(eq(REEMPLAZO), any()))
                    .thenReturn(new CU66ReemplazarParticipante.SalidaReemplazo(
                            REEMPLAZO, "EJECUTADO", bob("0.00"), bob("700.00"), true));

            mvc.perform(post("/garantia/reemplazos/{id}/ejecucion", REEMPLAZO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("EJECUTADO"))
                    // Que entre alguien nuevo no borra lo que debia el que se fue: si
                    // estos dos numeros no viajaran, la deuda desapareceria en el cambio.
                    .andExpect(jsonPath("$.deudaAsumidaPorElEntrante.monto").value("0.00"))
                    .andExpect(jsonPath("$.deudaRetenidaPorElSaliente.monto").value("700.00"));
        }

        @Test
        @DisplayName("CU-66 · aprobar contesta si quedó aprobado, y nada más")
        void aprobar() throws Exception {
            when(cu66.aprobar(eq(REEMPLAZO), any())).thenReturn(true);

            mvc.perform(post("/garantia/reemplazos/{id}/aprobacion", REEMPLAZO)
                            .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.aprobado").value(true));
        }
    }
}
