package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.infraestructura.soporte.IndicadoresDeSoporteRepositorio;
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
 * Tableros · SOPORTE: tickets. Van totales, sin abrir por categoria ni prioridad: el evento del tablero solo lleva la
 * dimension GLOBAL. Los dos salen de datos que no se reescriben (historial y primera respuesta).
 */
@Component
public class IndicadoresDeSoporte implements CalculadorDeIndicadores {

    private final IndicadoresDeSoporteRepositorio repositorio;

    public IndicadoresDeSoporte(IndicadoresDeSoporteRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var tiempo = repositorio.primeraRespuesta(dsl, desde, hasta);
        return List.of(
                Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("TICKETS_ABIERTOS", Unidad.CONTEO, 0, true),
                                Medicion.conteo(repositorio.abiertos(dsl, hasta)),
                                null),
                        "Tickets sin resolver"),
                Calculado.reconstruible(
                                Indicador.publicar(
                                        new Definicion("PRIMERA_RESPUESTA_TICKET", Unidad.HORAS, 0, false),
                                        new Medicion(tiempo.horas(), null, null, tiempo.casos()),
                                        null),
                                "Horas hasta la primera respuesta")
                        .con(repositorio.personasRespondidas(dsl, desde, hasta)));
    }
}
