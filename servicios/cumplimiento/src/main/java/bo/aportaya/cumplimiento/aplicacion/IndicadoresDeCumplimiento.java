package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.IndicadoresDeCumplimientoRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · CUMPLIMIENTO. «Cero» alertas, casos o vencidos es la buena noticia y se publica. Los reportes de operacion
 * sospechosa no se miden.
 *
 * <p>Los requerimientos de autoridad vencidos no se miden aca: su politica de fila no deja que el contexto de sistema los
 * lea, y publicar el cero que veria seria mentir.
 *
 * <p>El total va sin abrir por severidad: el evento del tablero solo lleva la dimension GLOBAL.
 */
@Component
public class IndicadoresDeCumplimiento implements CalculadorDeIndicadores {

    private static final Definicion COINCIDENCIAS = alCierre("COINCIDENCIAS_SIN_REVISAR");

    private final IndicadoresDeCumplimientoRepositorio repositorio;
    private final Reloj reloj;

    public IndicadoresDeCumplimiento(IndicadoresDeCumplimientoRepositorio repositorio, Reloj reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var reportes = repositorio.reportes(dsl, desde, hasta);
        // Sin fecha de aparicion, solo se conoce la foto de hoy: vale para el periodo que termina ayer.
        boolean sinHistoria = hasta.isBefore(reloj.hoy().minusDays(1));
        Indicador coincidencias = sinHistoria
                ? Indicador.sinValor(COINCIDENCIAS, Motivo.SIN_HISTORIA)
                : conteo(COINCIDENCIAS, repositorio.coincidenciasPendientes(dsl));
        return List.of(
                Calculado.reconstruible(
                        conteo(alCierre("ALERTAS_ABIERTAS"), repositorio.alertasAbiertas(dsl, hasta)),
                        "Alertas de monitoreo abiertas"),
                Calculado.reconstruible(
                        conteo(alCierre("CASOS_FUERA_DE_PLAZO"), repositorio.casosFueraDePlazo(dsl, hasta)),
                        "Casos fuera de plazo"),
                new Calculado(coincidencias, "Coincidencias en listas sin revisar"),
                Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("REPORTES_EN_PLAZO", Unidad.PORCENTAJE, 0, false),
                                Medicion.tasa(reportes.aTiempo(), reportes.vencian()),
                                null),
                        "Reportes al regulador en plazo"),
                Calculado.reconstruible(
                        conteo(
                                new Definicion("CAPACITACIONES_APROBADAS", Unidad.CONTEO, 0, false),
                                repositorio.capacitacionesAprobadas(dsl, desde, hasta)),
                        "Capacitaciones aprobadas"));
    }

    private static Definicion alCierre(String codigo) {
        return new Definicion(codigo, Unidad.CONTEO, 0, true);
    }

    private static Indicador conteo(Definicion d, long cuantos) {
        return Indicador.publicar(d, Medicion.conteo(cuantos), null);
    }
}
