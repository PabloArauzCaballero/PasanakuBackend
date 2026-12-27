package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.IndicadoresComercialesRepositorio;
import bo.aportaya.grupos.infraestructura.PersonasDeGruposRepositorio;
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
 * Tableros · retencion a 60 dias (correccion C7 del inventario, definicion v2): se publica recien cuando la ventana de 60
 * dias del ultimo grupo que pudo terminar en el periodo ya se cerro. Antes de eso sale SIN_HISTORIA, sin valor parcial y
 * sin retirar lo que ya estaba guardado.
 */
@Component
public class IndicadoresDeRetencion implements CalculadorDeIndicadores {

    private static final int DIAS_DE_VENTANA = 60;
    private static final String NOMBRE = "Retención a 60 días";

    private final IndicadoresComercialesRepositorio repositorio;
    private final PersonasDeGruposRepositorio personas;
    private final Reloj reloj;

    public IndicadoresDeRetencion(
            IndicadoresComercialesRepositorio repositorio, PersonasDeGruposRepositorio personas, Reloj reloj) {
        this.repositorio = repositorio;
        this.personas = personas;
        this.reloj = reloj;
    }

    @Override
    public int diasDeMaduracion() {
        return DIAS_DE_VENTANA;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var definicion = new Definicion("RETENCION_60D", Unidad.PORCENTAJE, 0, false);
        // Quien termino el ultimo dia tiene hasta el dia 60 inclusive: se mide desde el 61.
        if (!hasta.plusDays(DIAS_DE_VENTANA).isBefore(reloj.hoy())) {
            return List.of(new Calculado(Indicador.sinValor(definicion, Motivo.SIN_HISTORIA), NOMBRE));
        }
        var retencion = repositorio.retencion(dsl, desde, hasta);
        var medicion = Medicion.tasa(retencion.numerador(), retencion.denominador());
        return List.of(new Calculado(Indicador.publicar(definicion, medicion, null), NOMBRE)
                .con(personas.deLaRetencion(dsl, desde, hasta)));
    }
}
