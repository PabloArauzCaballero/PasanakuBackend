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
 * Tableros · lo pagado a comercios desde la billetera, leido del mayor: las compras en la tienda (CU-13) y los cobros por QR en
 * el local (CU-12), que comparten el tipo {@code COMPRA_A_ALIADO}. Un reverso resta el dia en que ocurre.
 */
@Component
public class IndicadoresDeLaTienda implements CalculadorDeIndicadores {

    private final IndicadoresDelMayorRepositorio mayor;

    public IndicadoresDeLaTienda(IndicadoresDelMayorRepositorio mayor) {
        this.mayor = mayor;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var definicion = new Definicion("VENDIDO_EN_LA_TIENDA", Unidad.DINERO, 0, false);
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            var total = mayor.porTipoDeTransaccion(dsl, CU13PagarAlAliado.ORIGEN, periodo.rango(), moneda);
            var indicador = Indicador.publicar(definicion, Medicion.de(total.total(), total.casos()), null);
            calculados.add(Calculado.reconstruible(indicador, "Pagado a comercios")
                    .con(mayor.personasPorTipo(dsl, CU13PagarAlAliado.ORIGEN, periodo.rango(), moneda)));
        }
        return List.copyOf(calculados);
    }
}
