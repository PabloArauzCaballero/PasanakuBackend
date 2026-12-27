package bo.aportaya.grupos.trabajos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import bo.aportaya.grupos.aplicacion.AvisarRepartoDelCierre;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

/** CU-215 · el ajuste para volver a mandar los avisos del cierre, leido del {@code application.yml} real. */
class AvisoDelRepartoDelCierreTest {

    private final AvisarRepartoDelCierre avisar = mock(AvisarRepartoDelCierre.class);

    private static String ajuste(String variable) throws IOException {
        var entorno = new StandardEnvironment();
        entorno.getPropertySources()
                .addLast(new org.springframework.core.env.MapPropertySource(
                        "despliegue", java.util.Map.of("GRUPOS_REPARTO_REEMITIR_DESDE", variable)));
        for (var fuente : new YamlPropertySourceLoader().load("yml", new ClassPathResource("application.yml"))) {
            entorno.getPropertySources().addLast(fuente);
        }
        return entorno.getProperty("aportaya.grupos.trabajos.reparto-del-cierre.reemitir-desde");
    }

    @Test
    @DisplayName("Con la variable vacía no se vuelve a mandar nada; con fecha y zona, desde ese momento")
    void ajustes() throws IOException {
        new AvisoDelRepartoDelCierre(avisar, ajuste("")).correr();
        verify(avisar).avisar(anyInt(), eq(AvisarRepartoDelCierre.NADA), any());

        new AvisoDelRepartoDelCierre(avisar, ajuste("2026-12-28T10:00:00-04:00")).correr();
        verify(avisar).avisar(anyInt(), eq(OffsetDateTime.parse("2026-12-28T10:00:00-04:00")), any());
    }

    @Test
    @DisplayName("Sin zona, o mal escrita, el servicio no levanta")
    void malEscrita() throws IOException {
        String sinZona = ajuste("2026-12-28T10:00:00");
        assertThat(sinZona).isNotBlank();
        assertThatThrownBy(() -> new AvisoDelRepartoDelCierre(avisar, sinZona))
                .isInstanceOf(DateTimeParseException.class);
    }
}
