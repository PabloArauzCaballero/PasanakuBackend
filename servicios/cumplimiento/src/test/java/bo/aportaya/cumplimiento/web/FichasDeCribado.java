package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Fichas de un socio comercial para las pruebas web, con datos SINTETICOS. */
final class FichasDeCribado {

    private FichasDeCribado() {}

    static FichaDeCribado deSocio(
            UUID id, UUID socio, String resultado, int coincidencias, OffsetDateTime resuelto, OffsetDateTime creado) {
        return new FichaDeCribado(
                id,
                "PERSONA_JURIDICA",
                socio,
                resultado,
                coincidencias,
                "DOBLE-DECLARADO-A2-11",
                true,
                resuelto,
                creado,
                null);
    }
}
