package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresDeTesoreria;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** Los asientos sinteticos y la lectura que comparten las pruebas de los indicadores de Tesoreria. */
abstract class BaseDeIndicadoresDeTesoreria extends BaseDeAportes {

    final IndicadoresDeTesoreria calculador =
            new IndicadoresDeTesoreria(new SaldosDelMayorRepositorio(), Reloj.delSistema());

    @BeforeEach
    void cuentas() {
        for (String[] c : new String[][] {
            {"1.1.01", "ACTIVO", "DEUDORA"},
            {"1.1.02", "ACTIVO", "DEUDORA"},
            {"2.1.01", "PASIVO", "ACREEDORA"},
            {"2.1.02", "PASIVO", "ACREEDORA"},
            {"2.1.03", "PASIVO", "ACREEDORA"}
        }) {
            crearSiFalta(contable, c);
        }
    }

    void crearSiFalta(FixturaDeNucleoFinanciero fixtura, String... c) {
        if (contar("SELECT count(*) FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", c[0]) == 0) {
            fixtura.cuentaDeMovimiento(c[0], c[1], c[2]);
        }
    }

    UUID asiento(String fecha, String debe, String haber, String monto, UUID reversaA) {
        return asiento(fecha, debe, haber, monto, reversaA, UUID.randomUUID());
    }

    UUID asiento(String fecha, String debe, String haber, String monto, UUID reversaA, UUID origen) {
        UUID id = UUID.randomUUID();
        transaccion.executeWithoutResult(t -> {
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                           (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, CAST(? AS timestamptz), 'Prueba de tablero', 'AJUSTE', ?, ?, ?)
                    """,
                    id,
                    fecha + " 12:00:00-04",
                    origen,
                    reversaA == null ? "CONFIRMADO" : "REVERSADO",
                    reversaA);
            linea(id, debe, monto, "0.00");
            linea(id, haber, "0.00", monto);
        });
        return id;
    }

    void linea(UUID asiento, String cuenta, String debe, String haber) {
        dsl.execute(
                """
                INSERT INTO nucleo_financiero.movimiento_contable
                       (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                SELECT gen_random_uuid(), ?, id, CAST(? AS numeric), CAST(? AS numeric), 'BOB', 'Prueba de tablero'
                  FROM nucleo_financiero.cuenta_contable WHERE codigo = ?
                """,
                asiento,
                debe,
                haber,
                cuenta);
    }

    List<Calculado> calcular(String periodo) {
        return calcular(calculador, periodo);
    }

    List<Calculado> calcular(CalculadorDeIndicadores con, String periodo) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> con.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    static BigDecimal valor(List<Calculado> calculados, String codigo) {
        return calculados.stream()
                .map(Calculado::indicador)
                .filter(i -> i.codigo().equals(codigo) && i.moneda() != Moneda.USD)
                .findFirst()
                .orElseThrow()
                .valor();
    }
}
