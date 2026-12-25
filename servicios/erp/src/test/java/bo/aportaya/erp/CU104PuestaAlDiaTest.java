package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCobro;
import bo.aportaya.erp.aplicacion.CU104CobrarCuenta.EntradaCuenta;
import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.ConsultarListadosDeErp;
import bo.aportaya.erp.aplicacion.PonerAlDiaElLibro;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Falta;
import bo.aportaya.erp.infraestructura.HechosPorInformarRepositorio.Pendiente;
import bo.aportaya.erp.trabajos.ControlDiarioDelLibro;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-096 · lo aprobado, pagado, abierto y cobrado antes de informar llega al libro, una vez. Con el rol del servicio. */
class CU104PuestaAlDiaTest extends EscenarioDeAnulacion {

    private static final String EVENTO =
            """
            SELECT id::text AS id, estado, payload::text AS payload FROM erp.evento_dominio
             WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?
            """;

    private final PonerAlDiaElLibro puesta =
            new EnTransaccion(new Datos(dsl), new HechosPorInformarRepositorio(), new Outbox("erp"));
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    private UUID facturaId;
    private UUID pagoId;
    private UUID cuentaId;
    private UUID cobroId;

    /** En el servicio la transaccion la abre Spring; aca, la prueba, y con el rol del servicio. */
    private static final class EnTransaccion extends PonerAlDiaElLibro {
        EnTransaccion(Datos datos, HechosPorInformarRepositorio hechos, Outbox outbox) {
            super(datos, hechos, outbox);
        }

        @Override
        public List<Pendiente> sinInformar(Optional<Pendiente> despuesDe, int limite, ContextoSesion ctx) {
            return transaccion.execute(t -> super.sinInformar(despuesDe, limite, ctx));
        }

        @Override
        public boolean informar(Pendiente pendiente, ContextoSesion ctx) {
            return Boolean.TRUE.equals(transaccion.execute(t -> super.informar(pendiente, ctx)));
        }

        @Override
        public int reenviar(int dias, ContextoSesion ctx) {
            return transaccion.execute(t -> super.reenviar(dias, ctx));
        }

        @Override
        public Control controlar(ContextoSesion ctx) {
            return transaccion.execute(t -> super.controlar(ctx));
        }
    }

    /** Los cuatro documentos como quedaron antes de que el ERP informara: existen y el libro no sabe de ellos. */
    @BeforeEach
    void deAntes() {
        facturaId = aprobada(factura("300.00", enPeriodo(3))).facturaId();
        pagar(pago(facturaId, "120.50"));
        pagoId = pagoDe(facturaId);
        cuentaId = abrir();
        cobroId = transaccion
                .execute(t -> cobroCU.cobrar(
                        new EntradaCobro(cuentaId, new BigDecimal("40.25"), "TRANSFERENCIA", UUID.randomUUID()),
                        aprobador))
                .cobroId();
        olvidar();
    }

    private UUID abrir() {
        return transaccion.execute(t -> cobroCU.abrir(
                new EntradaCuenta(
                        "VENTA_SERVICIO",
                        UUID.randomUUID(),
                        null,
                        new BigDecimal("90.00"),
                        "BOB",
                        LocalDate.now().plusDays(30)),
                cargador));
    }

    private void olvidar() {
        dslFixtura.execute("DELETE FROM erp.evento_dominio WHERE tipo = 'erp.hecho_contable'");
    }

    private ControlDiarioDelLibro control() {
        return new ControlDiarioDelLibro(puesta, metricas, 6);
    }

    private int informados(UUID documento) {
        return dslFixtura.fetch(EVENTO, documento).size();
    }

    private String evento(UUID documento, String columna) {
        return dslFixtura.fetchOne(EVENTO, documento).get(columna, String.class);
    }

    private String dato(UUID documento, String campo) {
        try {
            return new ObjectMapper()
                    .readTree(evento(documento, "payload"))
                    .at("/" + campo.replace('.', '/'))
                    .asText();
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException(ilegible);
        }
    }

    private int faltan(List<Falta> faltas, String hecho) {
        return faltas.stream()
                .filter(f -> f.hecho().equals(hecho))
                .mapToInt(Falta::cuantos)
                .sum();
    }

    @Test
    @DisplayName("reintento · dos corridas informan una vez cada documento, con su importe y su fecha")
    void dosCorridas() {
        control().correr();
        control().correr();

        assertThat(List.of(facturaId, pagoId, cuentaId, cobroId))
                .allSatisfy(id -> assertThat(informados(id)).isEqualTo(1));
        assertThat(dato(facturaId, "conceptos.TOTAL")).isEqualTo("300.00");
        assertThat(dato(facturaId, "fecha")).isEqualTo(enPeriodo(3).toString());
        assertThat(dato(pagoId, "conceptos.TOTAL")).isEqualTo("120.50");
        assertThat(dato(cuentaId, "conceptos.TOTAL")).isEqualTo("90.00");
        assertThat(dato(cuentaId, "documentoTipo")).isEqualTo("VENTA_SERVICIO");
        assertThat(dato(cobroId, "conceptos.TOTAL")).isEqualTo("40.25");
        assertThat(dato(cobroId, "documentoId")).isEqualTo(dato(cuentaId, "documentoId"));
        assertThat(metricas.find("aportaya.erp.libro.control")
                        .tag("hallazgo", "fallos")
                        .counter())
                .isNull();
    }

