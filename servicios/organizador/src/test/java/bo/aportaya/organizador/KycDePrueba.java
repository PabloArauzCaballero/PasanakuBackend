package bo.aportaya.organizador;

import bo.aportaya.organizador.dominio.DiligenciasReforzadas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.DSLContext;

/**
 * DOBLE declarado de kyc para las pruebas de caso de uso (regla 65): contesta {@code comprobarDiligenciaReforzada}
 * leyendo la verificacion que la fixtura dejo en {@code kyc.verificacion_kyc} de la base de prueba, con la misma lectura
 * que hace kyc (existe, APROBADA, de esa persona, nivel). No es kyc: el cliente HTTP real contra el pacto lo prueba
 * {@code DiligenciaReforzadaPactoContratoTest}, y la lectura real de kyc, {@code CUDiligenciaReforzadaTest} de kyc.
 *
 * <p>{@link #caer()} simula a kyc sin responder: lanza el mismo {@code AP-CU90-07} que el cliente real.
 */
final class KycDePrueba implements DiligenciasReforzadas {

    private final DSLContext dsl;
    private final AtomicBoolean caido = new AtomicBoolean();
    private final AtomicInteger preguntas = new AtomicInteger();

    KycDePrueba(DSLContext dsl) {
        this.dsl = dsl;
    }

    void caer() {
        caido.set(true);
    }

    void levantar() {
        caido.set(false);
    }

    int preguntas() {
        return preguntas.get();
    }

    @Override
    public Comprobacion comprobar(UUID verificacionId, UUID usuarioId) {
        preguntas.incrementAndGet();
        if (caido.get()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(90, 7),
                    "No pudimos comprobar tu diligencia reforzada en este momento. Proba de nuevo en unos minutos.");
        }
        var fila = dsl.fetchOptional(
                "SELECT usuario_id, estado, nivel_solicitado FROM kyc.verificacion_kyc WHERE id = ?", verificacionId);
        if (fila.isEmpty()) {
            return new Comprobacion(false, false, false, null);
        }
        var f = fila.get();
        return new Comprobacion(
                true,
                "APROBADA".equals(f.get("estado", String.class)),
                usuarioId.equals(f.get("usuario_id", UUID.class)),
                f.get("nivel_solicitado", String.class));
    }
}
