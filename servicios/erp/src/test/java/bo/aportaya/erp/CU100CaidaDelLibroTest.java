package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.infraestructura.LibroContablePorHttp;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S5.M1 · regla 98.8.4: con el libro de {@code nucleo-financiero} apagado, CU-100 NO cierra el periodo —rechaza con
 * AP-CU100-06 y no escribe constancia ni cambia el estado— y con dos monedas tampoco (AP-CU100-07). Caso de uso real,
 * PostgreSQL real y ADAPTADOR REAL ({@link LibroContablePorHttp}) contra un servidor HTTP de verdad que se apaga
 * ({@link DependidoDeEnsayo}). Vivo, el mismo cierre pasa.
 */
class CU100CaidaDelLibroTest extends BaseDeErp {

    // Rango propio: los ejercicios viven en el mismo contenedor que el resto de las pruebas de erp (2100-3000
    // ocupados).
    private static final AtomicInteger ANIO = new AtomicInteger(3300);

    private CU100AbrirCerrarPeriodo contra(DependidoDeEnsayo libro) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new CU100AbrirCerrarPeriodo(
                new Datos(dsl),
                new PeriodoRepositorio(),
                new LibroContablePorHttp(
                        RestClient.builder().requestFactory(fabrica),
                        libro.urlBase(),
                        new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 3),
                        CredencialDeServicio.fija("token-de-servicio-erp")),
                new Outbox("erp"),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
    }

    private UUID enero(ContextoSesion ctx, int anio) {
        UUID ejercicio =
                transaccion.execute(t -> periodoCU.abrirEjercicio(anio, ctx)).ejercicioId();
        return dslFixtura
                .fetchOne("SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 1", ejercicio)
                .get(0, UUID.class);
    }

    private static String respuesta(UUID periodo, String totales) {
        return "{\"periodoId\":\"" + periodo + "\",\"totales\":[" + totales + "],\"saldos\":[]}";
    }

    private static String total(String monto, String moneda) {
        return "{\"debe\":{\"monto\":\"%s\",\"moneda\":\"%s\"},\"haber\":{\"monto\":\"%s\",\"moneda\":\"%s\"}}"
                .formatted(monto, moneda, monto, moneda);
    }

    @Test
    @DisplayName(
            "rechaza el cierre con AP-CU100-06 si el libro de nucleo-financiero esta apagado: sin constancia y el periodo sigue ABIERTO; vivo, cierra")
    void caidaDelLibro() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        UUID enero = enero(ctx, ANIO.incrementAndGet());

        try (var libro = new DependidoDeEnsayo().responder(200, respuesta(enero, total("1500.00", "BOB")))) {
            var cu100 = contra(libro);
            libro.caer();

            assertThatThrownBy(() -> cu100.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU100-06"));
            assertThat(contar(
                            "SELECT count(*)::int FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?",
                            enero))
                    .isZero();
            assertThat(contar(
                            "SELECT count(*)::int FROM erp.periodo_contable WHERE id = ? AND estado = 'ABIERTO'",
                            enero))
                    .isEqualTo(1);

            libro.levantar();
            var salida = cu100.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx);
            assertThat(salida.totalDebe()).isEqualByComparingTo("1500.00");
            assertThat(contar(
                            "SELECT count(*)::int FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?",
                            enero))
                    .isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "rechaza el cierre con AP-CU100-07 si el periodo tiene asientos en BOB y en USD: no se sella una suma de monedas")
    void monedasMezcladas() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        UUID enero = enero(ctx, ANIO.incrementAndGet());

        try (var libro = new DependidoDeEnsayo()
                .responder(200, respuesta(enero, total("700.00", "BOB") + "," + total("100.00", "USD")))) {
            assertThatThrownBy(() -> contra(libro).cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU100-07"));
            assertThat(contar(
                            "SELECT count(*)::int FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?",
                            enero))
                    .isZero();
        }
    }
}