    @Test
    @DisplayName("rechaza · lo cargado sin aprobar y lo anulado no se informan")
    void loQueNoCorresponde() {
        UUID sinAprobar = transaccion
                .execute(t -> facturaCU.registrar(factura("10.00", enPeriodo(3)), cargador))
                .facturaId();
        UUID anulada = aprobada(factura("20.00", enPeriodo(3))).facturaId();
        olvidar();
        anular(Tipo.FACTURA, anulada);

        control().correr();

        assertThat(informados(sinAprobar)).isZero();
        assertThat(informados(anulada)).isZero();
        assertThat(anulados(anulada)).isZero();
    }

    @Test
    @DisplayName("concurrencia · se anula entre que se la encuentra y se la informa: no se informa")
    void anuladaEnElMedio() {
        UUID factura = aprobada(factura("20.00", enPeriodo(3))).facturaId();
        olvidar();
        var pendiente = encontrar(factura);
        anular(Tipo.FACTURA, factura);
        assertThat(puesta.informar(pendiente, aprobador)).isFalse();
        assertThat(informados(factura)).isZero();
    }

    @Test
    @DisplayName("concurrencia · dos puestas al dia a la vez informan una sola vez")
    void dosALaVez() throws Exception {
        var pendiente = encontrar(cobroId);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Boolean> una = () -> puesta.informar(pendiente, aprobador);
            var salidas = hilos.invokeAll(List.of(una, una));
            assertThat(List.of(salidas.get(0).get(), salidas.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(informados(cobroId)).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre · dice cuantos siguen sin asiento y deja de contar el que lo tiene")
    void cuentaLosQueFaltan() {
        control().correr();
        dslFixtura.execute(
                "UPDATE erp.evento_dominio SET ocurrido_en = now() - interval '2 days' WHERE tipo = 'erp.hecho_contable'");
        int antes = faltan(puesta.controlar(aprobador).sinAsiento(), "COBRO_REGISTRADO");
        assertThat(antes).isPositive();
        assertThat(faltan(puesta.controlar(aprobador).sinInformar(), "COBRO_REGISTRADO"))
                .isZero();

        enlazar(cobroId);

        assertThat(faltan(puesta.controlar(aprobador).sinAsiento(), "COBRO_REGISTRADO"))
                .isEqualTo(antes - 1);
    }

    @Test
    @DisplayName("reintento · lo publicado sin respuesta vuelve a salir con el mismo identificador; lo asentado no")
    void reenvio() {
        control().correr();
        enlazar(cobroId);
        dslFixtura.execute(
                """
                UPDATE erp.evento_dominio SET estado = 'PUBLICADO', publicado_en = now() - interval '7 days'
                 WHERE tipo = 'erp.hecho_contable'
                """);
        String antes = evento(pagoId, "id");

        control().correr();

        assertThat(evento(pagoId, "id")).isEqualTo(antes);
        assertThat(evento(pagoId, "estado")).isEqualTo("PENDIENTE");
        assertThat(evento(cobroId, "estado")).isEqualTo("PUBLICADO");
    }

    @Test
    @DisplayName("cuadre · una cuenta sin el evento de su apertura no se informa con una fecha inventada: se cuenta")
    void sinFecha() {
        control().correr();
        int antes = faltan(puesta.controlar(aprobador).sinInformar(), "CUENTA_ABIERTA");
        UUID cuenta = abrir();
        olvidar();
        dslFixtura.execute(
                "DELETE FROM erp.evento_dominio WHERE tipo = 'erp.cuenta_por_cobrar_abierta' AND agregado_id = ?",
                cuenta);
        control().correr();
        assertThat(informados(cuenta)).isZero();
        assertThat(faltan(puesta.controlar(aprobador).sinInformar(), "CUENTA_ABIERTA"))
                .isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("cuadre · la lista dice cuantos movimientos de la cuenta no asento el libro; el pago, si lo asento")
    void laListaLoDice() {
        assertThat(sinAsentar()).isEqualTo(2);
        enlazar(cobroId);
        assertThat(sinAsentar()).isEqualTo(1);
        assertThat(transaccion
                        .execute(t -> cu210.pagosDe(facturaId, pide))
                        .get(0)
                        .asientoContableId())
                .isEmpty();
    }

    private int sinAsentar() {
        var filtro = new ConsultarListadosDeErp.Filtro<LocalDate>(List.of(), Optional.empty(), Optional.empty(), 500);
        return transaccion.execute(t -> listadosCU.cuentasPorCobrar(filtro, aprobador)).items().stream()
                .filter(c -> c.cuentaPorCobrarId().equals(cuentaId))
                .findFirst()
                .orElseThrow()
                .sinAsentar();
    }

    private void enlazar(UUID cobro) {
        dslFixtura.execute(
                """
                INSERT INTO erp.enlace_asiento_documento (origen_tipo, origen_id, hecho, asiento_contable_id, enlazado_en)
                VALUES ('COBRO_ERP', ?, 'COBRO_REGISTRADO', ?, now())
                """,
                cobro,
                fixtura.asientoBorrador(idDelPeriodo(3), cargador.usuarioId()));
    }

    private Pendiente encontrar(UUID documento) {
        return puesta.sinInformar(Optional.empty(), 1000, aprobador).stream()
                .filter(p -> p.id().equals(documento))
                .findFirst()
                .orElseThrow();
    }
}
