package bo.aportaya.plataforma.web.plazo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.PlazoDelPedido;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/** {@link FiltroDePlazo} · que contesta un pedido que paso su plazo, y a quien no alcanza. */
class FiltroDePlazoTest {

    private final HandlerExceptionResolver errores = (pedido, respuesta, manejador, fallo) -> {
        var e = (ServicioNoDisponible) fallo;
        respuesta.setStatus(503);
        respuesta.setHeader("codigo", e.codigo().valor());
        return new ModelAndView();
    };

    private static MockHttpServletRequest pedido(boolean conClave) {
        var p = new MockHttpServletRequest("POST", "/billetera/retiros");
        if (conClave) {
            p.addHeader("Idempotency-Key", "k-1");
        }
        return p;
    }

    private MockHttpServletResponse pasar(MockHttpServletRequest pedido, FilterChain operacion) throws Exception {
        var respuesta = new MockHttpServletResponse();
        var plazo = new FiltroDePlazo(Duration.ofMillis(150), errores);
        new TomaDelPedido().doFilter(pedido, respuesta, (p, r) -> plazo.doFilter(p, r, operacion));
        assertThat(PlazoDelPedido.restante())
                .as("no queda para el pedido que sigue en este hilo")
                .isEmpty();
        return respuesta;
    }

    private static void tardar() {
        long hasta = System.nanoTime() + 250_000_000L;
        while (System.nanoTime() < hasta) {
            LockSupport.parkNanos(1_000_000);
        }
    }

    private static FilterChain contesta(int estado, boolean tarde) {
        return (p, r) -> {
            assertThat(PlazoDelPedido.restante()).isPresent();
            if (tarde) {
                tardar();
            }
            ((HttpServletResponse) r).setStatus(estado);
            r.getWriter().print("x");
            // Como hace Spring al terminar de escribir el JSON.
            r.flushBuffer();
        };
    }

    @Test
    @DisplayName("correcto · a tiempo no toca nada, ni el rechazo; tarde pero hecho, sale como se hizo")
    void noToca() throws Exception {
        assertThat(pasar(pedido(true), contesta(201, false)).getStatus()).isEqualTo(201);
        assertThat(pasar(pedido(true), contesta(422, false)).getStatus()).isEqualTo(422);
        var hecho = pasar(pedido(true), contesta(201, true));
        assertThat(hecho.getStatus()).isEqualTo(201);
        assertThat(hecho.getContentAsString()).isEqualTo("x");
    }

    @Test
    @DisplayName("limite · vencido, un fallo o un rechazo es 503 «no sabemos todavia», y un error tambien")
    void vencido() throws Exception {
        for (int estado : new int[] {500, 422, 409}) {
            var r = pasar(pedido(true), contesta(estado, true));
            assertThat(r.getStatus()).as("" + estado).isEqualTo(503);
            assertThat(r.getHeader("codigo")).isEqualTo("AP-CU00-03");
            assertThat(r.getContentAsString()).isEmpty();
        }
        assertThat(pasar(pedido(true), (p, r) -> {
                            tardar();
                            throw new IllegalStateException("cortada");
                        })
                        .getStatus())
                .isEqualTo(503);
    }

    @Test
    @DisplayName("limite · lo que se espero antes de llegar a la operacion tambien cuenta")
    void cuentaDesdeQueSeToma() throws Exception {
        var pedido = pedido(true);
        var respuesta = new MockHttpServletResponse();
        var plazo = new FiltroDePlazo(Duration.ofMillis(150), errores);
        new TomaDelPedido().doFilter(pedido, respuesta, (p, r) -> {
            tardar();
            plazo.doFilter(p, r, (p2, r2) -> {
                assertThat(PlazoDelPedido.vencido()).isTrue();
                ((HttpServletResponse) r2).setStatus(500);
            });
        });
        assertThat(respuesta.getStatus()).isEqualTo(503);
    }

    @Test
    @DisplayName("invalido · sin clave no hay plazo; un error a tiempo sale como es; un plazo de cero no arranca")
    void sinPlazo() throws Exception {
        assertThat(pasar(pedido(false), (p, r) -> {
                            assertThat(PlazoDelPedido.restante()).isEmpty();
                            tardar();
                            ((HttpServletResponse) r).setStatus(500);
                        })
                        .getStatus())
                .isEqualTo(500);
        assertThatThrownBy(() -> pasar(pedido(true), (p, r) -> {
                    throw new IllegalStateException("otra cosa");
                }))
                .hasMessage("otra cosa");
        assertThat(PlazoDelPedido.restante()).isEmpty();
        assertThatThrownBy(() -> new FiltroDePlazo(Duration.ZERO, errores))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
