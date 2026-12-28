package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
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
 * Tableros · ingresos por publicidad: el haber neto de las cuentas 4.2 del mayor, uno por moneda. Los anunciantes son pocos y
 * el mayor no dice de quien es cada factura, asi que no hay como contar quienes estan detras: queda para quien ya ve el libro
 * (ADR-098).
 */
@Component
public class IndicadoresDePublicidad implements CalculadorDeIndicadores {

    private final IndicadoresDelMayorRepositorio mayor;

    public IndicadoresDePublicidad(IndicadoresDelMayorRepositorio mayor) {
        this.mayor = mayor;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            var total = mayor.ingresosDeCuenta(dsl, "4.2", periodo.rango(), moneda);
            calculados.add(Calculado.reconstruible(
                            Indicador.publicar(
                                    new Definicion("INGRESOS_PUBLICIDAD", Unidad.DINERO, 0, false),
                                    Medicion.de(total.total(), total.casos()),
                                    null),
                            "Ingresos por publicidad")
                    .soloParaElLibro());
        }
        return List.copyOf(calculados);
    }
}
