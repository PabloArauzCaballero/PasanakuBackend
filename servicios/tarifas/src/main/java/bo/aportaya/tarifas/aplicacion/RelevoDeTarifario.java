package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio.Tarifario;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-34 · la version que entra reemplaza a la que rige, si no pierde ninguna operacion, es mas nueva y no sube nada sin aviso. */
final class RelevoDeTarifario {

    private final CambioTarifarioRepositorio tarifarios;

    RelevoDeTarifario(CambioTarifarioRepositorio tarifarios) {
        this.tarifarios = tarifarios;
    }

    /** Pone en vigencia la nueva y cierra la que rige, si hay. */
    void hacer(DSLContext dsl, Tarifario nuevo, UUID persona, OffsetDateTime ahora) {
        // Contra la que rige y no contra la anterior: entre las dos puede haber otra que nunca entro.
        var rige = tarifarios.vigenteDe(dsl, nuevo.codigo());
        rige.ifPresent(r -> exigirQueSeaMasNueva(r, nuevo));
        // AP-CU34-01 · R-TAR-08: el plazo, lo que se aviso y lo que se paga hoy. Lo decide la base, igual que al
        // entrar.
        tarifarios.faltaAviso(dsl, nuevo.id()).ifPresent(motivo -> {
            throw new ErrorDeNegocio(CodigoError.de(34, 1), "Esta version no puede entrar: " + motivo + ".");
        });
        // Se cierra antes de abrir la nueva: si no, el EXCLUDE de R-TAR-01 la rechaza por solapamiento.
        rige.ifPresent(r -> {
            exigirQueNoPierda(dsl, r, nuevo);
            tarifarios.sustituir(dsl, r.id(), ahora);
        });
        if (!tarifarios.ponerVigente(dsl, nuevo.id(), nuevo.estado(), persona)) {
            throw new ErrorDeNegocio(CodigoError.de(34, 2), "Ese tarifario ya no estaba en " + nuevo.estado() + ".");
        }
    }

    private void exigirQueSeaMasNueva(Tarifario rige, Tarifario nuevo) {
        if (rige.version() > nuevo.version()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 7), "Ya rige la version " + rige.version() + ": no se vuelve a una anterior.");
        }
    }

    private void exigirQueNoPierda(DSLContext dsl, Tarifario rige, Tarifario nuevo) {
        var pierde = tarifarios.operacionesQuePierde(dsl, rige.id(), nuevo.id());
        if (!pierde.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(34, 8),
                    "A esta version le falta la tarifa, para algun importe, de " + String.join(", ", pierde)
                            + ", que hoy se cobra: esas operaciones se rechazarian. Carga lo que falta en esta misma version"
                            + " y volve a intentar; si va a ser gratuito, tambien se carga.");
        }
    }
}
