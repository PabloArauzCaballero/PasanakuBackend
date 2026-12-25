package bo.aportaya.auditoria.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** CU-189 por HTTP: la ruta es publica, asi que lo que importa es todo lo que rechaza. */
@PruebaWeb(PlataformaController.class)
class ErroresDeClienteWebTest {

    private static final String VALIDO =
            """
            {"superficie":"APP_WEB","version":"1.4.0","plataforma":"Chrome 131","pantalla":"/usuarios/4821934?ci=1",
             "tipo":"TypeError","pasos":["abrir (main.dart.js:1:2)","No se encontro a Ana"],
             "sesionId":"00000000-0000-4000-8000-0000000000f1","veces":2}""";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrarOperacionDePlataforma registrar;

    @MockitoBean
    private ConsultarOperacionDePlataforma consultar;

    @MockitoBean
    private CU159GestionarIncidente cu159;

    @MockitoBean
    private CU189RegistrarErrorDeCliente cu189;

    private ResultActions enviar(String cuerpo) throws Exception {
        return mvc.perform(post("/plataforma/errores-de-cliente")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    @Test
    @DisplayName("correcto · sin sesion: 202 sin cuerpo, y al caso de uso llega limpio")
    void recibe() throws Exception {
        enviar(VALIDO).andExpect(status().isAccepted()).andExpect(content().string(""));
        ArgumentCaptor<ErrorDeCliente> llega = ArgumentCaptor.forClass(ErrorDeCliente.class);
        verify(cu189).registrar(llega.capture(), any());
        assertThat(llega.getValue().pantalla()).isEqualTo("/usuarios/:id");
        assertThat(llega.getValue().pasos()).containsExactly("abrir (main.dart.js:1:2)");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "\"veces\":2 | \"veces\":2,\"mensaje\":\"Ana\"",
                "\"veces\":2 | \"veces\":0",
                "\"veces\":2 | \"veces\":1001",
                "\"APP_WEB\" | \"OTRA\"",
                "\"TypeError\" | \"No se encontro a Ana\"",
                "\"/usuarios/4821934?ci=1\" | \"usuarios\"",
                "\"1.4.0\" | \"1.4 de Ana\""
            })
    @DisplayName("invalido · un campo de mas o fuera de su forma: 400 sin llegar al caso de uso")
    void rechaza(String de, String a) throws Exception {
        assertThat(VALIDO).contains(de);
        enviar(VALIDO.replace(de, a)).andExpect(status().isBadRequest());
        verifyNoInteractions(cu189);
    }

    @Test
    @DisplayName("limite · mas de 8 KB: 413 sin leer el cuerpo")
    void grande() throws Exception {
        enviar(VALIDO + " ".repeat(TopeDeCuerpoDeErrores.MAXIMO_EN_BYTES)).andExpect(status().isPayloadTooLarge());
        verifyNoInteractions(cu189);
    }

    @Test
    @DisplayName("limite · demasiados: 429 con Retry-After")
    void demasiados() throws Exception {
        when(cu189.registrar(any(), any())).thenThrow(new LimiteDeUsoExcedido(Duration.ofSeconds(20)));
        enviar(VALIDO).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }
}
