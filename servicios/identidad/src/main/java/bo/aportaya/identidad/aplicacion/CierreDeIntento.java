package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor.Emision;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Como termina un intento de ingreso (CU-04): deja el motivo escrito y aplica la politica de bloqueo. */
final class CierreDeIntento {

    static final CodigoError CORREO_NO_ENVIADO = CodigoError.de(4, 15);
    static final CodigoError CLAVE_RECIEN_RECUPERADA = CodigoError.de(9, 13);

    private final AccesoRepositorio accesos;
    private final Outbox outbox;

    CierreDeIntento(AccesoRepositorio accesos, Outbox outbox) {
        this.accesos = accesos;
        this.outbox = outbox;
    }

    /** No hay codigo que sirva: si falta esperar, dice desde cuando se puede pedir otro. Solo con la clave ya comprobada. */
    static ResultadoDeAutenticacion codigoQueNoSalio(Emision emision, OffsetDateTime ahora, CodigoError siFallo) {
        return hayQueEsperar(emision, ahora)
                .orElseGet(() -> ResultadoDeAutenticacion.rechazado(
                        siFallo, "No pudimos enviar el codigo. Volve a intentarlo."));
    }

    /** El codigo por correo salio, falta esperar para pedir otro, o hace falta el de su autenticador. */
    static ResultadoDeAutenticacion trasPedirElCodigo(
            Optional<Emision> emision, boolean dispositivoConfiable, OffsetDateTime ahora) {
        if (emision.map(Emision::id).isPresent()) {
            return ResultadoDeAutenticacion.factorEnviadoPorCorreo(dispositivoConfiable);
        }
        return emision.flatMap(e -> hayQueEsperar(e, ahora))
                .orElseGet(() -> ResultadoDeAutenticacion.faltaSegundoFactor(dispositivoConfiable));
    }

    private static Optional<ResultadoDeAutenticacion> hayQueEsperar(Emision emision, OffsetDateTime ahora) {
        return emision.espera(ahora.toInstant())
                .map(desde -> ResultadoDeAutenticacion.codigoDesde(
                        CORREO_NO_ENVIADO,
                        "Por ahora no podemos mandarte otro codigo. Volve a pedirlo a partir del "
                                + CodigoDeConfirmacion.diaYHora(desde) + ".",
                        desde));
    }

    ResultadoDeAutenticacion cerrar(DSLContext dsl, UUID intentoId, String motivo, ResultadoDeAutenticacion resultado) {
        accesos.cerrarIntento(dsl, intentoId, false, motivo);
        return resultado;
    }

    /** Cierra el intento y, si fallo un codigo ya presentado, lo cuenta para el bloqueo. */
    ResultadoDeAutenticacion cerrarContando(
            DSLContext dsl,
            UUID intentoId,
            UUID usuario,
            EntradaAutenticacion entrada,
            PoliticaDeIntentos politica,
            OffsetDateTime ahora,
            ResultadoDeAutenticacion resultado) {
        // Que el correo no haya salido, o que falte cumplir una espera, no es un error de la persona: no suma para el
        // bloqueo.
        boolean pideFactor = resultado.requiereFactorAdicional()
                || resultado
                        .codigo()
                        .filter(c -> CORREO_NO_ENVIADO.equals(c) || CLAVE_RECIEN_RECUPERADA.equals(c))
                        .isPresent();
        cerrar(dsl, intentoId, pideFactor ? "FACTOR_REQUERIDO" : "TOKEN_VENCIDO", resultado);
        if (!pideFactor && entrada.codigoCorreo().isPresent()) {
            bloquearSiCorresponde(dsl, usuario, entrada, politica, ahora);
        }
        return resultado;
    }

    /** {@code true} si este fallo completo el tope y la cuenta quedo bloqueada. */
    boolean bloquearSiCorresponde(
            DSLContext dsl,
            UUID usuario,
            EntradaAutenticacion entrada,
            PoliticaDeIntentos politica,
            OffsetDateTime ahora) {
        int fallidos = accesos.fallidosConsecutivos(dsl, usuario, ahora.minus(PoliticaDeIntentos.VENTANA_DE_CONTEO));
        if (!politica.debeBloquear(fallidos)) {
            return false;
        }
        accesos.bloquear(dsl, usuario, politica.duracionDelBloqueo(), ahora);
        outbox.emitir(dsl, evento("identidad.acceso_bloqueado", usuario, entrada));
        return true;
    }

    static EventoDominio evento(String tipo, UUID usuario, EntradaAutenticacion entrada) {
        // Identificadores, no datos derivados: el consumidor pregunta y obtiene la
        // verdad de ahora, no una copia que quedo vieja entre el commit y el relevo.
        return new EventoDominio(
                tipo, "usuario", usuario, Map.of("usuarioId", usuario.toString()), UUID.fromString(entrada.trazaId()));
    }
}
