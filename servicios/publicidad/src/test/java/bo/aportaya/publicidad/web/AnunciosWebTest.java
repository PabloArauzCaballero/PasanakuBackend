package bo.aportaya.publicidad.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.aplicacion.AnuncioNoEncontrado;
import bo.aportaya.publicidad.aplicacion.CU183GestionarAnuncio;
import bo.aportaya.publicidad.aplicacion.ImagenesDeAnuncio;
import bo.aportaya.publicidad.aplicacion.MostrarAnuncioEnLaApp;
import bo.aportaya.publicidad.aplicacion.PropiedadDeAnunciante;
import bo.aportaya.publicidad.dominio.Desempeno;
import bo.aportaya.publicidad.dominio.LugarDeAnuncio;
import bo.aportaya.publicidad.dominio.PublicoDeAnuncio;
import bo.aportaya.publicidad.dominio.anuncios.Anuncio;
import bo.aportaya.publicidad.dominio.anuncios.AnuncioMostrado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** ADR-087 · {@code /anuncios}: quien puede que, y que cada pantalla reciba solo lo suyo. */
@PruebaWeb(AnunciosController.class)
class AnunciosWebTest {

    private static final UUID ID = UUID.fromString("a1870000-0000-4000-8000-0000000000aa");
    private static final String CLAVE = "a1870000-0000-4000-8000-0000000000bb";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU183GestionarAnuncio gestion;

    @MockitoBean
    private ImagenesDeAnuncio imagenes;

    @MockitoBean
    private MostrarAnuncioEnLaApp app;

    @MockitoBean
    private PropiedadDeAnunciante propiedad;

