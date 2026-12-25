package bo.aportaya.nucleofinanciero.dominio;

/**
 * Que acto confirma una evidencia de segundo factor. El nombre es el claim {@code proposito} que firma identidad y la version
 * es el primer campo de la ligadura: lo confirmado para uno nunca vale para otro. Contrato con identidad (regla 98.1.3).
 */
public enum Proposito {
    RETIRO("retiro-v1"),
    PAGO_QR("pago-qr-v1"),
    TRANSFERENCIA("transferencia-v1"),
    COMPRA("compra-v1"),
    COMPRA_EN_MERCADO("mercado-v1");

    private final String version;

    Proposito(String version) {
        this.version = version;
    }

    String version() {
        return version;
    }
}
