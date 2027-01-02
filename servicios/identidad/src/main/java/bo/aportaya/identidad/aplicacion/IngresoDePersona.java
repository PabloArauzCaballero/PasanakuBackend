package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PerfilDeAcceso;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.jooq.DSLContext;

/** CU-04 §2a · lo del ingreso que es distinto para una persona que para el personal interno. La regla esta en {@link FrenoDeIngreso}. */
record IngresoDePersona(
        FrenoDeIngreso freno,
        Optional<EnvioDelCodigoDeIngreso> envio,
        CierreDeIntento cierre,
        HasheadorDeCredencial hasheador,
        DesafioDeFactor desafio,
        CredencialSenuelo senuelo,
        PersonaQueRecuperaRepositorio personas,
        Optional<CodigoDeIngresoPorWhatsApp> porWhatsApp) {

    IngresoDePersona(
            FrenoDeIngreso freno,
            Optional<EnvioDelCodigoDeIngreso> envio,
            CierreDeIntento cierre,
            HasheadorDeCredencial hasheador,
            DesafioDeFactor desafio,
            Optional<CodigoDeIngresoPorWhatsApp> porWhatsApp) {
        this(
                freno,
                envio,
                cierre,
                hasheador,
                desafio,
                new CredencialSenuelo(hasheador),
                new PersonaQueRecuperaRepositorio(),
                porWhatsApp);
    }

    /**
     * El mismo camino que una cuenta real: decir «ese numero no existe» convierte el ingreso en un buscador de usuarios
     * registrados. Tampoco por el tiempo: se paga el mismo Argon2.
     */
    ResultadoDeAutenticacion queNoExiste(
            DSLContext dsl, UUID intentoId, FrenoDeIngreso.Estado estado, EntradaAutenticacion entrada) {
        hasheador.coincide(entrada.credencial(), senuelo.hash());
        return cierre.cerrar(
                dsl,
                intentoId,
                estado.enEspera() ? FrenoDeIngreso.EN_ESPERA : "CREDENCIAL_INVALIDA",
                freno.rechazo(estado, entrada));
    }

    /** Sin credencial guardada tambien se paga el Argon2 (mismo motivo que el usuario inexistente). */
    boolean credencialCorrecta(Optional<String> hash, EntradaAutenticacion entrada) {
        if (hash.isEmpty()) {
            hasheador.coincide(entrada.credencial(), senuelo.hash());
            return false;
        }
        return hasheador.coincide(entrada.credencial(), hash.get());
    }

    /** Vacio si la clave es la suya. En espera la clave no se mira, y se paga lo mismo que si se mirara. */
    Optional<ResultadoDeAutenticacion> mirarLaClave(
            DSLContext dsl,
            UUID usuario,
            UUID intentoId,
            FrenoDeIngreso.Estado estado,
            EntradaAutenticacion entrada,
            BooleanSupplier esLaClave) {
        if (estado.enEspera()) {
            return Optional.of(queNoExiste(dsl, intentoId, estado, entrada));
        }
        if (esLaClave.getAsBoolean()) {
            return Optional.empty();
        }
        freno.avisarSiCorresponde(dsl, usuario, estado, entrada);
        return Optional.of(cierre.cerrar(dsl, intentoId, "CREDENCIAL_INVALIDA", freno.rechazo(estado, entrada)));
    }

    /**
     * Pasado el techo, desde un telefono no conocido. Sin codigo, la respuesta es la misma que con la clave mala: que estaba bien
     * solo lo sabe quien recibe el codigo.
     */
    Optional<ResultadoDeAutenticacion> pasoMas(
            DSLContext dsl,
            UUID usuario,
            UUID intentoId,
            FrenoDeIngreso.Estado estado,
            EntradaAutenticacion entrada,
            Optional<String> factor,
            Optional<String> correo,
            Optional<Boolean> celularVale) {
        // Sin autenticador ni correo, el unico canal es el celular que confirmo.
        Optional<String> celular =
                factor.isPresent() ? Optional.empty() : porWhatsApp.flatMap(w -> w.telefonoConfirmado(dsl, usuario));
        if (entrada.factorPresentado().isEmpty()) {
            factor.ifPresent(tipo -> envio.ifPresentOrElse(
                    e -> e.enviar(usuario, tipo, correo.orElse(null), entrada.ip(), entrada.trazaId()),
                    () -> desafio.emitir(usuario, tipo, correo.orElse(null), entrada.ip())));
            celular.ifPresent(numero -> porWhatsApp.orElseThrow().enviar(numero, entrada));
            return Optional.of(cierre.cerrar(dsl, intentoId, "FACTOR_REQUERIDO", FrenoDeIngreso.pideCodigo()));
        }
        String valor = entrada.factorPresentado().get();
        if (!estado.sinMasCodigos()) {
            if (factor.map(tipo -> desafio.validar(usuario, tipo, valor)).orElse(false)) {
                return Optional.empty();
            }
            if (celular.isPresent()) {
                // Quien lo atiende pregunta a la pasarela sin transaccion y vuelve a entrar con la respuesta.
                if (celularVale.isEmpty()) {
                    throw new CodigoDeIngresoPorWhatsApp.FaltaComprobarElCelular(celular.get());
                }
                if (celularVale.get()) {
                    return Optional.empty();
                }
            }
        }
        freno.avisarSiCorresponde(dsl, usuario, estado, entrada);
        return Optional.of(cierre.cerrar(dsl, intentoId, "TOKEN_VENCIDO", FrenoDeIngreso.codigoQueNoSirve()));
    }

    ResultadoDeAutenticacion sinLaPasarelaAdentro(
            EntradaAutenticacion entrada,
            OffsetDateTime ahora,
            Function<Optional<Boolean>, ResultadoDeAutenticacion> ingreso) {
        return porWhatsApp
                .map(w -> w.sinLaPasarelaAdentro(entrada, ahora, ingreso))
                // Armado a mano, sin celular: quien llama pone la transaccion.
                .orElseGet(() -> ingreso.apply(Optional.empty()));
    }

    boolean otroBloqueo(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        return personas.tieneOtroBloqueo(dsl, usuario, ahora);
    }

    /** «No habilitada» prueba que la clave estaba bien: pasado el techo tampoco se dice. */
    ResultadoDeAutenticacion noHabilitada(
            FrenoDeIngreso.Estado estado, EntradaAutenticacion entrada, PerfilDeAcceso perfil, String mensaje) {
        return !perfil.esOperador() && estado.callado()
                ? freno.rechazo(estado, entrada)
                : ResultadoDeAutenticacion.rechazado(CodigoError.de(4, 2), mensaje);
    }
}
