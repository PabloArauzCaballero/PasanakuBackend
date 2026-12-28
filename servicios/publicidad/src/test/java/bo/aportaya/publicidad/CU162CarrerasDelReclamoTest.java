package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.RetencionEnReclamo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-162 · el interruptor apagado y lo que pasa cuando dos cosas llegan a la vez, contra PostgreSQL real. */
class CU162CarrerasDelReclamoTest extends BaseDeReclamoDeCompra {

    @Test
    @DisplayName(
            "Dado el reclamo de entrega apagado · Cuando el negocio reclama · Entonces recibe AP-CU162-08, no queda nada y no se llama al nucleo")
    void apagado() throws IOException {
        assertThat(Files.readString(Path.of("src/main/resources/application.yml")))
                .contains("habilitado: ${PUBLICIDAD_RECLAMOS_HABILITADOS:false}");
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        CU162ReclamoDeEntrega apagado = servicio(retenciones, false);

        assertThatThrownBy(() -> apagado.reclamar(socio, compra.compraId(), MOTIVO, contextoDe(representante)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU162-08"));

        assertThat(retenciones.claves).isEmpty();
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.compra_a_aliado WHERE id = ? AND reclamo_id IS NOT NULL",
                        compra.compraId()))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.evento_dominio WHERE tipo LIKE 'publicidad.reclamo%'
                         AND payload ->> 'compraId' = ?""",
                        compra.compraId().toString()))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un reclamo ya decidido · Cuando dos ejecuciones terminan a la vez · Entonces hay un solo aviso de terminado y la compra cambia una sola vez")
    void terminarALaVez() throws Exception {
        for (String aFavorDe : List.of("CLIENTE", "NEGOCIO")) {
            Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
            UUID reclamo = reclamar(compra).reclamoId();
            retenciones.alResolver = Resultado.NO_DISPONIBLE;
            resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, aFavorDe));
            retenciones.alResolver = Resultado.HECHO;
            int reservado = stockReservado(oferta);
            // Las dos ya leyeron el reclamo sin terminar cuando siguen: solo la precondicion de la escritura decide.
            CU162ReclamoDeEntrega juntas = servicio(conEncuentro(new CyclicBarrier(2)), true);
            Runnable ejecutar = () -> juntas.ejecutar(compra.compraId(), contextoDe(representante));

            CompletableFuture.allOf(CompletableFuture.runAsync(ejecutar), CompletableFuture.runAsync(ejecutar))
                    .get(30, TimeUnit.SECONDS);

            assertThat(eventos("terminado", reclamo)).hasSize(1);
            assertThat(estado(compra.compraId())).isEqualTo("CLIENTE".equals(aFavorDe) ? "LIBERADA" : "PAGADA");
            assertThat(stockReservado(oferta)).isEqualTo("CLIENTE".equals(aFavorDe) ? reservado - 1 : reservado);
        }
    }

    @Test
    @DisplayName(
            "Dado un reclamo entregado con el codigo · Cuando llega despues la decision a favor del cliente · Entonces no se anota ni se ejecuta y la compra queda PAGADA")
    void decisionTarde() throws IOException {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        UUID reclamo = reclamar(compra).reclamoId();
        confirmar(compra, UUID.randomUUID().toString(), representante);

        resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "CLIENTE"));

        assertThat(estado(compra.compraId())).isEqualTo("PAGADA");
        assertThat(decisionDe(compra)).isNull();
        assertThat(retenciones.resueltas).isEmpty();
        assertThat(eventos("cerrado", reclamo)).hasSize(1);
        assertThat(eventos("terminado", reclamo)).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un reclamo abierto y sin decision · Cuando el codigo y la decision a favor del cliente llegan a la vez · Entonces gana uno solo y la compra y el reclamo cuentan lo mismo")
    void codigoContraDecision() throws Exception {
        for (int vuelta = 0; vuelta < 3; vuelta++) {
            Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
            UUID reclamo = reclamar(compra).reclamoId();
            String codigo = codigoDe(compra);
            var salida = new CyclicBarrier(2);
            var entrega = CompletableFuture.runAsync(() -> {
                encontrarse(salida);
                cu139.confirmarEntrega(
                        compra.compraId(), codigo, UUID.randomUUID().toString(), contextoDe(representante));
            });
            var decision = CompletableFuture.runAsync(() -> {
                encontrarse(salida);
                resoluciones.procesar(UUID.randomUUID(), UUID.randomUUID(), resolucion(compra, reclamo, "CLIENTE"));
            });
            decision.get(30, TimeUnit.SECONDS);
            boolean entrego = entrega.handle((v, e) -> e == null).get(30, TimeUnit.SECONDS);

            assertThat(estado(compra.compraId())).isEqualTo(entrego ? "PAGADA" : "LIBERADA");
            assertThat(decisionDe(compra)).isEqualTo(entrego ? null : "CLIENTE");
            assertThat(eventos("cerrado", reclamo)).hasSize(entrego ? 1 : 0);
            assertThat(eventos("terminado", reclamo)).hasSize(1);
        }
    }

    // ------------------------------------------------------------------ apoyo

    private String decisionDe(Vista compra) {
        return dslFixtura
                .fetchOne("SELECT reclamo_decision FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, String.class);
    }

    private RetencionEnReclamo conEncuentro(CyclicBarrier encuentro) {
        return new RetencionEnReclamo() {
            @Override
            public Respuesta congelar(UUID retencionId, UUID reclamoId, String clave) {
                return retenciones.congelar(retencionId, reclamoId, clave);
            }

            @Override
            public Respuesta resolver(UUID retencionId, UUID reclamoId, String aFavorDe, String clave) {
                encontrarse(encuentro);
                return retenciones.resolver(retencionId, reclamoId, aFavorDe, clave);
            }
        };
    }

    private static void encontrarse(CyclicBarrier encuentro) {
        try {
            encuentro.await(20, TimeUnit.SECONDS);
        } catch (Exception sinPareja) {
            throw new IllegalStateException(sinPareja);
        }
    }
}
