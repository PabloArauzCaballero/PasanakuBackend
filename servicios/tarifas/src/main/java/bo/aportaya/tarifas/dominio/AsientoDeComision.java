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

    /**
     * D21 · cada cuenta lleva su codigo del plan (decision de Pablo): D 1.2.01 cuentas por cobrar de comisiones, H 4.1.01
     * ingreso (la 4.1 de la decision es un titulo y la base no le admite movimientos, R-CTB-02), H 2.2.01 impuesto por pagar. Es una constante de la DECISION, no una lectura del plan (regla 98.1): quien
     * registra, {@code nucleo-financiero}, verifica que el codigo exista en SU plan antes de asentar.
     */
    public enum Cuenta {
        COMISIONES_POR_COBRAR("1.2.01"),
        INGRESO_COMISIONES("4.1.01"),
        IMPUESTO_POR_PAGAR("2.2.01");

        private final String codigo;

        Cuenta(String codigo) {
            this.codigo = codigo;
        }

        public String codigo() {
            return codigo;
        }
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
                                "cuentaCodigo",
                                p.cuenta().codigo(),
                                "debe",
                                p.debe().toString(),
                                "haber",
                                p.haber().toString(),
                                "moneda",
                                p.debe().moneda().name()))
                        .toList());
    }
}
