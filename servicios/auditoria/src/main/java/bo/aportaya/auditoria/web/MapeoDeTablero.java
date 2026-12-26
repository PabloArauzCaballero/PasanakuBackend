package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero;
import bo.aportaya.auditoria.web.generado.modelo.Indicador;
import bo.aportaya.auditoria.web.generado.modelo.IndicadorSerieInner;
import bo.aportaya.auditoria.web.generado.modelo.IndicadorSinValor;
import bo.aportaya.auditoria.web.generado.modelo.SalidaTablero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/**
 * CU-98 · del resultado del caso de uso al contrato, sin logica. Una sola regla importa: **el valor sale como
 * cadena, con la escala que trae de la base**. Pasarlo a `number` lo convertiria en un doble en el navegador, y el
 * numero del tablero dejaria de ser el numero de la tabla.
 */
final class MapeoDeTablero {

    private MapeoDeTablero() {}

    static SalidaTablero aContrato(CU98PublicarTablero.SalidaTablero salida) {
        SalidaTablero cuerpo = new SalidaTablero(
                salida.periodo(),
                salida.provisorio(),
                SalidaTablero.DimensionEnum.fromValue(salida.dimension()),
                salida.indicadores().stream().map(MapeoDeTablero::aContrato).toList());
        salida.dimensionId().ifPresent(cuerpo::setDimensionId);
        cuerpo.setSinValor(salida.sinValor().stream()
                .map(s -> new IndicadorSinValor(
                                s.codigo(), IndicadorSinValor.MotivoEnum.fromValue(s.motivo()), s.calculadoEn())
                        .corregido(s.corregido()))
                .toList());
        return cuerpo;
    }

    private static Indicador aContrato(CU98PublicarTablero.Indicador indicador) {
        Indicador cuerpo = new Indicador(
                indicador.codigo(),
                indicador.nombre(),
                indicador.unidad(),
                Indicador.FamiliaEnum.fromValue(indicador.familia()),
                indicador.duenoFamilia(),
                indicador.definicionVersion(),
                indicador.oculto().isPresent(),
                indicador.calculadoEn());

        indicador.valor().map(MapeoDeTablero::comoCadena).ifPresent(cuerpo::setValor);
        indicador.casos().ifPresent(cuerpo::setCasos);
        cuerpo.setMinimoCasos(indicador.minimoCasos());
        indicador.meta().map(MapeoDeTablero::comoCadena).ifPresent(cuerpo::setMeta);
        indicador.cumpleMeta().ifPresent(cuerpo::setCumpleMeta);
        indicador
                .variacionPeriodoAnterior()
                .map(MapeoDeTablero::comoCadena)
                .ifPresent(cuerpo::setVariacionPeriodoAnterior);
        indicador
                .oculto()
                .map(m -> Indicador.MotivoOcultoEnum.fromValue(m.name()))
                .ifPresent(cuerpo::setMotivoOculto);
        cuerpo.setCorregido(indicador.corregido());
        indicador.datosDesde().ifPresent(cuerpo::setDatosDesde);
        cuerpo.setSerie(mapearSerie(indicador.serie()));
        return cuerpo;
    }

    private static List<IndicadorSerieInner> mapearSerie(List<CU98PublicarTablero.PuntoDeSerie> serie) {
        return serie.stream()
                .map(punto -> new IndicadorSerieInner(punto.periodo(), comoCadena(punto.valor()))
                        .definicionVersion(punto.definicionVersion()))
                .toList();
    }

    /**
     * `toPlainString` y no `toString`: para un valor chico o muy grande, `toString`
     * usa notacion cientifica —`1E+3`— y en un tablero eso no se lee, se adivina.
     */
    private static String comoCadena(BigDecimal valor) {
        return valor.toPlainString();
    }

    /** El patron del contrato no sabe que el 30 de febrero no existe: es la misma entrada mal formada, 400 AP-VAL-02. */
    static void exigirPeriodo(String periodo) {
        try {
            PeriodoDeTablero.de(periodo);
        } catch (ErrorDeDominio noExiste) {
            throw new ConstraintViolationException("El periodo no existe.", Set.of());
        }
    }
}
