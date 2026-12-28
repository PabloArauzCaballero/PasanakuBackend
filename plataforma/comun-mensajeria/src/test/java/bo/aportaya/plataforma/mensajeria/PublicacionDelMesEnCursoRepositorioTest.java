package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Tableros · el mes en curso: solo salen, provisorias, las cantidades que se pueden recalcular. */
class PublicacionDelMesEnCursoRepositorioTest extends BaseDePruebaMensajeria {

    private static Datos datos;
    private static TransactionTemplate transaccion;

    @BeforeAll
    static void armar() {
        var c = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    /** Publica de todo un poco, y anota los rangos que le pidieron para el mes abierto. */
    private static final class DeTodo implements CalculadorDeIndicadores {
        final List<LocalDate> finesDelMes = new ArrayList<>();
        int madurez;

        @Override
        public int diasDeMaduracion() {
            return madurez;
        }

        @Override
        public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
            if (periodo.codigo().length() == 7) {
                finesDelMes.add(periodo.rango().fin());
            }
            var importe = Indicador.publicar(
                    new Definicion("CURSO_IMPORTE", Unidad.DINERO, 0, false),
                    Medicion.de(Dinero.de("10.00", Moneda.BOB), 2),
                    null);
            var tasa = Indicador.publicar(
                    new Definicion("CURSO_TASA", Unidad.PORCENTAJE, 0, false), Medicion.tasa(1, 2), null);
            return List.of(
                    Calculado.reconstruible(cantidad("CURSO_CANTIDAD", 3), "Cantidad"),
                    new Calculado(cantidad("CURSO_FOTO", 3), "Foto"),
                    Calculado.reconstruible(cantidad("CURSO_DEL_LIBRO", 3), "Del libro")
                            .soloParaElLibro(),
                    Calculado.reconstruible(cantidad("CURSO_VACIO", 0), "Vacía"),
                    Calculado.reconstruible(importe, "Importe"),
                    Calculado.reconstruible(tasa, "Tasa"));
        }

        private static Indicador cantidad(String codigo, long cuantos) {
            return Indicador.publicar(new Definicion(codigo, Unidad.CONTEO, 0, false), Medicion.conteo(cuantos), null);
        }
    }

    private static void correrDiario(String hoy, CalculadorDeIndicadores... calculadores) {
        new PublicacionDeIndicadores(
                        datos,
                        transaccion,
                        new PublicadorDeIndicadores(new Outbox(ESQUEMA), ESQUEMA),
                        List.of(calculadores),
                        Reloj.fijo(Instant.parse(hoy + "T16:00:00Z")),
                        0,
                        0)
                .diario();
    }

    private List<String> emitidos(String periodo) {
        return dsl.fetch(
                        """
                        SELECT split_part(tipo, '.', 2) || ' ' || (payload->>'codigo') || ' ' || (payload->>'provisorio')
                          FROM nucleo_financiero.evento_dominio
                         WHERE payload->>'periodo' = ? AND payload->>'codigo' LIKE 'CURSO_%'
                         ORDER BY 1
                        """,
                        periodo)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("correcto: del mes abierto sale solo la cantidad, provisoria; ni importe, ni tasa, ni foto, ni motivo")
    void soloCantidades() {
        var c = new DeTodo();

        correrDiario("2033-03-10", c);

        assertThat(emitidos("2033-03")).containsExactly("indicador_calculado CURSO_CANTIDAD true");
        assertThat(c.finesDelMes).containsExactly(LocalDate.parse("2033-03-10"));
    }

    @Test
    @DisplayName("límite: lo que necesita madurar no mide el mes abierto")
    void loQueMaduraNo() {
        var c = new DeTodo();
        c.madurez = 60;

        correrDiario("2034-05-10", c);

        assertThat(emitidos("2034-05")).isEmpty();
    }

    @Test
    @DisplayName("inválido: si un calculador falla con el mes abierto, los demás publican igual")
    void unoFallaLosDemasNo() {
        CalculadorDeIndicadores roto = (dsl, periodo) -> {
            throw new IllegalStateException("fuente caida");
        };

        correrDiario("2035-07-10", roto, new DeTodo());

        assertThat(emitidos("2035-07")).containsExactly("indicador_calculado CURSO_CANTIDAD true");
    }
}
