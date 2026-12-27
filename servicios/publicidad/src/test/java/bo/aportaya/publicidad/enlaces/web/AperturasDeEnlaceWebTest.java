package bo.aportaya.publicidad.enlaces.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import bo.aportaya.publicidad.enlaces.aplicacion.AbrirEnlace;
import bo.aportaya.publicidad.enlaces.aplicacion.CU185AdministrarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ConfiguracionDeTiendas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarAperturas;
import bo.aportaya.publicidad.enlaces.aplicacion.ConsultarEnlaces;
import bo.aportaya.publicidad.enlaces.aplicacion.ContadorDeAperturas;
import bo.aportaya.publicidad.enlaces.dominio.Apertura;
import bo.aportaya.publicidad.enlaces.dominio.EnlaceAbierto;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** CU-187 · que se cuenta al abrir un enlace corto y quien puede ver las cuentas. */
@PruebaWeb(EnlacesController.class)
class AperturasDeEnlaceWebTest {

    private static final UUID ID = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CU185AdministrarEnlaces cu185;

    @MockitoBean
    private ConsultarEnlaces consultas;

    @MockitoBean
    private AbrirEnlace abrir;

    @MockitoBean
    private ConfiguracionDeEnlaces configuracion;

    @MockitoBean
    private ContadorDeAperturas contador;

    @MockitoBean
    private ConsultarAperturas aperturas;

    @MockitoBean
    private ConfiguracionDeTiendas tiendas;

    @Test
    @DisplayName("publica: cuenta clic o escaneo, y marca aparte la vista previa; si no hay destino no cuenta")
    void cuenta() throws Exception {
        when(tiendas.destino(any(), any(), any())).thenAnswer(i -> i.getArgument(0));
        when(abrir.abrir(eq("abc"), any()))
                .thenReturn(Optional.of(new EnlaceAbierto(ID, "https://aportaya.example/x", "WEB")));
        mvc.perform(get("/enlaces/ir/abc").header("User-Agent", "Mozilla/5.0"));
        mvc.perform(get("/enlaces/ir/abc?via=qr").header("User-Agent", "Mozilla/5.0"));
        mvc.perform(get("/enlaces/ir/abc").header("User-Agent", "Mozilla/5.0").header("X-Metodo-Original", "HEAD"));
        var contadas = ArgumentCaptor.forClass(Apertura.class);
        verify(contador, org.mockito.Mockito.times(3)).contar(contadas.capture(), any());
        assertThat(contadas.getAllValues())
                .containsExactly(
                        new Apertura(Apertura.ENLACE, ID, Apertura.CLIC, false),
                        new Apertura(Apertura.ENLACE, ID, Apertura.ESCANEO, false),
                        new Apertura(Apertura.ENLACE, ID, Apertura.CLIC, true));

        org.mockito.Mockito.clearInvocations(contador);
        when(abrir.abrir(any(), any())).thenReturn(Optional.empty());
        mvc.perform(get("/enlaces/ir/nada")).andExpect(status().isNotFound());
        verifyNoInteractions(contador);
    }

    @Test
    @DisplayName("matriz negativa: las estadisticas piden uno de los dos permisos")
    void estadisticas() throws Exception {
        mvc.perform(get("/enlaces/{e}/estadisticas", ID).with(Sesiones.como("BACKOFFICE", "PUBLICIDAD_ANUNCIANTES")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/enlaces/{e}/estadisticas", ID)).andExpect(status().isUnauthorized());
        verifyNoInteractions(aperturas);
    }
}
