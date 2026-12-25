package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.IndicadoresDeInversionRepositorio;
import bo.aportaya.inversiones.infraestructura.IndicadoresDeInversionRepositorio.Suma;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Tableros · saldo invertido en el fondo de inversion al cierre del periodo (D12; dato sintetico con aliado simulado). */
@Component
public class IndicadoresDeInversion implements CalculadorDeIndicadores {

    private final MinimosDeIndicadores minimos;

    private final IndicadoresDeInversionRepositorio repositorio;

    public IndicadoresDeInversion(IndicadoresDeInversionRepositorio repositorio, MinimosDeIndicadores minimos) {
        this.minimos = minimos;
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        return List.of(saldoInvertido(repositorio.invertido(dsl, periodo.rango().fin()))
                .con(repositorio.personas(dsl, periodo, minimos.de("SALDO_INVERTIDO"))));
    }

    /**
     * R7-21 aplicado a inversiones: la moneda es la de las filas, nunca un literal. El evento lleva UN valor con UNA
     * unidad por codigo y periodo, asi que con posiciones en mas de una moneda no hay un numero honesto que publicar:
     * sale sin valor ({@link Motivo#NO_IMPLEMENTADO}), como en garantia. Antes se publicaba solo BOB y las USD
     * desaparecian del saldo sin aviso.
     */
    private static Calculado saldoInvertido(List<Suma> sumas) {
        var definicion = new Definicion("SALDO_INVERTIDO", Unidad.DINERO, 0, false);
        String nombre = "Saldo invertido";
        if (sumas.isEmpty()) {
            return new Calculado(Indicador.sinValor(definicion, Motivo.SIN_DATOS), nombre);
        }
        if (sumas.size() > 1) {
            return new Calculado(Indicador.sinValor(definicion, Motivo.NO_IMPLEMENTADO), nombre);
        }
        Suma s = sumas.get(0);
        return new Calculado(
                Indicador.publicar(
                        definicion, Medicion.de(Dinero.de(s.total(), Moneda.valueOf(s.moneda())), s.casos()), null),
                nombre);
    }
}
