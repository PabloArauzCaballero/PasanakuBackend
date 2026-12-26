package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.IndicadoresDeIdentidadRepositorio;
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
 * Tableros · NEGOCIO: usuarios nuevos (paso 1 del embudo), por fecha del hecho; y OPERACION: personas con una sesion
 * usada en el periodo. El paso 2 (KYC aprobados) lo calcula {@code kyc} desde H4.S3.M4: la tabla es suya.
 */
@Component
public class IndicadoresDeIdentidad implements CalculadorDeIndicadores {

    private final IndicadoresDeIdentidadRepositorio repositorio;
    private final Reloj reloj;

    public IndicadoresDeIdentidad(IndicadoresDeIdentidadRepositorio repositorio, Reloj reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        // Una sesion guarda solo su ultima actividad: dias despues contaria a quien volvio a entrar mas tarde. Es una
        // foto.
        var activos = new Definicion("USUARIOS_ACTIVOS_HOY", Unidad.CONTEO, 0, false);
        Indicador enElPeriodo = hasta.isBefore(reloj.hoy().minusDays(1))
                ? Indicador.sinValor(activos, Motivo.SIN_HISTORIA)
                : Indicador.publicar(activos, Medicion.conteo(repositorio.activos(dsl, desde, hasta)), null);
        return List.of(
                conteo("USUARIOS_NUEVOS", "Usuarios nuevos", repositorio.registrados(dsl, desde, hasta), false),
                // OPERACION (tablero de sistemas, D5): quienes usaron la plataforma en el periodo.
                new Calculado(enElPeriodo, "Usuarios activos"),
                // Foto de hoy, no del periodo: tiene que ser cero (alarma ALR-06).
                conteo(
                        "ADMINISTRADORES_SIN_CORREO",
                        "Administradores sin correo confirmado",
                        repositorio.administradoresSinCorreo(dsl),
                        true));
    }

    private static Calculado conteo(String codigo, String nombre, long cuantos, boolean ceroEsReal) {
        return new Calculado(
                Indicador.publicar(
                        new Definicion(codigo, Unidad.CONTEO, 0, ceroEsReal), Medicion.conteo(cuantos), null),
                nombre);
    }
}
