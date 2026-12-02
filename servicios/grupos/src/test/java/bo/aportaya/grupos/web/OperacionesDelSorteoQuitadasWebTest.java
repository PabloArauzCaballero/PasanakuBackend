package bo.aportaya.grupos.web;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.aplicacion.CU59CalcularPlazo;
import bo.aportaya.grupos.aplicacion.CU64TraspasarCupo;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * EJEC11 H9 (decision de Pablo, 2026-12-02: en DEV no hay grupos viejos que conservar) · El modelo es uno solo: el
 * orden de cobro lo fija la calificacion al iniciar (CU-137) y es inamovible. Las seis rutas del modelo de sorteo
 * (comprometer y revelar el sorteo, permutar turnos, subastabilidad, elegibilidad y traspaso por subasta) ya NO existen
 * en el contrato ni en el servicio: no responden 410, no responden nada. Reemplaza a {@code TurnosControllerWebTest},
 * {@code GruposSubastaWebTest} y al caso 410 de {@code GruposOrdenDeCobroWebTest}, que probaban la convivencia.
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
class OperacionesDelSorteoQuitadasWebTest {

    private static final UUID GRUPO = UUID.fromString("c6400000-0000-4000-8000-000000000001");
    private static final UUID CUPO = UUID.fromString("c6400000-0000-4000-8000-000000000002");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private Consultas consultas;

    @MockitoBean
    private HechosDeOtrosServicios afuera;

    private MockHttpServletRequestBuilder conCuerpo(MockHttpServletRequestBuilder pedido) {
        return pedido.header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}");
    }

    @Test
    @DisplayName("CU-60 · comprometer y revelar el sorteo ya no existen: 404 y nada se consulta")
    void sorteoQuitado() throws Exception {
        mvc.perform(conCuerpo(post("/grupos/{g}/sorteo", GRUPO)).with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isNotFound());
        mvc.perform(conCuerpo(post("/grupos/{g}/sorteo/revelacion", GRUPO))
                        .with(Sesiones.como("ORGANIZADOR", "GRUPO_ADMINISTRAR")))
                .andExpect(status().isNotFound());
        verifyNoInteractions(consultas, afuera);
    }

    @Test
    @DisplayName("CU-62 · permutar turnos ya no existe: 404 y nada se consulta")
    void permutaQuitada() throws Exception {
        mvc.perform(conCuerpo(post("/turnos/permutas")).with(Sesiones.como("PARTICIPANTE")))
                .andExpect(status().isNotFound());
        verifyNoInteractions(consultas, afuera);
    }

    @Test
    @DisplayName("CU-64 por subasta · subastabilidad, elegibilidad y traspaso por subasta ya no existen: 404")
    void subastaQuitada() throws Exception {
        mvc.perform(get("/grupos/{g}/cupos/{c}/subastabilidad", GRUPO, CUPO)
                        .with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/grupos/{g}/elegibilidad-para-subasta", GRUPO).with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isNotFound());
        mvc.perform(conCuerpo(post("/grupos/{g}/cupos/{c}/traspasos-por-subasta", GRUPO, CUPO))
                        .with(Sesiones.como("SERVICIO_ENTREGAS")))
                .andExpect(status().isNotFound());
        verifyNoInteractions(consultas, afuera);
    }
}
