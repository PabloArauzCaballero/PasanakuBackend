package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio.Saldo;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.ArrayList;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · ingresos, gastos y resultado del periodo, tal como estan asentados en el mayor. Son compuestos: los ingresos contienen a
 * las comisiones, que las areas ya ven, y el resultado deja despejar cualquiera de los otros dos. Por eso los tres quedan solo para el
 * libro (ADR-098).
 */
@Component
public class IndicadoresDeResultado implements CalculadorDeIndicadores {

    private static final Definicion RESULTADO = new Definicion("RESULTADO", Unidad.DINERO, 0, false);

    private final SaldosDelMayorRepositorio saldos;

    public IndicadoresDeResultado(SaldosDelMayorRepositorio saldos) {
        this.saldos = saldos;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            Saldo ingresos = saldos.ingresos(dsl, periodo.rango(), moneda);
            Saldo gastos = saldos.gastos(dsl, periodo.rango(), moneda);
            calculados.add(asentado("INGRESOS_TOTALES", "Ingresos asentados", ingresos));
            calculados.add(asentado("GASTOS_TOTALES", "Gastos asentados", gastos));
            calculados.add(solo(resultado(ingresos, gastos), "Resultado con lo asentado"));
        }
        return List.copyOf(calculados);
    }

    /** Sin una de las dos partes no hay resultado: mostrar los ingresos solos como ganancia seria mentir. */
    private static Indicador resultado(Saldo ingresos, Saldo gastos) {
        if (ingresos.asientos() == 0 || gastos.asientos() == 0) {
            return Indicador.sinValor(RESULTADO, Motivo.SIN_DATOS);
        }
        return Indicador.publicar(
                RESULTADO,
                Medicion.de(ingresos.monto().menos(gastos.monto()), ingresos.asientos() + gastos.asientos()),
                null);
    }

    private static Calculado asentado(String codigo, String nombre, Saldo s) {
        return solo(
                Indicador.publicar(
                        new Definicion(codigo, Unidad.DINERO, 0, false), Medicion.de(s.monto(), s.asientos()), null),
                nombre);
    }

    private static Calculado solo(Indicador indicador, String nombre) {
        return Calculado.reconstruible(indicador, nombre).soloParaElLibro();
    }
}
