package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.SemillaTotp;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.dominio.CifradorSimetrico;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** El TOTP de un enlace de un solo uso: generarlo, comprobar su primer codigo y activarlo. Sin transaccion propia. */
final class FactorDeInvitacion {

    private final FactorTotpRepositorio factores;
    private final LlavesDeFactor llaves;
    private final VerificadorTotp verificador;
    private final SecureRandom azar = new SecureRandom();

    FactorDeInvitacion(FactorTotpRepositorio factores, LlavesDeFactor llaves, VerificadorTotp verificador) {
        this.factores = factores;
        this.llaves = llaves;
        this.verificador = verificador;
    }

    /** El paso aceptado, o el rechazo y si cuenta como intento fallido del enlace. */
    record Comprobacion(Instant paso, ErrorDeNegocio rechazo, boolean cuentaComoIntento) {}

    EnrolarTotp.Inicio iniciar(DSLContext dsl, UUID usuario) {
        String semilla = SemillaTotp.nueva(azar);
        UUID factorId = factores.iniciar(
                dsl, usuario, CifradorSimetrico.cifrar(semilla, llaves.llaveVigente()), llaves.vigente());
        String cuenta = factores.codigoPublicoDe(dsl, usuario).orElse(usuario.toString());
        return new EnrolarTotp.Inicio(factorId, semilla, EnrolarTotp.uri(cuenta, semilla));
    }

    Comprobacion comprobar(DSLContext dsl, UUID usuario, UUID factorId, String codigo, OffsetDateTime ahora) {
        if (factorId == null || codigo == null) {
            return rechazo(4, "Escribi el codigo de tu app.", false);
        }
        var pendiente = factores.pendiente(dsl, usuario, factorId);
        if (pendiente.isEmpty()) {
            return rechazo(8, "Ese enrolamiento no existe o ya se confirmo. Genera otro.", false);
        }
        Optional<Instant> paso = verificador
                .semillaDe(
                        pendiente.get().id(),
                        pendiente.get().secretoCifrado(),
                        pendiente.get().versionLlave())
                .flatMap(semilla -> VerificadorTotp.pasoAceptado(semilla, codigo, ahora.toInstant(), Optional.empty()));
        return paso.map(aceptado -> new Comprobacion(aceptado, null, false))
                .orElseGet(() ->
                        rechazo(4, "Ese codigo no coincide. Revisa la hora del telefono y proba de nuevo.", true));
    }

    /** El factor viejo se apaga ANTES de confirmar el nuevo: nunca hay dos principales. */
    void activar(DSLContext dsl, UUID usuario, UUID factorId, Instant paso, OffsetDateTime ahora) {
        factores.desactivarOtros(dsl, usuario, factorId);
        if (!factores.confirmar(dsl, usuario, factorId, paso.atOffset(ZoneOffset.UTC), ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(4, 8), "Ese enrolamiento ya no esta disponible.");
        }
    }

    boolean yaTuvoUno(DSLContext dsl, UUID usuario) {
        return factores.algunaVezConfirmoTotp(dsl, usuario);
    }

    private static Comprobacion rechazo(int numero, String mensaje, boolean cuenta) {
        return new Comprobacion(null, new ErrorDeNegocio(CodigoError.de(4, numero), mensaje), cuenta);
    }
}
