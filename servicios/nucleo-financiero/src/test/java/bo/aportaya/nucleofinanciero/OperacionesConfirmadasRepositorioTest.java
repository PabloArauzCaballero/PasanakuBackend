package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarOperacionesConfirmadas;
import bo.aportaya.nucleofinanciero.dominio.OperacionDelLibro;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.OperacionesConfirmadasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El aviso del libro y la lectura de servicio, con el rol de base {@code svc_nucleo_financiero} (ADR-093): se escribe por
 * el camino real ({@link LibroDeBilletera}) y se lee como lo hara {@code cumplimiento}.
 */
class OperacionesConfirmadasRepositorioTest extends BaseDeBilletera {

    private static final String ESTANDAR = "ESTANDAR";

    private final javax.sql.DataSource fuenteReal = ComoElServicio.conRol("svc_nucleo_financiero");
    private final DSLContext dslReal = DSL.using(new TransactionAwareDataSourceProxy(fuenteReal), SQLDialect.POSTGRES);
    private final TransactionTemplate real = new TransactionTemplate(new DataSourceTransactionManager(fuenteReal));
    private final LibroDeBilletera libro = new LibroDeBilletera();
    private final ConsultarOperacionesConfirmadas consulta =
            new ConsultarOperacionesConfirmadas(new Datos(dslReal), new OperacionesConfirmadasRepositorio());

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private static ContextoSesion con(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private UUID mover(String tipo, String origen, UUID desde, UUID hacia, String monto, UUID quien) {
        Dinero importe = Dinero.de(monto, Moneda.BOB);
        UUID id = UUID.randomUUID();
        return real.execute(t -> new Datos(dslReal)
                .conContexto(
                        contextoDe(quien),
                        d -> libro.registrarVinculada(
                                d,
                                id,
                                tipo,
                                origen,
                                UUID.randomUUID(),
                                "APP",
                                importe,
                                UUID.randomUUID().toString(),
                                Optional.of(quien),
                                List.of(Pata.debito(desde, importe, "prueba"), Pata.credito(hacia, importe, "prueba")),
                                new LibroDeBilletera.Vinculos(
                                        Optional.empty(), asientoDe(d, tipo, id, importe, contextoDe(quien))),
                                OffsetDateTime.now())));
    }

    /** R-CTB-19: una transferencia no entra sin su asiento. */
    private static Optional<UUID> asientoDe(DSLContext d, String tipo, UUID id, Dinero importe, ContextoSesion quien) {
        return "TRANSFERENCIA_P2P".equals(tipo)
                ? Optional.of(Datos.comoSistema(d, () -> FixturaDeEspejo.actual()
                        .transferencia()
                        .asentar(d, id, importe, UUID.randomUUID(), UUID.randomUUID(), quien)))
                : Optional.empty();
    }

    private Optional<OperacionDelLibro> ver(UUID id) {
        return real.execute(t -> consulta.ver(id, con("SERVICIO_CUMPLIMIENTO")));
    }

    @Test
    @DisplayName(
            "rls: el servicio lee la operacion con su titular; en una carga es quien recibe, en una transferencia quien paga")
    void titularDeLaOperacion() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID deAna = fixtura.billetera(ana, ESTANDAR, BigDecimal.ZERO);
        UUID deBeto = fixtura.billetera(beto, ESTANDAR, BigDecimal.ZERO);

        UUID carga = mover("RECARGA", "ORDEN_RECARGA", puente, deAna, "300.00", ana);
        UUID envio = mover("TRANSFERENCIA_P2P", "TRANSFERENCIA_P2P", deAna, deBeto, "100.00", ana);

        assertThat(ver(carga)).hasValueSatisfying(o -> {
            assertThat(o.titularId()).contains(ana);
            assertThat(o.tipo()).isEqualTo("RECARGA");
            assertThat(o.monto()).isEqualByComparingTo(Dinero.de("300.00", Moneda.BOB));
        });
        assertThat(ver(envio)).hasValueSatisfying(o -> assertThat(o.titularId()).contains(ana));
        AvisosDelLibro.verificarUno(dslFixtura, carga);
        AvisosDelLibro.verificarUno(dslFixtura, envio);
        assertThat(ver(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("limite: la pagina sigue el orden del libro, no repite ni saltea, y termina vacia")
    void paginaPorSecuencia() {
        UUID ana = fixtura.usuario();
        UUID deAna = fixtura.billetera(ana, ESTANDAR, BigDecimal.ZERO);
        List<UUID> escritas = List.of(
                mover("RECARGA", "ORDEN_RECARGA", puente, deAna, "10.00", ana),
                mover("RECARGA", "ORDEN_RECARGA", puente, deAna, "20.00", ana),
                mover("RECARGA", "ORDEN_RECARGA", puente, deAna, "30.00", ana));
        long antes = ver(escritas.get(0)).orElseThrow().secuencia() - 1;

        var primera = real.execute(t -> consulta.despuesDe(antes, 2, con("SERVICIO_CUMPLIMIENTO")));
        var segunda =
                real.execute(t -> consulta.despuesDe(primera.getLast().secuencia(), 2, con("SERVICIO_CUMPLIMIENTO")));
        assertThat(primera).extracting(OperacionDelLibro::id).containsExactly(escritas.get(0), escritas.get(1));
        assertThat(segunda).extracting(OperacionDelLibro::id).startsWith(escritas.get(2));
        var vacia = real.execute(t -> consulta.despuesDe(Long.MAX_VALUE, 2, con("SERVICIO_CUMPLIMIENTO")));
        assertThat(vacia).isEmpty();
    }

    @Test
    @DisplayName("la ventana de una persona trae lo suyo desde esa fecha, con el titular de cada una, y nada ajeno")
    void ventanaDeUnaPersona() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID deAna = fixtura.billetera(ana, ESTANDAR, BigDecimal.ZERO);
        UUID deBeto = fixtura.billetera(beto, ESTANDAR, BigDecimal.ZERO);
        OffsetDateTime antes = OffsetDateTime.now().minusMinutes(1);
        UUID carga = mover("RECARGA", "ORDEN_RECARGA", puente, deAna, "300.00", ana);
        UUID envio = mover("TRANSFERENCIA_P2P", "TRANSFERENCIA_P2P", deAna, deBeto, "100.00", ana);
        UUID ajena = mover("RECARGA", "ORDEN_RECARGA", puente, deBeto, "20.00", beto);

        assertThat(deLaPersona(ana, antes, 0, 10))
                .extracting(OperacionDelLibro::id)
                .containsExactly(carga, envio);
        assertThat(deLaPersona(beto, antes, 0, 10))
                .extracting(OperacionDelLibro::id)
                .containsExactly(envio, ajena);
        assertThat(deLaPersona(beto, antes, 0, 10).getFirst().titularId()).contains(ana);
        assertThat(deLaPersona(ana, antes, ver(carga).orElseThrow().secuencia(), 10))
                .extracting(OperacionDelLibro::id)
                .containsExactly(envio);
        assertThat(deLaPersona(ana, antes, 0, 1))
                .extracting(OperacionDelLibro::id)
                .containsExactly(carga);
        assertThat(deLaPersona(ana, OffsetDateTime.now().plusMinutes(1), 0, 10)).isEmpty();
        assertThat(deLaPersona(UUID.randomUUID(), antes, 0, 10)).isEmpty();
    }

    private List<OperacionDelLibro> deLaPersona(UUID quien, OffsetDateTime desde, long despuesDe, int limite) {
        return real.execute(t -> consulta.deLaPersona(quien, desde, despuesDe, limite, con("SERVICIO_CUMPLIMIENTO")));
    }

    @Test
    @DisplayName(
            "concurrencia: la secuencia es el orden de confirmacion, y la cadena enlaza a cada una con la anterior")
    void secuenciaEnOrdenDeConfirmacion() throws Exception {
        long antes = dslFixtura
                .fetchOne("SELECT COALESCE(max(secuencia), 0) FROM nucleo_financiero.transaccion_billetera")
                .get(0, Long.class);
        var barrera = new java.util.concurrent.CyclicBarrier(8);
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(8)) {
            var tareas = java.util.stream.IntStream.range(0, 8)
                    .mapToObj(i -> {
                        UUID quien = fixtura.usuario();
                        UUID suya = fixtura.billetera(quien, ESTANDAR, BigDecimal.ZERO);
                        return hilos.submit(() -> {
                            barrera.await();
                            for (int n = 0; n < 20; n++) {
                                mover("RECARGA", "ORDEN_RECARGA", puente, suya, "1.00", quien);
                            }
                            return true;
                        });
                    })
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isTrue();
            }
        }
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM (
                          SELECT hash_anterior, lag(hash_registro) OVER (ORDER BY secuencia) AS esperado
                            FROM nucleo_financiero.transaccion_billetera WHERE secuencia > ?) t
                         WHERE esperado IS NOT NULL AND hash_anterior IS DISTINCT FROM esperado
                        """,
                        antes))
                .isZero();
    }

    @Test
    @DisplayName("rechaza: una persona, un operador u otro servicio reciben AP-CU41-04 aunque lleguen al caso de uso")
    void soloElServicio() {
        for (String rol : List.of("PARTICIPANTE", "BACKOFFICE", "OFICIAL_CUMPLIMIENTO", "SERVICIO_ENTREGAS")) {
            assertThatThrownBy(() -> real.execute(t -> consulta.ver(UUID.randomUUID(), con(rol))))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().toString()).isEqualTo("AP-CU41-04"));
            assertThatThrownBy(() -> real.execute(t -> consulta.despuesDe(0, 10, con(rol))))
                    .isInstanceOf(ErrorDeNegocio.class);
            assertThatThrownBy(() -> real.execute(
                            t -> consulta.deLaPersona(UUID.randomUUID(), OffsetDateTime.now(), 0, 10, con(rol))))
                    .isInstanceOf(ErrorDeNegocio.class);
        }
    }
}
