package bo.aportaya.plataforma.web.subidas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.idempotencia.FiltroDeIdempotenciaPersistida;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletInputStream;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/** Condicion 127 · cuantos pedidos con archivos se reciben a la vez, decidido antes de leer el cuerpo. */
class FiltroDeRecepcionTest {

    private static final int MB = 1024 * 1024;
    private static final long PEDIDO_MAXIMO = 4L * MB;

    private final AtomicInteger leidos = new AtomicInteger();
    private final AtomicInteger atendidos = new AtomicInteger();

    /** Doble declarado del manejador comun: traduce la falta de lugar a su estado. */
    private final HandlerExceptionResolver errores = (peticion, respuesta, quien, falla) -> {
        respuesta.setStatus(falla instanceof ServicioNoDisponible ? 503 : 500);
        return new ModelAndView();
    };

    private final FiltroDeRecepcion filtro = conErrores(errores);

    private static FiltroDeRecepcion conErrores(HandlerExceptionResolver errores) {
        return new FiltroDeRecepcion(new CupoDeMemoria(6L * MB, Duration.ZERO, 1, MB), PEDIDO_MAXIMO, errores);
    }

    @Test
    @DisplayName("rechaza con 503 el que no entra, sin leer su cuerpo ni seguir, y al terminar el otro vuelve a entrar")
    void sinLugar() throws Exception {
        FilterChain ocupado = (p, r) -> {
            atendidos.incrementAndGet();
            assertThat(pasar(subida(3 * MB), contar())).isEqualTo(503);
        };
        assertThat(pasar(subida(4 * MB), ocupado)).isEqualTo(200);
        assertThat(atendidos).hasValue(1);
        assertThat(leidos).hasValue(0);
        assertThat(pasar(subida(3 * MB), contar())).isEqualTo(200);
        assertThat(atendidos).hasValue(2);
    }

    @Test
    @DisplayName("limite: sin declarar el peso, o declarando de mas, ocupa el maximo del pedido y no el cupo entero")
    void sinDeclarar() throws Exception {
        for (int declarado : new int[] {-1, 500 * MB}) {
            FilterChain ocupado = (p, r) -> {
                assertThat(pasar(subida(3 * MB), contar())).isEqualTo(503);
                assertThat(pasar(subida(MB), contar())).isEqualTo(200);
            };
            assertThat(pasar(subida(declarado), ocupado)).isEqualTo(200);
        }
        assertThat(atendidos).hasValue(2);
    }

    @Test
    @DisplayName("limite: un pedido sin archivos pasa aunque no haya lugar para recibir mas")
    void pedidoComun() throws Exception {
        FilterChain ocupado = (p, r) -> {
            var comun = new MockHttpServletRequest("POST", "/algo");
            comun.setContentType("application/json");
            assertThat(pasar(comun, contar())).isEqualTo(200);
            assertThat(pasar(new MockHttpServletRequest("GET", "/algo"), contar()))
                    .isEqualTo(200);
        };
        pasar(subida(4 * MB), ocupado);
        assertThat(atendidos).hasValue(2);
    }

    @Test
    @DisplayName("invalido: si lo que sigue falla, el lugar se devuelve igual")
    void falla() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> pasar(subida(4 * MB), (p, r) -> {
                        throw new IllegalStateException("falla de ensayo");
                    }))
                    .isInstanceOf(IllegalStateException.class);
        }
        assertThat(pasar(subida(4 * MB), contar())).isEqualTo(200);
    }

    @Test
    @DisplayName("invalido: si nadie traduce la falta de lugar, no se calla")
    void sinTraductor() throws Exception {
        var mudo = conErrores((p, r, q, f) -> null);
        FilterChain ocupado = (p, r) -> assertThatThrownBy(
                        () -> mudo.doFilter(subida(4 * MB), new MockHttpServletResponse(), contar()))
                .isInstanceOf(ServicioNoDisponible.class);
        mudo.doFilter(subida(4 * MB), new MockHttpServletResponse(), ocupado);
        assertThat(atendidos).hasValue(0);
    }

    @Test
    @DisplayName("limite: corre antes que el filtro de idempotencia, que ya mira las partes")
    void orden() {
        assertThat(FiltroDeRecepcion.ORDEN).isGreaterThan(-100).isLessThan(FiltroDeIdempotenciaPersistida.ORDEN);
    }

    private int pasar(MockHttpServletRequest peticion, FilterChain cadena) {
        var respuesta = new MockHttpServletResponse();
        try {
            filtro.doFilter(peticion, respuesta, cadena);
        } catch (java.io.IOException | jakarta.servlet.ServletException inesperado) {
            throw new AssertionError(inesperado);
        }
        return respuesta.getStatus();
    }

    private FilterChain contar() {
        return (p, r) -> atendidos.incrementAndGet();
    }

    /** Un pedido con archivo que dice pesar eso, y que cuenta si alguien le lee el cuerpo. */
    private MockHttpServletRequest subida(int declarado) {
        var pedido = new MockHttpServletRequest("POST", "/archivos") {
            @Override
            public long getContentLengthLong() {
                return declarado;
            }

            @Override
            public ServletInputStream getInputStream() {
                leidos.incrementAndGet();
                return super.getInputStream();
            }
        };
        pedido.setContentType("multipart/form-data; boundary=x");
        return pedido;
    }
}
