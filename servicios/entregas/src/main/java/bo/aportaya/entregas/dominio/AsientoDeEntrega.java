package bo.aportaya.entregas.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * El asiento que el mayor tiene que registrar cuando el proveedor CONFIRMA que el pozo salio hacia el beneficiario.
 *
 * <p>Este servicio no escribe el libro (invariante 12): solo nucleo-financiero. Lo que sale de aca es una propuesta
 * con partidas que viaja en el evento {@code entregas.desembolso_acreditado}, para que el consumidor la registre
 * con CU-24. Cuadra por construccion (debe = haber, importe positivo) y se identifica por su origen
 * ({@code ENTREGA}, id de la entrega): un evento entregado dos veces se registra una sola vez.
 *
 * <p>Las cuentas son <b>logicas</b>: el plan de cuentas lo gobierna contabilidad y aca no se inventa un codigo
 * (ambiguedad A5 del carril C). La entrega neta explica, linea por linea, de donde salio cada descuento (regla 91.3.4):
 *
 * <ul>
 *   <li><b>Debe</b> {@code POZO_GRUPO}: la bolsa que sale = neto + deducciones.
 *   <li><b>Haber</b> {@code DESEMBOLSO_CONFIRMADO}: el neto que el proveedor confirmo.
 *   <li><b>Haber</b> {@code FONDO_DE_GARANTIA} por la deuda propia cubierta por el fondo (D23: vuelve al fondo) y
 *       {@code DEDUCCION_<TIPO>} por cualquier otro tipo: una linea por deduccion aplicada (la suma de deducciones nunca supera la
 *       bolsa: lo garantiza la base, {@code ck_entrega_neto_no_negativo}). Sin deducciones, sale el principal COMPLETO
 *       (A6) y el asiento queda como siempre.
 * </ul>
 */
public record AsientoDeEntrega(UUID entregaId, Dinero monto, List<Deduccion> deducciones) {

    public static final String POZO_GRUPO = "POZO_GRUPO";
    public static final String DESEMBOLSO_CONFIRMADO = "DESEMBOLSO_CONFIRMADO";
    public static final String PREFIJO_DEDUCCION = "DEDUCCION_";

    /** D23: la deuda propia cubierta por el fondo VUELVE al fondo: su linea acredita la reserva, no una cuenta de deduccion. */
    public static final String RESERVA_DEL_FONDO = "FONDO_DE_GARANTIA";

    public static final String TIPO_REPOSICION_AL_FONDO = "REPOSICION_FONDO_GARANTIA";

    public static final String ORIGEN_TIPO = "ENTREGA";

    /** Una deduccion aplicada a la entrega: su tipo (catalogo cerrado de la base) y su importe. */
    public record Deduccion(String tipo, Dinero monto) {
        public Deduccion {
            if (tipo == null || !tipo.matches("[A-Z_]+")) {
                throw new ErrorDeDominio("El tipo de deduccion no es un codigo del catalogo: " + tipo);
            }
            if (monto.esCero() || monto.esNegativo()) {
                throw new ErrorDeDominio("Una deduccion es por un importe positivo: " + monto);
            }
        }
    }

    public AsientoDeEntrega(UUID entregaId, Dinero monto) {
        this(entregaId, monto, List.of());
    }

    public AsientoDeEntrega {
        if (monto.esCero() || monto.esNegativo()) {
            throw new ErrorDeDominio("El asiento de una entrega es por un importe positivo: " + monto);
        }
        deducciones = List.copyOf(deducciones);
        for (Deduccion d : deducciones) {
            if (!d.monto().moneda().equals(monto.moneda())) {
                throw new ErrorDeDominio("Una deduccion en otra moneda no se suma a la entrega (regla 91.1.2).");
            }
        }
    }

    public record Partida(String cuenta, Dinero debe, Dinero haber) {}

    public List<Partida> partidas() {
        Dinero cero = Dinero.cero(monto.moneda());
        Dinero bolsa = deducciones.stream().map(Deduccion::monto).reduce(monto, Dinero::mas);
        List<Partida> partidas = new ArrayList<>();
        partidas.add(new Partida(POZO_GRUPO, bolsa, cero));
        partidas.add(new Partida(DESEMBOLSO_CONFIRMADO, cero, monto));
        for (Deduccion d : deducciones) {
            partidas.add(new Partida(cuentaDe(d), cero, d.monto()));
        }
        return partidas;
    }

    private static String cuentaDe(Deduccion d) {
        return TIPO_REPOSICION_AL_FONDO.equals(d.tipo()) ? RESERVA_DEL_FONDO : PREFIJO_DEDUCCION + d.tipo();
    }

    /** La forma que viaja en el evento: cadenas decimales, nunca numeros. */
    public Map<String, Object> comoCarga() {
        return comoCarga(partidas());
    }

    /** El contra-asiento: las mismas cuentas con el debe y el haber cambiados. El original no se toca (regla 91.1.3). */
    public Map<String, Object> inverso() {
        return comoCarga(partidas().stream()
                .map(p -> new Partida(p.cuenta(), p.haber(), p.debe()))
                .toList());
    }

    private Map<String, Object> comoCarga(List<Partida> partidas) {
        return Map.of(
                "origenTipo",
                ORIGEN_TIPO,
                "origenId",
                entregaId.toString(),
                "partidas",
                partidas.stream()
                        .map(p -> Map.<String, Object>of(
                                "cuenta",
                                p.cuenta(),
                                "debe",
                                p.debe().toString(),
                                "haber",
                                p.haber().toString(),
                                "moneda",
                                p.debe().moneda().name()))
                        .toList());
    }
}
