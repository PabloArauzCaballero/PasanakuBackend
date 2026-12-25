package bo.aportaya.kyc.dominio;

import java.time.LocalDate;

/**
 * H4.S3.M4 (AMB-F5) · lo que identidad necesita del documento de una cuenta incompleta para devolver el borrador del
 * alta: tipo, lugar y vencimiento. El numero no viaja, ni cifrado ni hasheado.
 */
public record ResumenDeDocumento(String tipo, String lugarExpedicion, LocalDate fechaExpiracion) {}
