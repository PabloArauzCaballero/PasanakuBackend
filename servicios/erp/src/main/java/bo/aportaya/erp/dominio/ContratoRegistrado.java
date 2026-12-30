package bo.aportaya.erp.dominio;

import java.util.UUID;

/** Lo que la pantalla de la empresa lee o registra. */
public record ContratoRegistrado(UUID id, AltaDeContrato datos, String proveedor, boolean reemplazado) {}
