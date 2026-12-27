package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.IndicadoresDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.ArrayList;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · tasa de mora y pendientes cobrados (reconstruibles por fecha) y dinero en mora (foto del estado actual:
 * solo para el periodo que termina ayer; uno mas viejo sale SIN_HISTORIA y no se publica, en vez de inventar el saldo
 * que habia entonces).
 */
@Component
public class IndicadoresDeMora implements CalculadorDeIndicadores {

    private static final Definicion EN_MORA = new Definicion("DINERO_EN_MORA", Unidad.DINERO, 0, false);
    private static final Definicion TARDE = new Definicion("PENDIENTES_COBRADOS_PROPIO", Unidad.DINERO, 0, false);

    private final IndicadoresDeAportesRepositorio repositorio;
    private final PersonasDeAportesRepositorio personas;
    private final Reloj reloj;

    public IndicadoresDeMora(
            IndicadoresDeAportesRepositorio repositorio, PersonasDeAportesRepositorio personas, Reloj reloj) {
        this.repositorio = repositorio;
        this.personas = personas;
        this.reloj = reloj;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var calculados = new ArrayList<Calculado>();
        // Cuenta cuotas, no plata: entran las de todas las monedas.
        var tasa = repositorio.mora(dsl, desde, hasta);
        calculados.add(new Calculado(
                        Indicador.publicar(
                                new Definicion("TASA_MORA", Unidad.PORCENTAJE, 0, false),
                                Medicion.tasa(tasa.enMora(), tasa.exigibles()),
                                null),
                        "Tasa de mora")
                .con(personas.deLaTasaDeMora(dsl, desde, hasta)));
        boolean sinHistoria = hasta.isBefore(reloj.hoy().minusDays(1));
        if (sinHistoria) {
            // No depende de la moneda: ninguna foto se tomo ese dia. Se dice una vez.
            calculados.add(new Calculado(Indicador.sinValor(EN_MORA, Motivo.SIN_HISTORIA), "Dinero en mora"));
        }
        // Un calculo por moneda, nunca sumadas (regla 91.1.2).
        for (Moneda moneda : Moneda.values()) {
            if (!sinHistoria) {
                calculados.add(new Calculado(
                                dinero(
                                        EN_MORA,
                                        repositorio.dineroEnMora(dsl, hasta.plusDays(1), moneda.name()),
                                        moneda),
                                "Dinero en mora")
                        .con(personas.delDineroEnMora(dsl, desde, hasta, moneda.name())));
            }
            calculados.add(Calculado.reconstruible(
                            dinero(TARDE, repositorio.cobradoTarde(dsl, desde, hasta, moneda.name()), moneda),
                            "Pendientes cobrados (pagó tarde)")
                    .con(personas.quePagaronTarde(dsl, desde, hasta, moneda.name())));
        }
        return List.copyOf(calculados);
    }

    private static Indicador dinero(Definicion d, IndicadoresDeAportesRepositorio.Suma s, Moneda moneda) {
        return Indicador.publicar(d, Medicion.de(Dinero.de(s.total(), moneda), s.casos()), null);
    }
}
