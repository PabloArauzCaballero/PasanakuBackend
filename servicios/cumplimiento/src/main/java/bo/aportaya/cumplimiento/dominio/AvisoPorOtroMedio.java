package bo.aportaya.cumplimiento.dominio;

import java.time.OffsetDateTime;

/** CU-55 · como y cuando una persona le aviso a un afectado que no tenia como recibirlo. Quien, lo dice la sesion. */
public record AvisoPorOtroMedio(String medio, OffsetDateTime cuando) {}