    @Test
    @DisplayName("la app recibe el anuncio sin costo ni datos de facturacion, y 204 si no hay")
    void loQueVeLaApp() throws Exception {
        when(app.mostrar(eq(LugarDeAnuncio.INICIO), eq("ANDROID"), any(), any()))
                .thenReturn(Optional.of(new AnuncioMostrado(
                        ID,
                        "Oferta",
                        Optional.empty(),
                        "publicidad/anuncios/x",
                        Optional.of(ID),
                        Optional.of("Socio"))));

        mvc.perform(post("/anuncios/lugares/INICIO/vistas")
                        .param("plataforma", "ANDROID")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anunciante").value("Socio"))
                .andExpect(content().string(not(containsString("costo"))))
                .andExpect(content().string(not(containsString("publicidad/anuncios"))));

        when(app.mostrar(eq(LugarDeAnuncio.GRUPOS), any(), any(), any())).thenReturn(Optional.empty());
        mvc.perform(post("/anuncios/lugares/GRUPOS/vistas")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("el nombre de una persona que anuncia no se muestra a otras")
    void sinNombreDePersona() throws Exception {
        when(app.mostrar(any(), any(), any(), any()))
                .thenReturn(Optional.of(new AnuncioMostrado(
                        ID,
                        "Mi grupo",
                        Optional.empty(),
                        "publicidad/anuncios/x",
                        Optional.empty(),
                        Optional.empty())));

        mvc.perform(post("/anuncios/lugares/INICIO/vistas")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(jsonPath("$.anunciante").value("Alguien de la comunidad"))
                .andExpect(jsonPath("$.socioId").doesNotExist());
    }

    @Test
    @DisplayName("un lugar que no esta en la lista no existe: ni la billetera ni el pago")
    void lugarCerrado() throws Exception {
        for (String lugar : new String[] {"BILLETERA", "PAGO", "RETIRO"}) {
            mvc.perform(post("/anuncios/lugares/" + lugar + "/vistas")
                            .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                            .header("Idempotency-Key", CLAVE))
                    .andExpect(status().isNotFound());
        }
        verifyNoInteractions(app);
    }

    @Test
    @DisplayName("la vista de otra persona responde 404")
    void vistaAjena() throws Exception {
        doThrow(new AnuncioNoEncontrado("Ese anuncio no existe.")).when(app).tocar(any(), any());
        mvc.perform(post("/anuncios/vistas/" + ID + "/toque")
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sin vistas, el backoffice recibe SIN_MEDICION y ningun porcentaje")
    void sinMedicion() throws Exception {
        when(gestion.ver(eq(ID), any())).thenReturn(anuncio());
        mvc.perform(get("/anuncios/campanas/" + ID)
                        .with(Sesiones.como("APROBADOR_PUBLICIDAD", "PUBLICIDAD_APROBAR_CAMPANA")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreDelLugar").value("Pantalla de inicio"))
                .andExpect(jsonPath("$.desempeno.medicion").value("SIN_MEDICION"))
                .andExpect(jsonPath("$.desempeno.porcentajeDeToques").doesNotExist());
    }

    @Test
    @DisplayName("aprobar no alcanza para pausar ni para subir; participar no alcanza para gestionar")
    void permisos() throws Exception {
        mvc.perform(post("/anuncios/campanas/" + ID + "/pausa")
                        .with(Sesiones.como("APROBADOR_PUBLICIDAD", "PUBLICIDAD_APROBAR_CAMPANA"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        mvc.perform(get("/anuncios/campanas").with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/anuncios/campanas").with(Sesiones.como("ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(gestion);
    }

    @Test
    @DisplayName(
            "quien anuncia pausa y reanuda como tal; solo los permisos de la plataforma cuentan como la plataforma")
    void quienPausa() throws Exception {
        when(gestion.pausar(any(), anyBoolean(), any())).thenReturn(anuncio());
        when(gestion.reanudar(any(), anyBoolean(), any())).thenReturn(anuncio());
        String[][] quienes = {
            {"ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR", "false"},
            {"OPERADOR", "PUBLICIDAD_ANUNCIANTES", "true"},
            {"MARKETING", "PUBLICIDAD_ADMINISTRAR", "true"}
        };
        for (var q : quienes) {
            clearInvocations(gestion);
            for (String paso : new String[] {"pausa", "reanudacion"}) {
                mvc.perform(post("/anuncios/campanas/" + ID + "/" + paso)
                                .with(Sesiones.como(q[0], q[1]))
                                .header("Idempotency-Key", UUID.randomUUID().toString()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.pausadoPorLaPlataforma").value(false));
            }
            boolean laPlataforma = Boolean.parseBoolean(q[2]);
            verify(gestion).pausar(eq(ID), eq(laPlataforma), any());
            verify(gestion).reanudar(eq(ID), eq(laPlataforma), any());
        }
    }

    @Test
    @DisplayName("un anunciante no sube imagenes en nombre de otro")
    void anuncianteAjeno() throws Exception {
        doThrow(new AccessDeniedException("ajeno")).when(propiedad).exigirAnunciante(any(), any(), any());
        mvc.perform(multipart("/anuncios/imagenes")
                        .file(new MockMultipartFile("archivo", "x.png", MediaType.IMAGE_PNG_VALUE, new byte[] {1}))
                        .param("anuncianteId", ID.toString())
                        .param("titulo", "Oferta")
                        .with(Sesiones.como("ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR"))
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        verifyNoInteractions(imagenes);
    }

    @Test
    @DisplayName("la imagen sale con su tipo real y sin que el navegador lo adivine")
    void imagen() throws Exception {
        when(imagenes.contenidoDeLaPieza(eq(ID), any()))
                .thenReturn(new ImagenesDeAnuncio.Contenido(new byte[] {1, 2}, "image/png"));
        mvc.perform(get("/anuncios/imagenes/" + ID + "/contenido")
                        .with(Sesiones.como("MODERADOR_CONTENIDO", "PUBLICIDAD_MODERAR")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    @DisplayName(
            "recurso ajeno: un anunciante no ve, no pausa ni reanuda lo de otro, y nadie abre la imagen de otra vista")
    void recursoAjeno() throws Exception {
        var otro = Sesiones.como("ANUNCIANTE", "PUBLICIDAD_CAMPANA_GESTIONAR");
        doThrow(new AccessDeniedException("ajeno")).when(propiedad).exigirCampana(any(), any(), any());
        doThrow(new AccessDeniedException("ajeno")).when(propiedad).exigirPieza(any(), any(), any());
        when(app.imagen(any(), any())).thenThrow(new AnuncioNoEncontrado("Ese anuncio no existe."));

        mvc.perform(get("/anuncios/campanas/{campanaId}", ID).with(otro)).andExpect(status().isForbidden());
        mvc.perform(post("/anuncios/campanas/{campanaId}/pausa", ID).with(otro).header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        mvc.perform(post("/anuncios/campanas/{campanaId}/reanudacion", ID)
                        .with(otro)
                        .header("Idempotency-Key", CLAVE))
                .andExpect(status().isForbidden());
        mvc.perform(get("/anuncios/imagenes/{piezaId}/contenido", ID).with(otro))
                .andExpect(status().isForbidden());
        mvc.perform(get("/anuncios/vistas/{impresionId}/imagen", ID)
                        .with(Sesiones.como("PARTICIPANTE", "PARTICIPANTE")))
                .andExpect(status().isNotFound());
        verifyNoInteractions(gestion, imagenes);
    }

    private static Anuncio anuncio() {
        var cien = new BigDecimal("100.00");
        return new Anuncio(
                ID,
                ID,
                false,
                "Campaña",
                "Socio SRL",
                "ACTIVA",
                false,
                Optional.of("SIN_LUGAR"),
                OffsetDateTime.now(),
                Optional.empty(),
                cien,
                cien,
                "BOB",
                "CPM",
                cien,
                Optional.of(3),
                LugarDeAnuncio.INICIO,
                "Todas las personas",
                Optional.of(PublicoDeAnuncio.TODAS),
                ID,
                "Oferta",
                Optional.empty(),
                new Desempeno(0, 0, true, 0, BigDecimal.ZERO));
    }
}
