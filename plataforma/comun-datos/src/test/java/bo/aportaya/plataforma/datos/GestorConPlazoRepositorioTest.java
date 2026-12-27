package bo.aportaya.plataforma.datos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.time.Duration;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.transaction.support.TransactionTemplate;

/** {@link GestorConPlazo} contra PostgreSQL real: vencido el plazo no se confirma nada, y la base corta por su lado. */
class GestorConPlazoRepositorioTest {

    private static DataSource fuente;
    private static DSLContext dsl;
    private static TransactionTemplate transaccion;

    @BeforeAll
    static void base() {
        var contenedor = BaseDePrueba.contenedor();
        fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new GestorConPlazo(fuente));
        dsl.execute("CREATE TABLE IF NOT EXISTS public.prueba_de_plazo (n INT PRIMARY KEY, veces INT NOT NULL)");
        // Las dos formas en que la base rechaza recien al confirmar: una restriccion diferida y un disparador diferido.
        dsl.execute(
                """
                CREATE TABLE IF NOT EXISTS public.prueba_de_plazo_hija (
                    madre INT REFERENCES public.prueba_de_plazo (n) ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED);
                CREATE OR REPLACE FUNCTION public.prueba_de_plazo_regla() RETURNS trigger LANGUAGE plpgsql AS
                    $f$ BEGIN RAISE EXCEPTION 'R-PRU-01'; END $f$;
                DROP TRIGGER IF EXISTS regla ON public.prueba_de_plazo_hija;
                CREATE CONSTRAINT TRIGGER regla AFTER INSERT ON public.prueba_de_plazo_hija
                    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW WHEN (NEW.madre = 1)
                    EXECUTE FUNCTION public.prueba_de_plazo_regla()
                """);
    }

    @BeforeEach
    void limpia() {
        dsl.execute("DELETE FROM public.prueba_de_plazo");
        dsl.execute("INSERT INTO public.prueba_de_plazo VALUES (1, 0)");
    }

    private static int veces() {
        return dsl.fetchSingle("SELECT veces FROM public.prueba_de_plazo WHERE n = 1")
                .get(0, Integer.class);
    }

    private static void sumar() {
        dsl.execute("UPDATE public.prueba_de_plazo SET veces = veces + 1 WHERE n = 1");
    }

    private static void con(int ms, Runnable pedido) {
        PlazoDelPedido.abrir(System.nanoTime(), Duration.ofMillis(ms));
        try {
            pedido.run();
        } finally {
            PlazoDelPedido.cerrar();
        }
    }

    private static void esperar(int ms) {
        long hasta = System.nanoTime() + Duration.ofMillis(ms).toNanos();
        while (System.nanoTime() < hasta) {
            java.util.concurrent.locks.LockSupport.parkNanos(1_000_000);
        }
    }

    @Test
    @DisplayName("correcto · a tiempo se confirma; sin plazo todo sigue igual, tambien los topes de la base")
    void aTiempo() {
        con(5_000, () -> {
            transaccion.executeWithoutResult(t -> sumar());
        });
        assertThat(veces()).isEqualTo(1);
        assertThat(PlazoDelPedido.restante()).isEmpty();
        String tope = transaccion.execute(t -> {
            sumar();
            return dsl.fetchSingle("SHOW statement_timeout").get(0, String.class);
        });
        assertThat(tope).isEqualTo("0");
        assertThat(veces()).isEqualTo(2);
    }

    @Test
    @DisplayName("limite · vence despues de la ultima sentencia y antes del COMMIT: se deshace, y repetir funciona")
    void justoAntesDeConfirmar() {
        con(400, () -> {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        dsl.execute("SET LOCAL idle_in_transaction_session_timeout = 0");
                        sumar();
                        esperar(500);
                    }))
                    .isInstanceOf(TransactionTimedOutException.class);
        });
        assertThat(veces()).isZero();
        con(5_000, () -> {
            transaccion.executeWithoutResult(t -> sumar());
        });
        assertThat(veces()).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · si el proceso se congela con la transaccion abierta, la base la cierra sin esperarlo")
    void laBaseCorta() throws Exception {
        con(300, () -> {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        sumar();
                        esperar(900);
                        // Si la base no la hubiera cortado, esto daria 1 y la prueba falla por la asercion, no por el
                        // corte.
                        assertThat(veces()).isEqualTo(-1);
                    }))
                    .isInstanceOf(RuntimeException.class);
        });
        assertThat(veces()).isZero();
    }

    @Test
    @DisplayName("concurrencia · con la fila trabada no espera mas que su plazo, y al destrabarse no queda nada hecho")
    void trabada() throws Exception {
        try (Connection otra = BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            otra.createStatement().execute("SELECT 1 FROM public.prueba_de_plazo WHERE n = 1 FOR UPDATE");
            long desde = System.nanoTime();
            con(700, () -> {
                assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> sumar()))
                        .isInstanceOf(RuntimeException.class);
            });
            assertThat(Duration.ofNanos(System.nanoTime() - desde)).isLessThan(Duration.ofSeconds(3));
            otra.rollback();
        }
        assertThat(veces()).isZero();
    }

    @Test
    @DisplayName("limite · si la conexion se corta al confirmar, a tiempo, tampoco se sabe como termino")
    void seCortaAlConfirmar() {
        con(5_000, () -> {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        sumar();
                        int proceso = dsl.fetchSingle("SELECT pg_backend_pid()").get(0, Integer.class);
                        DSL.using(fuente, SQLDialect.POSTGRES).execute("SELECT pg_terminate_backend(?)", proceso);
                    }))
                    .isInstanceOf(RuntimeException.class);
            assertThat(PlazoDelPedido.vencido()).isFalse();
            assertThat(PlazoDelPedido.sinSaber()).isTrue();
        });
        assertThat(PlazoDelPedido.sinSaber()).isFalse();
    }

    @ParameterizedTest(name = "madre {0}")
    @ValueSource(ints = {99, 1})
    @DisplayName("invalido · si la base lo rechaza recien al confirmar, si se sabe: no se hizo, y no queda en duda")
    void loRechazaAlConfirmar(int madre) {
        con(5_000, () -> {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        sumar();
                        assertThat(dsl.execute("INSERT INTO public.prueba_de_plazo_hija VALUES (?)", madre))
                                .isEqualTo(1);
                    }))
                    .isInstanceOf(RuntimeException.class);
            assertThat(PlazoDelPedido.sinSaber()).isFalse();
        });
        assertThat(veces()).isZero();
    }

    @Test
    @DisplayName("invalido · con el plazo ya vencido no se abre ninguna transaccion")
    void yaVencido() {
        con(-1_000, () -> assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> sumar()))
                .isInstanceOf(TransactionException.class));
        assertThat(veces()).isZero();
    }
}
