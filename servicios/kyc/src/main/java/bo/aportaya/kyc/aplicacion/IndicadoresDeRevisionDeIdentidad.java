package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.infraestructura.IndicadoresDeRevisionRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Tableros · OPERACIONES: cuanto queda por revisar, cuanto tarda y cuanto se rechaza. */
@Component
public class IndicadoresDeRevisionDeIdentidad implements CalculadorDeIndicadores {

    private final IndicadoresDeRevisionRepositorio repositorio;

    public IndicadoresDeRevisionDeIdentidad(IndicadoresDeRevisionRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var tiempo = repositorio.tiempoDeRevision(dsl, desde, hasta);
        var rechazos = repositorio.rechazos(dsl, desde, hasta);
        return List.of(
                Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("IDENTIDADES_POR_REVISAR", Unidad.CONTEO, 0, true),
                                Medicion.conteo(repositorio.porRevisar(dsl, hasta)),
                                null),
                        "Identidades por revisar"),
                Calculado.reconstruible(
                                Indicador.publicar(
                                        new Definicion("TIEMPO_REVISION_IDENTIDAD", Unidad.HORAS, 0, false),
                                        new Medicion(tiempo.horas(), null, null, tiempo.casos()),
                                        null),
                                "Horas para revisar una identidad")
                        .con(repositorio.personasResueltas(dsl, desde, hasta)),
                Calculado.reconstruible(
                                Indicador.publicar(
                                        new Definicion("RECHAZO_DE_IDENTIDAD", Unidad.PORCENTAJE, 0, false),
                                        Medicion.tasa(rechazos.rechazadas(), rechazos.resueltas()),
                                        null),
                                "Rechazo de identidades")
                        .con(repositorio.personasDelRechazo(dsl, desde, hasta)));
    }
}
