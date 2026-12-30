package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import bo.aportaya.tarifas.dominio.MetodoDeCalculo;
import bo.aportaya.tarifas.dominio.PoliticaDeRedondeo;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-30 · cuanto cuesta una operacion segun un tarifario. Es la UNICA cuenta: la usan la cotizacion que despues se cobra y la
 * simulacion publica, para que lo que se muestra en la web sea lo mismo que se cobra. No guarda ni emite nada.
 */
@Component
public class PrecioDeUnaOperacion {

    /**
     * Decision del dueno (2026-12-30): se retira la comision del cobro por QR de la cuota. El unico cobro sobre este hecho
     * era la linea de comision de la orden QR, asi que ningun tarifario (ni el ya publicado, ni uno congelado) la cobra.
     * Lo ya cotizado y devengado queda como esta.
     */
    static final String HECHO_SIN_COMISION = "APORTE_ACREDITADO";

    private final TarifarioRepositorio tarifarios;
    private final Reloj reloj;
    private final ConversionConTipoDeCambioOficial conversion;
    private final TipoDeCambioRepositorio tiposDeCambio;
    private final String fuenteDelTipoDeCambio;

    public PrecioDeUnaOperacion(
            TarifarioRepositorio tarifarios,
            Reloj reloj,
            ConversionConTipoDeCambioOficial conversion,
            TipoDeCambioRepositorio tiposDeCambio,
            @Value("${aportaya.tarifas.tipo-cambio.fuente}") String fuenteDelTipoDeCambio) {
        this.tarifarios = tarifarios;
        this.reloj = reloj;
        this.conversion = conversion;
        this.tiposDeCambio = tiposDeCambio;
        this.fuenteDelTipoDeCambio = fuenteDelTipoDeCambio;
    }

    Precio calcular(DSLContext dsl, UUID tarifarioId, String hecho, Dinero importe, OffsetDateTime ahora) {
        boolean sinComision = HECHO_SIN_COMISION.equals(hecho);
        var elegido = tarifarios
                .concepto(dsl, tarifarioId, hecho)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(30, 1),
                        "La operacion «" + hecho + "» no tiene su tarifa cargada: no se puede cotizar."));
        MetodoDeCalculo.exigirCoherencia(elegido.metodoCalculo(), elegido.valorFijo(), elegido.valorPorcentual());

        // D14 (Pablo, 2026-12-08): si el importe viene en otra moneda que la del tarifario, se convierte con el
        // tipo de
        // cambio OFICIAL (BCB) y la fecha y la fuente usadas quedan en el desglose. Sin cotizacion valida no se
        // cobra
        // (AP-CU30-05): antes el numero se leia como si ya estuviera en la moneda del tarifario. Misma moneda: el
        // camino de siempre, sin linea de conversion.
        Dinero montoBase = importe;
        Optional<CalculoDeComision.LineaDesglose> lineaDeConversion = Optional.empty();
        Moneda monedaDelTarifario =
                tarifarios.monedaBase(dsl, tarifarioId).map(Moneda::valueOf).orElse(montoBase.moneda());
        if (monedaDelTarifario != montoBase.moneda()) {
            var convertido = conversion.convertir(
                    montoBase,
                    monedaDelTarifario,
                    // La fecha de la cotizacion oficial es la de Bolivia (D29): con la fecha UTC, de 20:00 a 24:00
                    // en
                    // La Paz «hoy» ya seria manana y una cotizacion vigente envejeceria un dia antes de tiempo.
                    reloj.hoy(),
                    tiposDeCambio.fuente(dsl, fuenteDelTipoDeCambio));
            montoBase = convertido.convertido();
            lineaDeConversion = Optional.of(new CalculoDeComision.LineaDesglose(
                    "TIPO_DE_CAMBIO", convertido.tipoDeCambio().detalle(), convertido.convertido()));
        }

        var regla =
                tarifarios.regla(dsl, elegido.id(), montoBase.monto(), ahora).orElse(null);
        PoliticaDeRedondeo redondeo =
                tarifarios.redondeo(dsl, elegido.politicaRedondeoId()).orElseGet(PoliticaDeRedondeo::alCentavo);

        var impuestos = tarifarios.impuestosVigentes(dsl, reloj.hoy());
        if (!sinComision && elegido.gravadoIva() && impuestos.stream().noneMatch(i -> "IVA".equals(i.codigo()))) {
            // Sin el impuesto cargado saldria con impuesto cero, y la factura despues no coincidiria.
            throw new ErrorDeNegocio(
                    CodigoError.de(30, 1), "Falta cargar el IVA que rige hoy: la operacion no se puede cotizar.");
        }
        var concepto = sinComision ? gratuito(elegido) : elegido.paraCalculo(regla);
        var calculo = CalculoDeComision.calcular(montoBase, concepto, impuestos, redondeo);

        var desglose = new java.util.ArrayList<>(calculo.desglose());
        lineaDeConversion.ifPresent(desglose::add);
        return new Precio(elegido.id(), elegido.codigo(), calculo, List.copyOf(desglose));
    }

    private static CalculoDeComision.Concepto gratuito(TarifarioRepositorio.Concepto c) {
        return new CalculoDeComision.Concepto(
                c.codigo(), c.nombreComercial(), MetodoDeCalculo.GRATUITO, null, null, null, null, false, false, false);
    }

    record Precio(
            UUID conceptoId,
            String conceptoCodigo,
            CalculoDeComision.Resultado calculo,
            List<CalculoDeComision.LineaDesglose> desglose) {}
}
