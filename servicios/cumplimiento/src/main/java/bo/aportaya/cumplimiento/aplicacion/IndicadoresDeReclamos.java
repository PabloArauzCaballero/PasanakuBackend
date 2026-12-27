package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.IndicadoresDeReclamosRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · SOPORTE: reclamos. Van totales, sin abrir por categoria ni canal: el evento del tablero solo lleva la
 * dimension GLOBAL. Lo que depende de la respuesta no se corrige despues: volver a cerrar un reclamo elevado pisa la
 * fecha de la primera.
 */
@Component
public class IndicadoresDeReclamos implements CalculadorDeIndicadores {

    private final IndicadoresDeReclamosRepositorio repositorio;

    public IndicadoresDeReclamos(IndicadoresDeReclamosRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var plazo = repositorio.enPlazo(dsl, desde, hasta);
        var tiempo = repositorio.tiempoDeRespuesta(dsl, desde, hasta);
        return List.of(
                Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("RECLAMOS_INGRESADOS", Unidad.CONTEO, 0, false),
                                Medicion.conteo(repositorio.ingresados(dsl, desde, hasta)),
                                null),
                        "Reclamos ingresados"),
                new Calculado(
                        Indicador.publicar(
                                new Definicion("RECLAMOS_ABIERTOS", Unidad.CONTEO, 0, true),
                                Medicion.conteo(repositorio.abiertos(dsl, hasta)),
                                null),
                        "Reclamos sin responder"),
                new Calculado(
                                Indicador.publicar(
                                        new Definicion("RECLAMOS_EN_PLAZO", Unidad.PORCENTAJE, 0, false),
                                        Medicion.tasa(plazo.aTiempo(), plazo.vencian()),
                                        null),
                                "Reclamos respondidos en plazo")
                        .con(repositorio.personasDelPlazo(dsl, desde, hasta)),
                new Calculado(
                                Indicador.publicar(
                                        new Definicion("TIEMPO_RESPUESTA_RECLAMO", Unidad.DIAS, 0, false),
                                        new Medicion(tiempo.dias(), null, null, tiempo.casos()),
                                        null),
                                "Días hasta responder un reclamo")
                        .con(repositorio.personasRespondidas(dsl, desde, hasta)));
    }
}
