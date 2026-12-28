package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.publicidad.infraestructura.IndicadoresDePublicidadRepositorio;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · COMERCIAL de {@code publicidad}: compras confirmadas en la tienda y comercios con al menos una. Se cuentan por el
 * dia de la entrega; un pago deshecho despues las saca, y por eso se pueden volver a calcular.
 */
@Component
public class IndicadoresDeComercios implements CalculadorDeIndicadores {

    private final IndicadoresDePublicidadRepositorio repositorio;

    public IndicadoresDeComercios(IndicadoresDePublicidadRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var ventas = repositorio.ventas(dsl, periodo.rango());
        var compradores = repositorio.compradores(dsl, periodo.rango());
        return List.of(
                conteo("COMPRAS_EN_LA_TIENDA", "Compras en la tienda", ventas.compras())
                        .con(compradores),
                conteo("COMERCIOS_ACTIVOS", "Comercios activos", ventas.comercios())
                        .con(compradores));
    }

    private static Calculado conteo(String codigo, String nombre, long cuantos) {
        return Calculado.reconstruible(
                Indicador.publicar(new Definicion(codigo, Unidad.CONTEO, 0, false), Medicion.conteo(cuantos), null),
                nombre);
    }
}
