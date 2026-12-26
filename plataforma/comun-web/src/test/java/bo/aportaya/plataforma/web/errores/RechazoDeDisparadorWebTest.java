package bo.aportaya.plataforma.web.errores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.web.PruebaWeb;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** El rechazo de un disparador deja en la bitacora que regla salto y desde donde, y nada del resto de su texto. */
@PruebaWeb(ControladorDeEnsayo.class)
class RechazoDeDisparadorWebTest {

    @Autowired
    private MockMvc mvc;

    private final ListAppender<ILoggingEvent> capturado = new ListAppender<>();
    private Logger raiz;

    @BeforeEach
    void escuchar() {
        raiz = (Logger) LoggerFactory.getLogger("bo.aportaya.plataforma.web.errores");
        capturado.start();
        raiz.addAppender(capturado);
    }

    @AfterEach
    void soltar() {
        raiz.detachAppender(capturado);
    }

    @ParameterizedTest(name = "{0} -> {1}, regla={2}")
    @CsvSource({
        "R-GRP-08, WARN, R-GRP-08",
        "R-AUD-01, ERROR, R-AUD-01",
        "R-AUD-05, ERROR, R-AUD-05",
        "historial_estado_webhook, WARN, desconocida",
        "R-GRP-081, WARN, desconocida",
    })
    @DisplayName("se anota la regla y desde donde; el cliente y la bitacora no ven el texto de la base")
    void dejaLaRegla(String empieza, String nivel, String regla) throws Exception {
        String cuerpo = mvc.perform(get("/ensayo/disparador")
                        .param("regla", empieza)
                        .with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("AP-BD-03"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(capturado.list).hasSize(1);
        ILoggingEvent evento = capturado.list.getFirst();
        assertThat(evento.getLevel()).isEqualTo(Level.valueOf(nivel));
        assertThat(evento.getThrowableProxy()).isNull();
        assertThat(evento.getFormattedMessage())
                .contains("regla=" + regla + " ")
                .contains("ControladorDeEnsayo.rechazoDeDisparador:")
                .doesNotContain("persona@ejemplo.test")
                .doesNotContain("tabla_secreta");
        assertThat(cuerpo).doesNotContain("persona@ejemplo.test").doesNotContain(empieza);
    }
}
