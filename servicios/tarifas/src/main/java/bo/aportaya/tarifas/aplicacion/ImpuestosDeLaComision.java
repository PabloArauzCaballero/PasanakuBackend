package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Vigente;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Condicion 155 · los impuestos de una comision: los mismos que la cotizacion (IVA e IT segun el concepto), anotados en el
 * devengo como registro de lo cobrado; la factura calcula los suyos con las reglas del dia en que se emite. El dia es el de
 * Bolivia.
 */
@Component
public class ImpuestosDeLaComision {

    private final TarifarioRepositorio tarifarios;
    private final DevengoRepositorio devengos;

    public ImpuestosDeLaComision(TarifarioRepositorio tarifarios, DevengoRepositorio devengos) {
        this.tarifarios = tarifarios;
        this.devengos = devengos;
    }

    /**
     * Anota el detalle del impuesto del devengo. La cotizacion pudo hacerse el dia anterior, con otro metodo: se toma el dia cuyo
     * calculo da el impuesto cotizado. Si ninguno lo da, no se anota nada antes que anotar un detalle que no suma.
     */
    void anotar(
            DSLContext dsl,
            java.util.UUID devengoId,
            TarifarioRepositorio.Concepto concepto,
            Dinero comision,
            Dinero total,
            Dinero impuesto,
            OffsetDateTime momento,
            String periodoFiscal) {
        LocalDate dia = diaDe(momento);
        for (LocalDate candidato : List.of(dia, dia.minusDays(1))) {
            var vigentes = tarifarios.impuestosVigentes(dsl, candidato);
            if (faltaElIva(concepto, vigentes)) {
                // Probar un dia no frena el devengo: sin IVA ese dia, ahi no hay detalle que anotar.
                continue;
            }
            var calculo = calcular(concepto, comision, total, delConcepto(concepto, vigentes));
            if (calculo.impuestos().equals(impuesto)) {
                for (var linea : calculo.lineas()) {
                    boolean incluido = linea.impuesto().metodo() == ImpuestosDelImporte.Metodo.INCLUIDO_EN_PRECIO;
                    devengos.registrarImpuesto(
                            dsl,
                            devengoId,
                            linea.impuesto().id(),
                            (incluido ? calculo.total() : calculo.neto()).monto(),
                            linea.impuesto().alicuota(),
                            linea.monto().monto(),
                            concepto.precioIncluyeImpuesto(),
                            periodoFiscal);
                }
                return;
            }
        }
    }

    /**
     * El IVA a facturar: el de las reglas que rigen el dia de la FACTURA (decision del dueno, 2026-12-30), no el de la
     * comision. Lo anotado al devengar queda como registro de lo cobrado; una factura ya emitida no se recalcula.
     */
    Dinero ivaDe(DSLContext dsl, DevengoRepositorio.Devengo devengo, OffsetDateTime emision) {
        var concepto = tarifarios.conceptoPorId(dsl, devengo.conceptoId()).orElse(null);
        if (concepto == null || !concepto.gravadoIva()) {
            return Dinero.cero(devengo.montoTotal().moneda());
        }
        var vigentes = tarifarios.impuestosVigentes(dsl, diaDe(emision));
        if (faltaElIva(concepto, vigentes)) {
            throw new ErrorDeNegocio(CodigoError.de(32, 6), "No hay IVA cargado para la fecha de la factura.");
        }
        var tributos = delConcepto(concepto, vigentes);
        return calcular(concepto, devengo.montoComision(), devengo.montoTotal(), tributos).lineas().stream()
                .filter(l -> "IVA".equals(l.impuesto().codigo()))
                .findFirst()
                .orElseThrow()
                .monto();
    }

    private static ImpuestosDelImporte.Resultado calcular(
            TarifarioRepositorio.Concepto concepto, Dinero comision, Dinero total, List<Vigente> tributos) {
        return concepto.precioIncluyeImpuesto()
                ? ImpuestosDelImporte.contenidosEn(total, tributos)
                : ImpuestosDelImporte.sumadosA(comision, tributos);
    }

    private static boolean faltaElIva(TarifarioRepositorio.Concepto concepto, List<Vigente> vigentes) {
        return concepto.gravadoIva() && vigentes.stream().noneMatch(i -> "IVA".equals(i.codigo()));
    }

    private static List<Vigente> delConcepto(TarifarioRepositorio.Concepto concepto, List<Vigente> vigentes) {
        return vigentes.stream()
                .filter(i -> "IVA".equals(i.codigo()) && concepto.gravadoIva()
                        || "IT".equals(i.codigo()) && concepto.gravadoIt())
                .toList();
    }

    private static LocalDate diaDe(OffsetDateTime momento) {
        return LocalDate.ofInstant(momento.toInstant(), Reloj.ZONA);
    }
}
