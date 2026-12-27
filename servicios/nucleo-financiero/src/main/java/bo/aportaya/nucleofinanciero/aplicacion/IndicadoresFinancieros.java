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
import java.util.ArrayList;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · los indicadores de FINANZAS cuyo dueño es el mayor: saldo cargado, saldo retirado, intereses por mora
 * cobrados, aportes, comisiones cobradas,
 * transferencias entre personas e ingresos por publicidad. Las definiciones (formula, fuente, minimo de casos) viven en
 * {@code infra/seeders/minimos/23-indicadores-tableros.json}; la privacidad por minimo de casos la aplica CU-98 al publicar.
 *
 * <p>Un calculo por moneda, nunca sumadas (regla 91.1.2). La que no tuvo operaciones sale sin valor, con su motivo.
 */
@Component
public class IndicadoresFinancieros implements CalculadorDeIndicadores {

    private final IndicadoresDelMayorRepositorio mayor;

    public IndicadoresFinancieros(IndicadoresDelMayorRepositorio mayor) {
        this.mayor = mayor;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            calculados.add(porTipo(dsl, periodo, moneda, "RECARGA", "SALDO_CARGADO", "Saldo cargado"));
            calculados.add(porTipo(dsl, periodo, moneda, "RETIRO", "SALDO_RETIRADO", "Saldo retirado"));
            // Contiene a lo que se pago tarde (PENDIENTES_COBRADOS_PROPIO, de aportes), que las areas ya ven: restando
            // quedaria lo de quienes pagaron a tiempo, que pueden ser muy pocos (ADR-098).
            calculados.add(porTipo(dsl, periodo, moneda, "APORTE_A_GRUPO", "APORTES_COBRADOS", "Aportes cobrados")
                    .soloParaElLibro());
            calculados.add(porTipo(
                    dsl, periodo, moneda, "RECARGO_MORA", "INTERESES_MORA_COBRADOS", "Intereses por mora cobrados"));
            calculados.add(dinero(
                            "COMISIONES_COBRADAS",
                            "Comisiones cobradas",
                            mayor.ingresosPorComision(dsl, periodo.rango(), moneda))
                    .con(mayor.personasPorComision(dsl, periodo.rango(), moneda)));
            calculados.add(porTipo(
                    dsl,
                    periodo,
                    moneda,
                    "TRANSFERENCIA_P2P",
                    "TRANSFERIDO_ENTRE_PERSONAS",
                    "Transferido entre personas"));
            // Los anunciantes son pocos y el mayor no dice de quien es cada factura, asi que no hay como contarlos:
            // queda
            // para quien ya ve el libro (ADR-098).
            calculados.add(dinero(
                            "INGRESOS_PUBLICIDAD",
                            "Ingresos por publicidad",
                            mayor.ingresosDeCuenta(dsl, "4.2", periodo.rango(), moneda))
                    .soloParaElLibro());
        }
        return List.copyOf(calculados);
    }

    private Calculado porTipo(
            DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda, String tipo, String codigo, String nombre) {
        return dinero(codigo, nombre, mayor.porTipoDeTransaccion(dsl, tipo, periodo.rango(), moneda))
                .con(mayor.personasPorTipo(dsl, tipo, periodo.rango(), moneda));
    }

    private static Calculado dinero(String codigo, String nombre, Total total) {
        var definicion = new Definicion(codigo, Unidad.DINERO, 0, false);
        // El mayor solo agrega: recalcular el dia da su valor verdadero, tambien si despues se reverso una operacion.
        return Calculado.reconstruible(
                Indicador.publicar(definicion, Medicion.de(total.total(), total.casos()), null), nombre);
    }
}
