package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.IndicadoresDeGarantiaRepositorio;
import bo.aportaya.garantia.infraestructura.IndicadoresDeGarantiaRepositorio.Suma;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · impagos cubiertos y recuperado en el periodo (flujos), y la recuperacion acumulada y la cobertura del
 * fondo al cierre (saldos, reconstruibles a cualquier fecha porque cada movimiento guarda su resultante).
 *
 * <p>R7-21: la moneda de cada indicador es la de sus filas, nunca un literal. El evento {@code indicador_calculado}
 * lleva UN valor con UNA unidad por codigo y periodo (pacto con auditoria), asi que con filas de mas de una moneda no
 * hay un numero honesto que publicar: el indicador sale sin valor ({@link Motivo#NO_IMPLEMENTADO}: publicar el desglose
 * por moneda exige una dimension que el pacto no tiene), y CU-98 lo muestra ausente. Nunca se suman monedas
 * distintas (regla 91.1.2), ni en un importe ni en una tasa.
 */
@Component
public class IndicadoresDeGarantia implements CalculadorDeIndicadores {

    private final MinimosDeIndicadores minimos;

    /** Desde cuando se acumula: antes no hay operacion (el escenario mas viejo sembrado es de 2025). */
    private static final LocalDate ORIGEN = LocalDate.of(2000, 1, 1);

    private final IndicadoresDeGarantiaRepositorio repositorio;

    public IndicadoresDeGarantia(IndicadoresDeGarantiaRepositorio repositorio, MinimosDeIndicadores minimos) {
        this.minimos = minimos;
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        LocalDate desde = periodo.rango().inicio();
        LocalDate hasta = periodo.rango().fin();
        var cubiertoEnPeriodo = repositorio.cubierto(dsl, desde, hasta);
        var recuperadoEnPeriodo = repositorio.recuperado(dsl, desde, hasta);
        var cubiertoAcumulado = repositorio.cubierto(dsl, ORIGEN, hasta);
        var recuperadoAcumulado = repositorio.recuperado(dsl, ORIGEN, hasta);
        var fondos = repositorio.saldoDeLosFondos(dsl, hasta);

        return List.of(
                dinero("IMPAGOS_CUBIERTOS", "Impagos cubiertos", cubiertoEnPeriodo)
                        .con(repositorio.personasCubiertas(dsl, periodo, minimos.de("IMPAGOS_CUBIERTOS"))),
                dinero("PENDIENTES_COBRADOS_RECUPERADO", "Recuperado de lo cubierto", recuperadoEnPeriodo)
                        .con(repositorio.personasQueDevolvieron(
                                dsl, periodo, minimos.de("PENDIENTES_COBRADOS_RECUPERADO"))),
                recuperacion(cubiertoAcumulado, recuperadoAcumulado)
                        .con(repositorio.personasDeLaRecuperacion(dsl, periodo, minimos.de("RECUPERACION_CUBIERTO"))),
                cobertura(fondos, cubiertoAcumulado, recuperadoAcumulado)
                        .con(repositorio.personasDeLaCobertura(dsl, periodo, minimos.de("COBERTURA_FONDO"))));
    }

    /** Lo reversado sale de la suma, asi que recalcular el periodo da su valor verdadero y corrige lo publicado. */
    private static Calculado dinero(String codigo, String nombre, List<Suma> sumas) {
        var definicion = new Definicion(codigo, Unidad.DINERO, 0, false);
        if (sumas.isEmpty()) {
            return Calculado.reconstruible(Indicador.sinValor(definicion, Motivo.SIN_DATOS), nombre);
        }
        if (sumas.size() > 1) {
            return Calculado.reconstruible(Indicador.sinValor(definicion, Motivo.NO_IMPLEMENTADO), nombre);
        }
        Suma s = sumas.get(0);
        return Calculado.reconstruible(
                Indicador.publicar(definicion, Medicion.de(Dinero.de(s.total(), s.moneda()), s.casos()), null), nombre);
    }

    /** Recuperado acumulado sobre cubierto acumulado: una tasa, solo si los dos son de la misma moneda. */
    private static Calculado recuperacion(List<Suma> cubierto, List<Suma> recuperado) {
        var definicion = new Definicion("RECUPERACION_CUBIERTO", Unidad.PORCENTAJE, 0, false);
        String nombre = "Recuperación de lo cubierto";
        if (variasMonedas(List.of(cubierto, recuperado))) {
            return new Calculado(Indicador.sinValor(definicion, Motivo.NO_IMPLEMENTADO), nombre);
        }
        return new Calculado(
                Indicador.publicar(
                        definicion, new Medicion(total(recuperado), total(cubierto), null, casos(cubierto)), null),
                nombre);
    }

    /** Saldo de los fondos sobre lo pendiente (cubierto - recuperado): solo si los tres son de la misma moneda. */
    private static Calculado cobertura(List<Suma> fondos, List<Suma> cubierto, List<Suma> recuperado) {
        var definicion = new Definicion("COBERTURA_FONDO", Unidad.RAZON, 0, false);
        String nombre = "Cobertura del fondo";
        if (variasMonedas(List.of(fondos, cubierto, recuperado))) {
            return new Calculado(Indicador.sinValor(definicion, Motivo.NO_IMPLEMENTADO), nombre);
        }
        BigDecimal pendiente = total(cubierto).subtract(total(recuperado));
        return new Calculado(
                Indicador.publicar(definicion, new Medicion(total(fondos), pendiente, null, casos(cubierto)), null),
                nombre);
    }

    private static boolean variasMonedas(List<List<Suma>> listas) {
        return listas.stream()
                        .flatMap(List::stream)
                        .map(Suma::moneda)
                        .distinct()
                        .count()
                > 1;
    }

    /** El total de una lista de una sola moneda (o vacia, cero). Solo se llama despues de {@link #variasMonedas}. */
    private static BigDecimal total(List<Suma> sumas) {
        return sumas.stream().map(Suma::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static long casos(List<Suma> sumas) {
        return sumas.stream().mapToLong(Suma::casos).sum();
    }
}
