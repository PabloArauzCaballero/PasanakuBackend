package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-147 con CU-175 · altas a la vez entre si y con un cambio de paquete, contra PostgreSQL real (P2 y P3 de R2). */
class CU147AltasALaVezTest extends BaseDeSocios {

    private UUID socio;
    private UUID admin;

    @BeforeEach
    void negocioSinProductos() {
        socio = socioActivoConProducto();
        admin = vinculado(socio, "ADMIN");
        fixtura.execute(
                "UPDATE publicidad.publicacion_comercial SET estado = 'RETIRADA' WHERE socio_comercial_id = ?", socio);
    }

    private UUID paquete(Integer productos) {
        return cu175.crear(
                        CU175PaquetesDeSocioTest.pedido(productos, 5, true, "HOGAR"),
                        UUID.randomUUID().toString(),
                        sesionDe(usuario()))
                .id();
    }

    private Callable<String> alta(String clave) {
        var ctx = portal(admin);
        return () -> cu147.crear(
                        socio, new Datos("Olla", null, new BigDecimal("10.00"), 1, 1, "HOGAR", null), clave, ctx, false)
                .publicacionId()
                .toString();
    }

    private Callable<String> habilitar(UUID paquete) {
        var ctx = sesionDe(usuario());
        return () -> cu175.habilitar(
                        socio, paquete, "Cambio de prueba", UUID.randomUUID().toString(), ctx)
                .paquete()
                .codigo();
    }

    /** Lo que devolvio cada una, o el codigo con que se rechazo; cualquier otro fallo rompe la prueba. */
    private static List<String> aLaVez(List<Callable<String>> operaciones) throws Exception {
        var largada = new CyclicBarrier(operaciones.size());
        try (var hilos = Executors.newFixedThreadPool(operaciones.size())) {
            var futuros = operaciones.stream()
                    .map(o -> hilos.submit(() -> {
                        largada.await(20, TimeUnit.SECONDS);
                        try {
                            return o.call();
                        } catch (ErrorDeSocio rechazo) {
                            return rechazo.codigo();
                        }
                    }))
                    .toList();
            List<String> salidas = new ArrayList<>();
            for (var f : futuros) {
                salidas.add(f.get(60, TimeUnit.SECONDS));
            }
            return salidas;
        }
    }

    @Test
    @DisplayName(
            "concurrencia: dos altas mientras Operaciones cambia el paquete, 25 vueltas; ninguna se traba con otra")
    void altasYCambioDePaquete() throws Exception {
        UUID uno = paquete(null);
        UUID otro = paquete(null);
        for (int i = 0; i < 25; i++) {
            var salidas = aLaVez(List.of(
                    alta(UUID.randomUUID().toString()),
                    alta(UUID.randomUUID().toString()),
                    habilitar(i % 2 == 0 ? uno : otro)));
            assertThat(salidas).as("vuelta %d", i).noneMatch(s -> s.startsWith("AP-"));
        }
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.publicacion_comercial WHERE socio_comercial_id = ? AND estado = 'BORRADOR'",
                        socio))
                .isEqualTo(50);
    }

    @Test
    @DisplayName(
            "reintento: la misma clave dos veces a la vez en el último lugar devuelve las dos veces el mismo producto")
    void mismaClaveEnElUltimoLugar() throws Exception {
        habilitar(paquete(8)).call();
        for (int i = 0; i < 8; i++) {
            String clave = UUID.randomUUID().toString();
            var salidas = aLaVez(List.of(alta(clave), alta(clave)));
            assertThat(salidas.get(0))
                    .as("vuelta %d", i)
                    .isEqualTo(salidas.get(1))
                    .doesNotStartWith("AP-");
        }
        assertThat(aLaVez(List.of(alta(UUID.randomUUID().toString())))).containsExactly("AP-CU175-05");
    }
}
