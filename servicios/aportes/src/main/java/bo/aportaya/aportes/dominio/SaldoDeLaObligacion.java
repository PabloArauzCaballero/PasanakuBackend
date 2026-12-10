package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;

/**
 * CU-21 y CU-19 · Cuanto falta pagar de una obligacion. Puro.
 *
 * <p>Lo pagado y lo condonado **cuentan igual** contra el esperado. Lo que el fondo del grupo pone cuando vence la
 * gracia (modelo A, F3) NO descuenta la obligacion: el moroso queda debiendo y se lo debe al fondo (subrogacion en
 * {@code garantia}); H2.S1.M9 retiro la columna {@code monto_cubierto_garantia} del fondo mutual viejo.
 */
public final class SaldoDeLaObligacion {

    private SaldoDeLaObligacion() {}

    public record Estado(Dinero esperado, Dinero pagado, Dinero condonado) {

        public Dinero cubierto() {
            return pagado.mas(condonado);
        }

        public Dinero pendiente() {
            Dinero falta = esperado.menos(cubierto());
            // Nunca negativo: si se pago de mas, la obligacion esta cubierta y el
            // excedente es otro problema —una devolucion—, no un pendiente negativo
            // que confundiria todas las sumas de arriba.
            return falta.esNegativo() ? Dinero.cero(esperado.moneda()) : falta;
        }

        public boolean estaSaldada() {
            return pendiente().esCero();
        }
    }

    /**
     * R19-07 · el estado que escribe un movimiento de saldo: {@code PAGADO}, {@code PENDIENTE} o {@code PAGADO_PARCIAL},
     * nunca {@code EN_MORA}. La transicion a mora (con su rastro y su aviso {@code aportes.cuota_en_mora}) la hace
     * {@code MoraDeCuotasVencidas.alMoverElSaldo}, el unico punto que escribe {@code EN_MORA}.
     */
    public static String estadoSinMora(Estado estado) {
        return estadoSegunSaldo(estado, false);
    }

    /**
     * El estado que corresponde escribir, segun lo que falta.
     *
     * <p>Los nombres son los de {@code ck_obligacion_aporte_estado}, no los que uno
     * escribiria de memoria: la base admite PAGADO_PARCIAL y rechaza PARCIAL.
     */
    public static String estadoSegunSaldo(Estado estado, boolean vencida) {
        if (estado.estaSaldada()) {
            return "PAGADO";
        }
        if (estado.cubierto().esCero()) {
            return vencida ? "EN_MORA" : "PENDIENTE";
        }
        return vencida ? "EN_MORA" : "PAGADO_PARCIAL";
    }
}
