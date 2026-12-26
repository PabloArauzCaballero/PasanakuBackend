package bo.aportaya.aportes.dominio;

/**
 * Que confirma la evidencia. El nombre es el claim {@code proposito} que firma identidad y la version es el primer campo de la
 * ligadura: lo confirmado para uno nunca vale para otro. Contrato con identidad (regla 98.1.3).
 */
public enum ActoConfirmado {
    /** Pagar una cuota con saldo: destino = la obligacion, importe = su pendiente, clave = la Idempotency-Key. */
    PAGO_CUOTA("cuota-v1"),
    /** Encender el pago automatico: destino = la participacion; sin importe (0.00), porque autoriza los cobros que vengan. */
    PAGO_AUTOMATICO("pago-automatico-v1");

    private final String version;

    ActoConfirmado(String version) {
        this.version = version;
    }

    String version() {
        return version;
    }
}
