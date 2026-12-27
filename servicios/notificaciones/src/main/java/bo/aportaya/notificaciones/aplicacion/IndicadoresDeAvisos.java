package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.IndicadoresDeAvisosRepositorio;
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
 * Tableros · OPERACIONES: avisos fallidos sobre enviados. MARKETING: avisos comerciales abiertos, solo de la bandeja de la
 * app. Van totales: el evento del tablero solo lleva la dimension GLOBAL. Un aviso confirmado como fallido mas tarde
 * corrige lo publicado.
 */
@Component
public class IndicadoresDeAvisos implements CalculadorDeIndicadores {

    private final IndicadoresDeAvisosRepositorio repositorio;

    public IndicadoresDeAvisos(IndicadoresDeAvisosRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var envios = repositorio.envios(dsl, desde, hasta);
        var lecturas = repositorio.lecturas(dsl, desde, hasta);
        return List.of(
                Calculado.reconstruible(
                                Indicador.publicar(
                                        new Definicion("AVISOS_NO_ENTREGADOS", Unidad.PORCENTAJE, 0, false),
                                        Medicion.tasa(envios.fallidos(), envios.enviados()),
                                        null),
                                "Avisos no entregados")
                        .con(repositorio.personas(dsl, desde, hasta)),
                Calculado.reconstruible(
                                Indicador.publicar(
                                        new Definicion("AVISOS_COMERCIALES_ABIERTOS", Unidad.PORCENTAJE, 0, false),
                                        Medicion.tasa(lecturas.leidos(), lecturas.entregados()),
                                        null),
                                "Avisos comerciales abiertos")
                        .con(repositorio.personasDeLasLecturas(dsl, desde, hasta)));
    }
}
