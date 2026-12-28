package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.PeriodoDeControl;
import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · CONTABILIDAD de {@code nucleo-financiero}: saldo sin identificar (2.1.04), movimientos de billetera sin asiento (la
 * misma cuenta de CU-192) y dias cerrados que cuadraron. Todo se puede volver a calcular.
 */
@Component
public class IndicadoresDeContabilidad implements CalculadorDeIndicadores {

    private static final String SIN_IDENTIFICAR = "2.1.04";
    private static final Set<SituacionContable> SIN_ASENTAR =
            Set.of(SituacionContable.SIN_ASIENTO, SituacionContable.ASIENTO_NO_COINCIDE);

    private final SaldosDelMayorRepositorio saldos;
    private final ControlContableRepositorio control;
    private final CierreDiarioRepositorio cierres;

    public IndicadoresDeContabilidad(
            SaldosDelMayorRepositorio saldos, ControlContableRepositorio control, CierreDiarioRepositorio cierres) {
        this.saldos = saldos;
        this.control = control;
        this.cierres = cierres;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var calculados = new ArrayList<Calculado>();
        var definicion = new Definicion("SALDO_SIN_IDENTIFICAR", Unidad.DINERO, 0, false);
        for (Moneda moneda : Moneda.values()) {
            var saldo = saldos.al(dsl, periodo.rango().fin(), moneda, SIN_IDENTIFICAR);
            var indicador = Indicador.publicar(definicion, Medicion.de(saldo.monto(), saldo.asientos()), null);
            calculados.add(
                    Calculado.reconstruible(indicador, "Saldo sin identificar").soloParaElLibro());
        }
        calculados.addAll(sinAsiento(dsl, periodo));
        calculados.add(cierresCuadrados(dsl, periodo));
        return List.copyOf(calculados);
    }

    /** Las que no tienen regla contable van aparte: a esas no les falta un asiento, les falta que Contabilidad lo defina. */
    private List<Calculado> sinAsiento(DSLContext dsl, PeriodoDeTablero periodo) {
        var revisado =
                new PeriodoDeControl(periodo.rango().inicio(), periodo.rango().fin());
        var sinAsiento = new Definicion("OPERACIONES_SIN_ASIENTO", Unidad.CONTEO, 0, true);
        var sinRegla = new Definicion("OPERACIONES_SIN_REGLA_CONTABLE", Unidad.CONTEO, 0, true);
        boolean huboMovimientos = control.movimientosDe(dsl, revisado) > 0;
        long faltan = 0;
        long sinDefinir = 0;
        if (huboMovimientos) {
            for (var grupo : control.resumenPorRevisar(dsl, revisado)) {
                if (SIN_ASENTAR.contains(grupo.situacion())) {
                    faltan += grupo.cantidad();
                } else if (grupo.situacion() == SituacionContable.SIN_REGLA_CONTABLE) {
                    sinDefinir += grupo.cantidad();
                }
            }
        }
        return List.of(
                conteo(sinAsiento, huboMovimientos, faltan, "Operaciones sin asiento"),
                conteo(sinRegla, huboMovimientos, sinDefinir, "Operaciones sin regla contable"));
    }

    private static Calculado conteo(Definicion d, boolean huboMovimientos, long cuantos, String nombre) {
        var indicador = huboMovimientos
                ? Indicador.publicar(d, Medicion.conteo(cuantos), null)
                : Indicador.sinValor(d, Motivo.SIN_DATOS);
        return Calculado.reconstruible(indicador, nombre);
    }

    private Calculado cierresCuadrados(DSLContext dsl, PeriodoDeTablero periodo) {
        var desde = periodo.rango().inicio();
        var hasta = periodo.rango().fin();
        var definicion = new Definicion("CIERRES_CUADRADOS", Unidad.PORCENTAJE, 0, false);
        var indicador = cierres.huboAlgunCierre(dsl, hasta)
                ? Indicador.publicar(
                        definicion,
                        Medicion.tasa(
                                cierres.cuadradosEntre(dsl, desde, hasta), ChronoUnit.DAYS.between(desde, hasta) + 1),
                        null)
                : Indicador.sinValor(definicion, Motivo.SIN_DATOS);
        return Calculado.reconstruible(indicador, "Cierres diarios cuadrados");
    }
}
