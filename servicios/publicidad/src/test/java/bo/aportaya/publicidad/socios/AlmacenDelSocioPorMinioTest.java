package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.AlmacenNoDisponible;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio.ArchivoInexistente;
import bo.aportaya.publicidad.socios.infraestructura.AlmacenDelSocioPorMinio;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R0-641 #10 (regla 98.2.1 y 98.2.3) · el adaptador del almacen contra un S3 que NO RESPONDE a tiempo (doble declarado:
 * un servidor HTTP de verdad en el loopback que demora 30 s y suelta al cerrar): corta en su tiempo limite explicito
 * (400 ms) con 503 (AlmacenNoDisponible) y, llena la ventana del circuito, deja de llamar y falla al instante. Sin URL, falla cerrado sin red.
 */
class AlmacenDelSocioPorMinioTest {

    /** Sin tiempo limite, la llamada terminaria bien a los 30 s: que corte se ve en el error, no en el reloj. */
    private static final long MUCHO_MAS_QUE_EL_LIMITE = 30_000;

    static AlmacenDelSocioPorMinio almacen(String url, ConfiguracionDeCircuito circuito) {
        return new AlmacenDelSocioPorMinio(
                url,
                "usuario-sintetico",
                "clave-sintetica",
                "aportaya-archivos",
                Duration.ofMillis(300),
                Duration.ofMillis(400),
                circuito,
                new SimpleMeterRegistry());
    }

    @Test
    @DisplayName("inválido: con el almacén colgado, guardar corta en su tiempo límite con AlmacenNoDisponible")
    void cortaEnElTimeout() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "", MUCHO_MAS_QUE_EL_LIMITE)) {
            var a = almacen(s.url(), ConfiguracionDeCircuito.porOmision());
            assertThatThrownBy(() -> a.guardar("socios/prueba", new byte[] {1, 2, 3}, "image/png"))
                    .isInstanceOf(AlmacenNoDisponible.class)
                    .hasCauseInstanceOf(SocketTimeoutException.class);
            assertThat(s.pedidos)
                    .as("llego al almacen y no espero su respuesta")
                    .hasPositiveValue();
        }
    }

    @Test
    @DisplayName("inválido: llena la ventana de fallos, el circuito se abre y la siguiente llamada no sale a la red")
    void circuitoAbierto() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "", MUCHO_MAS_QUE_EL_LIMITE)) {
            var a = almacen(s.url(), new ConfiguracionDeCircuito(2, 50, Duration.ofSeconds(30), 1));
            for (int i = 0; i < 2; i++) {
                assertThatThrownBy(() -> a.leer("socios/prueba/x")).isInstanceOf(AlmacenNoDisponible.class);
            }
            int antes = s.pedidos.get();
            assertThatThrownBy(() -> a.leer("socios/prueba/x"))
                    .isInstanceOf(AlmacenNoDisponible.class)
                    .hasMessageContaining("circuito abierto");
            assertThat(s.pedidos).as("con el circuito abierto no se llama").hasValue(antes);
        }
    }

    @Test
    @DisplayName("límite: un archivo que no está se distingue de un almacén caído, se cuenta y no abre el circuito")
    void archivoInexistente() throws Exception {
        String noEsta = "<?xml version=\"1.0\"?><Error><Code>NoSuchKey</Code><Key>x</Key></Error>";
        try (var s = new ServidorHttpDePrueba(404, noEsta, 0, "application/xml")) {
            var metricas = new SimpleMeterRegistry();
            var a = new AlmacenDelSocioPorMinio(
                    s.url(),
                    "usuario-sintetico",
                    "clave-sintetica",
                    "aportaya-archivos",
                    Duration.ofSeconds(2),
                    Duration.ofSeconds(2),
                    new ConfiguracionDeCircuito(2, 50, Duration.ofSeconds(30), 1),
                    metricas);
            assertThat(metricas.get("aportaya.publicidad.archivos.faltantes")
                            .counter()
                            .count())
                    .as("la cuenta existe desde el arranque")
                    .isZero();
            for (int i = 0; i < 4; i++) {
                assertThatThrownBy(() -> a.leer("socios/prueba/x")).isInstanceOf(ArchivoInexistente.class);
            }
            assertThat(metricas.get("aportaya.publicidad.archivos.faltantes")
                            .counter()
                            .count())
                    .isEqualTo(4);
        }
    }

    @Test
    @DisplayName("invalido: si quien escribe el contenido se corta, guardar falla y no queda un objeto a medias")
    void escrituraCortada() throws Exception {
        try (var s = new ServidorHttpDePrueba(200, "", 0)) {
            var a = almacen(s.url(), ConfiguracionDeCircuito.porOmision());
            assertThatThrownBy(() -> a.guardarEscribiendo(
                            "socios/prueba",
                            salida -> {
                                salida.write(new byte[1000]);
                                throw new java.io.IOException("corte de ensayo");
                            },
                            "application/zip"))
                    .isInstanceOf(AlmacenNoDisponible.class);
            assertThat(s.pedidos).as("nada llego al almacen").hasValue(0);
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
