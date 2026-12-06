package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.AlmacenNoDisponible;
import bo.aportaya.publicidad.socios.infraestructura.AlmacenDelSocioPorMinio;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R0-641 #10 (regla 98.2.1 y 98.2.3) · el adaptador del almacen contra un S3 que NO RESPONDE a tiempo (doble declarado:
 * un servidor HTTP de verdad en el loopback que demora 2,5 s; mas no, porque cerrarlo espera a su handler): corta en su
 * timeout explicito (400 ms) con 503 (AlmacenNoDisponible)
 * y, llena la ventana del circuito, deja de llamar y falla al instante. Sin URL, falla cerrado sin red.
 */
class AlmacenDelSocioPorMinioTest {

    static AlmacenDelSocioPorMinio almacen(String url, ConfiguracionDeCircuito circuito) {
        return new AlmacenDelSocioPorMinio(
                url,
                "usuario-sintetico",
                "clave-sintetica",
                "aportaya-archivos",
                Duration.ofMillis(300),
                Duration.ofMillis(400),
                circuito);
    }

    @Test
    @DisplayName("inválido: con el almacén colgado, guardar corta en su timeout (< 2 s) con AlmacenNoDisponible")
    void cortaEnElTimeout() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "", 2_500)) {
            var a = almacen(s.url(), ConfiguracionDeCircuito.porOmision());
            long inicio = System.nanoTime();
            assertThatThrownBy(() -> a.guardar("socios/prueba", new byte[] {1, 2, 3}, "image/png"))
                    .isInstanceOf(AlmacenNoDisponible.class);
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(2));
        }
    }

    @Test
    @DisplayName("inválido: llena la ventana de fallos, el circuito se abre y la siguiente llamada falla sin esperar")
    void circuitoAbierto() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "", 800)) {
            var a = almacen(s.url(), new ConfiguracionDeCircuito(2, 50, Duration.ofSeconds(30), 1));
            for (int i = 0; i < 2; i++) {
                assertThatThrownBy(() -> a.leer("socios/prueba/x")).isInstanceOf(AlmacenNoDisponible.class);
            }
            long inicio = System.nanoTime();
            assertThatThrownBy(() -> a.leer("socios/prueba/x"))
                    .isInstanceOf(AlmacenNoDisponible.class)
                    .hasMessageContaining("circuito abierto");
            assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofMillis(200));
        }
    }

    @Test
    @DisplayName("límite: sin URL configurada, guardar y leer fallan cerrado (503) sin tocar la red")
    void sinConfigurar() {
        var a = almacen("", ConfiguracionDeCircuito.porOmision());
        assertThatThrownBy(() -> a.guardar("socios/prueba", new byte[] {1}, "image/png"))
                .isInstanceOf(AlmacenNoDisponible.class)
                .hasMessageContaining("sin configurar");
        assertThatThrownBy(() -> a.leer("x")).isInstanceOf(AlmacenNoDisponible.class);
    }
}
