package bo.aportaya.garantia.dominio;

import java.util.UUID;

/** El reemplazo en curso de un expediente y en que paso esta (CU-66). */
public record ReemplazoVivo(UUID reemplazoId, String estado) {}
