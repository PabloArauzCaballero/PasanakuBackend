package bo.aportaya.grupos.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
import bo.aportaya.grupos.aplicacion.CU64TraspasoPorSubasta;
import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * CU-64 por subasta · las tres rutas que usaba {@code entregas}: quien puede llamarlas y que contestan. RETIRADAS
 * (ADR-059, 2026-12-02): el orden de cobro es inamovible; responden 410 {@code AP-CU64-07} sin efecto.
 */
@PruebaWeb(
        value = GruposController.class,
        properties = {
            "aportaya.tarifas.codigo-tarifario=TAR-2026",
            "aportaya.grupo.afinidad-neutra=0.50",
            "aportaya.grupo.servicio-de-licencia=http://cumplimiento:8080",
            "aportaya.grupo.tope-de-reenvios-de-invitacion=3",
        })
@MockitoBean(
        types = {
            bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo.class,
            bo.aportaya.grupos.aplicacion.CanjearInvitacion.class,
            CU20CrearGrupo.class,
            CU59CalcularPlazo.class,
            CU64TraspasarCupo.class,
            CU65Retirarse.class,
            CU68Postular.class,
            bo.aportaya.grupos.aplicacion.CU68AceptarIngreso.class,
            InvitacionesWeb.class,
            AdmisionDelGrupo.class,
            CU69Invitar.class,
            RespuestasAOtrosServicios.class,
            IntegrantesDelGrupo.class,
            GruposDeBackoffice.class,
        })
class GruposSubastaWebTest {

    private static final UUID GRUPO = UUID.fromString("c6400000-0000-4000-8000-000000000001");
    private static final UUID CUPO = UUID.fromString("c6400000-0000-4000-8000-000000000002");
    private static final UUID SALIENTE = UUID.fromString("c6400000-0000-4000-8000-000000000003");
    private static final UUID ENTRANTE = UUID.fromString("c6400000-0000-4000-8000-000000000004");
    private static final UUID TRASPASO = UUID.fromString("c6400000-0000-4000-8000-000000000005");
    private static final String CLAVE = "c6400000-0000-4000-8000-0000000000ff";
    private static final String TRASPASAR = "/grupos/" + GRUPO + "/cupos/" + CUPO + "/traspasos-por-subasta";
    private static final String CUERPO = "{\"subastaId\":\"" + UUID.randomUUID() + "\",\"ganadorUsuarioId\":\""
            + UUID.randomUUID() + "\",\"salienteParticipanteId\":\"" + SALIENTE + "\"}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU64TraspasoPorSubasta porSubasta;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    @Test
    @DisplayName("Un participante cualquiera no puede pasar un cupo por subasta: 403 y el caso de uso ni se toca")
    void unParticipanteNoTraspasa() throws Exception {
        mvc.perform(post(TRASPASAR)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isForbidden());
        verifyNoInteractions(porSubasta);
    }

    @Test
    @DisplayName("Sin sesion: 401")
    void sinSesion() throws Exception {
        mvc.perform(post(TRASPASAR)
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(porSubasta);
    }

    @Test
    @DisplayName("Con la identidad de servicio de entregas: 410 AP-CU64-07, la subasta se retiro y nada se traspasa")
    void elServicioDeEntregasRecibeRetirada() throws Exception {
        mvc.perform(post(TRASPASAR)
                        .with(Sesiones.como("SERVICIO_ENTREGAS", "SERVICIO_ENTREGAS"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU64-07"));
        verifyNoInteractions(porSubasta);
    }

    @Test
    @DisplayName("Un campo de mas en el cuerpo se rechaza (lista blanca): 400 y no se traspasa nada")
    void campoDeMas() throws Exception {
        mvc.perform(post(TRASPASAR)
                        .with(Sesiones.como("SERVICIO_ENTREGAS", "SERVICIO_ENTREGAS"))
                        .header("Idempotency-Key", CLAVE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CUERPO.replace("{", "{\"precio\":\"1.00\",")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(porSubasta);
    }

    @Test
    @DisplayName("Subastabilidad y elegibilidad: 410 AP-CU64-07 sin preguntarle nada a nadie (ADR-059)")
    void consultasRetiradas() throws Exception {
        mvc.perform(get("/grupos/" + GRUPO + "/cupos/" + CUPO + "/subastabilidad")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU64-07"));
        mvc.perform(get("/grupos/" + GRUPO + "/elegibilidad-para-subasta")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.codigo").value("AP-CU64-07"));
        verifyNoInteractions(porSubasta, consultas, afuera);
    }
}
