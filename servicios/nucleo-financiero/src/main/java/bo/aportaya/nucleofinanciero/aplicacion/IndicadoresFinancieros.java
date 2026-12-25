package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio.Total;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · los indicadores de FINANZAS cuyo dueño es el mayor: saldo cargado, saldo retirado, intereses por mora
 * cobrados y comisiones cobradas. Las definiciones (formula, fuente, minimo de casos) viven en
 * {@code infra/seeders/minimos/23-indicadores-tableros.json}; la privacidad por minimo de casos la aplica CU-98 al publicar.
 *
 * <p>En bolivianos: el plan de cuentas minimo solo tiene cuentas en BOB (ver application.yml, cuentas logicas).
 */
@Component
public class IndicadoresFinancieros implements CalculadorDeIndicadores {

    private final MinimosDeIndicadores minimos;

    private static final Moneda MONEDA = Moneda.BOB;

    private final IndicadoresDelMayorRepositorio mayor;

    public IndicadoresFinancieros(IndicadoresDelMayorRepositorio mayor, MinimosDeIndicadores minimos) {
        this.minimos = minimos;
        this.mayor = mayor;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        return List.of(
                porTipo(dsl, periodo, "RECARGA", "SALDO_CARGADO", "Saldo cargado"),
                porTipo(dsl, periodo, "RETIRO", "SALDO_RETIRADO", "Saldo retirado"),
                porTipo(dsl, periodo, "RECARGO_MORA", "INTERESES_MORA_COBRADOS", "Intereses por mora cobrados"),
                dinero(
                                "COMISIONES_COBRADAS",
                                "Comisiones cobradas",
                                mayor.ingresosPorComision(dsl, periodo.rango(), MONEDA))
                        .con(mayor.personasPorComision(dsl, periodo, MONEDA, minimos.de("COMISIONES_COBRADAS"))));
    }

    private Calculado porTipo(DSLContext dsl, PeriodoDeTablero periodo, String tipo, String codigo, String nombre) {
        return dinero(codigo, nombre, mayor.porTipoDeTransaccion(dsl, tipo, periodo.rango(), MONEDA))
                .con(mayor.personasPorTipo(dsl, tipo, periodo, MONEDA, minimos.de(codigo)));
    }

    private static Calculado dinero(String codigo, String nombre, Total total) {
        var definicion = new Definicion(codigo, Unidad.DINERO, 0, false);
        // El mayor solo agrega: recalcular el dia da su valor verdadero, tambien si despues se reverso una operacion.
        return Calculado.reconstruible(
                Indicador.publicar(definicion, Medicion.de(total.total(), total.casos()), null), nombre);
    }
}
