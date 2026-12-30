package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.CalendarioDelCatalogo;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.puertos.DiasSinCotizacion;
import bo.aportaya.tarifas.infraestructura.CotizacionManualRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import org.jooq.DSLContext;

/**
 * Para que dia se puede cargar a mano una cotizacion nueva (R-TAR-28): sin oficial y sin otra autorizada, y reciente o con
 * operaciones esperando medirse. El ultimo dia habil antes de un fin de semana o feriado pendiente tambien vale: es la
 * cotizacion con la que se miden (R-UIF-04).
 */
final class DiaQueSeCarga {

    private static final CodigoError YA_HAY_OFICIAL = CodigoError.de(30, 8);
    private static final CodigoError FECHA_NO_ADMITIDA = CodigoError.de(30, 9);
    private static final CodigoError YA_HAY_UN_PEDIDO = CodigoError.de(30, 12);

    private final CotizacionManualRepositorio manuales;
    private final TipoDeCambioRepositorio catalogo;
    private final Reloj reloj;
    private final DiasSinCotizacion sinCotizacion;
    private final int vigenciaEnDias;

    DiaQueSeCarga(
            CotizacionManualRepositorio manuales,
            TipoDeCambioRepositorio catalogo,
            Reloj reloj,
            DiasSinCotizacion sinCotizacion,
            int vigenciaEnDias) {
        this.manuales = manuales;
        this.catalogo = catalogo;
        this.reloj = reloj;
        this.sinCotizacion = sinCotizacion;
        this.vigenciaEnDias = vigenciaEnDias;
    }

    /** Lo que hay que preguntarle a cumplimiento por ese dia, antes de abrir la transaccion. Uno reciente no pregunta. */
    Optional<Set<LocalDate>> esperando(LocalDate dia) {
        return dia.isBefore(reloj.hoy().minusDays(vigenciaEnDias)) ? sinCotizacion.pendientes() : Optional.empty();
    }

    void exigirQueSeCargue(DSLContext dsl, LocalDate dia, Optional<Set<LocalDate>> esperando) {
        LocalDate hoy = reloj.hoy();
        if (dia.isAfter(hoy)) {
            throw new ErrorDeNegocio(FECHA_NO_ADMITIDA, "No se carga la cotizacion de un dia que todavia no llego.");
        }
        if (dia.isBefore(hoy.minusDays(vigenciaEnDias))) {
            exigirOperacionesEsperando(new CalendarioDelCatalogo(dsl), dia, esperando);
        }
        exigirSinOficial(dsl, dia);
        exigirSinAutorizada(dsl, dia);
    }

    void exigirSinOficial(DSLContext dsl, LocalDate dia) {
        if (catalogo.ultimo(dsl, Moneda.USD, Moneda.BOB, dia, CargarTipoDeCambioOficial.FUENTE)
                .filter(o -> o.fecha().equals(dia))
                .isPresent()) {
            throw new ErrorDeNegocio(YA_HAY_OFICIAL, "Ese dia ya tiene la cotizacion oficial: no hace falta cargarla.");
        }
    }

    void exigirSinAutorizada(DSLContext dsl, LocalDate dia) {
        if (manuales.autorizadaDe(dsl, dia).isPresent()) {
            throw new ErrorDeNegocio(YA_HAY_UN_PEDIDO, "Ese dia ya tiene una cotizacion autorizada: corregila.");
        }
    }

    private void exigirOperacionesEsperando(
            CalendarioHabil calendario, LocalDate dia, Optional<Set<LocalDate>> esperando) {
        var pendientes = esperando.orElseThrow(() -> new ErrorDeNegocio(
                FECHA_NO_ADMITIDA, "No se pudo comprobar si ese dia tiene operaciones esperando. Proba de nuevo."));
        if (pendientes.stream().noneMatch(p -> sirvePara(calendario, dia, p))) {
            throw new ErrorDeNegocio(
                    FECHA_NO_ADMITIDA,
                    "Un dia de hace mas de " + vigenciaEnDias + " dias solo se carga si tiene operaciones esperando.");
        }
    }

    /** La del dia mismo, o la del ultimo dia habil si despues no hubo ninguno hasta el pendiente, dentro de la vigencia. */
    private boolean sirvePara(CalendarioHabil calendario, LocalDate dia, LocalDate pendiente) {
        if (dia.equals(pendiente)) {
            return true;
        }
        return calendario.esHabil(dia)
                && dia.isBefore(pendiente)
                && !pendiente.isAfter(dia.plusDays(vigenciaEnDias))
                && dia.plusDays(1).datesUntil(pendiente.plusDays(1)).allMatch(calendario::esNoHabil);
    }
}
