package bo.aportaya.tarifas.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * El asiento que el mayor tiene que registrar cuando se DEVENGA una comision.
 *
 * <p>Este servicio no escribe el libro (invariante 12): solo nucleo-financiero. Lo que sale de aca es una propuesta con
 * partidas que viaja en {@code tarifas.comision_devengada}, para que el consumidor generico de asientos la registre con
 * CU-24, una sola vez por evento. Cuadra por construccion:
 *
 * <ul>
 *   <li><b>Debe</b> {@code COMISIONES_POR_COBRAR}: el total devengado (lo que el usuario debe).
 *   <li><b>Haber</b> {@code INGRESO_COMISIONES}: el total menos el impuesto (la comision neta del descuento).
 *   <li><b>Haber</b> {@code IMPUESTO_POR_PAGAR}: el impuesto, solo si lo hay.
 * </ul>
 *
 * <p>Las cuentas son <b>logicas</b>: el codigo real del plan lo mapea nucleo-financiero (A5); aca no se lee ni se
 * inventa. El desglose por tributo (IVA / IT) no viaja en el devengo: el impuesto va entero a una sola cuenta logica.
 * Un devengo exonerado (total cero) no tiene asiento: la carga lleva {@code partidas} vacias.
 */
public record AsientoDeComision(UUID devengoId, Dinero total, Dinero impuesto) {

    public enum Cuenta {
        COMISIONES_POR_COBRAR,
        INGRESO_COMISIONES,
        IMPUESTO_POR_PAGAR
    }

    public static final String ORIGEN_TIPO = "COMISION";

    public AsientoDeComision {
        if (total.esNegativo() || impuesto.esNegativo()) {
            throw new ErrorDeDominio("El asiento de una comision no admite importes negativos.");
        }
        if (impuesto.esMayorQue(total)) {
            throw new ErrorDeDominio("El impuesto de la comision no puede superar su total devengado.");
        }
    }

    public record Partida(Cuenta cuenta, Dinero debe, Dinero haber) {}

    public List<Partida> partidas() {
        if (total.esCero()) {
            return List.of();
        }
        Dinero cero = Dinero.cero(total.moneda());
        Dinero ingreso = total.menos(impuesto);
        List<Partida> partidas = new ArrayList<>();
        partidas.add(new Partida(Cuenta.COMISIONES_POR_COBRAR, total, cero));
        if (!ingreso.esCero()) {
            partidas.add(new Partida(Cuenta.INGRESO_COMISIONES, cero, ingreso));
        }
        if (!impuesto.esCero()) {
            partidas.add(new Partida(Cuenta.IMPUESTO_POR_PAGAR, cero, impuesto));
        }
        return partidas;
    }

    /** La forma que viaja en el evento: cadenas decimales, nunca numeros. */
    public Map<String, Object> comoCarga() {
        return Map.of(
                "origenTipo",
                ORIGEN_TIPO,
                "origenId",
                devengoId.toString(),
                "partidas",
                partidas().stream()
                        .map(p -> Map.<String, Object>of(
                                "cuenta",
                                p.cuenta().name(),
                                "debe",
                                p.debe().toString(),
                                "haber",
                                p.haber().toString(),
                                "moneda",
                                p.debe().moneda().name()))
                        .toList());
    }
}
