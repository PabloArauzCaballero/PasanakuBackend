package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio.Tarifario;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;

/** CU-34 · la version que entra reemplaza a la que rige, si no pierde ninguna operacion, es mas nueva y no sube nada sin aviso. */
final class RelevoDeTarifario {

    private final CambioTarifarioRepositorio tarifarios;

    RelevoDeTarifario(CambioTarifarioRepositorio tarifarios) {
        this.tarifarios = tarifarios;
    }

    /** Cierra la que rige. Antes de abrir la nueva: si no, el EXCLUDE de R-TAR-01 la rechaza por solapamiento. */
    void hacer(DSLContext dsl, Tarifario rige, Tarifario nuevo, boolean avisado, OffsetDateTime ahora) {
        if (rige.version() > nuevo.version()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 7), "Ya rige la version " + rige.version() + ": no se vuelve a una anterior.");
        }
        var pierde = tarifarios.operacionesQuePierde(dsl, rige.id(), nuevo.id());
        if (!pierde.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 8),
                    "A esta version le falta la tarifa de " + String.join(", ", pierde)
                            + ", que hoy se cobra: esas operaciones se rechazarian. Carga la que falta en esta misma version y"
                            + " volve a intentar; si va a ser gratuita, tambien se carga.");
        }
        // R-TAR-08: se compara con lo que se paga hoy, no con una version que nunca rigio.
        if (!avisado && tarifarios.subeElPrecio(dsl, rige.id(), nuevo.id(), ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 1),
                    "Esta version cobra mas que la que rige y se publico sin preaviso: publicala como incremento.");
        }
        tarifarios.sustituir(dsl, rige.id(), ahora);
    }
}
