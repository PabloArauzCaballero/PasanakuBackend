package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M13 · IDCU-SEG-091 — el login no delata si la cuenta existe, ni por el mensaje ni
 * por el trabajo que hace: el usuario inexistente paga el mismo Argon2 que el existente con
 * clave equivocada. Contra PostgreSQL real. Datos sinteticos (regla 97.6).
 */
class CU04SinEnumeracionTest extends BaseDeCU04 {

    /** Cuenta cuantas verificaciones de credencial se hicieron: es el costo que no puede delatar. */
    private static final class HasheadorQueCuenta implements HasheadorDeCredencial {
        private final Argon2Hasheador real = new Argon2Hasheador("pimienta-de-prueba");
        final AtomicInteger verificaciones = new AtomicInteger();
        final AtomicInteger hasheos = new AtomicInteger();

        @Override
        public String hashear(char[] credencial) {
            hasheos.incrementAndGet();
            return real.hashear(credencial);
        }

        @Override
        public boolean coincide(char[] credencial, String hashGuardado) {
            verificaciones.incrementAndGet();
            return real.coincide(credencial, hashGuardado);
        }

        @Override
        public Parametros parametros() {
            return real.parametros();
        }
    }

    private final HasheadorQueCuenta hasheador = new HasheadorQueCuenta();

    private CU04Autenticar login() {
        return new CU04Autenticar(
                new Datos(dsl),
                new UsuarioRepositorio(),
                new AccesoRepositorio(),
                hasheador,
                new DesafioLocal(
                        correo,
                        new bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase(
                                dsl,
                                new bo.aportaya.identidad.infraestructura.SecretoDeInvitacion(
                                        "pepper-de-prueba-de-al-menos-32-caracteres")),
                        Reloj.delSistema()),
                new CorreoDeAccesoRepositorio(proteccion),
                new Outbox("identidad"),
                Reloj.delSistema(),
                bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador.APAGADO);
    }

    @Test
    @DisplayName(
            "Dado un teléfono registrado y otro libre · Cuando se ingresa con clave equivocada · Entonces la respuesta es idéntica (AP-CU04-01) y se pagó una verificación Argon2 en cada caso")
    void mismaRespuestaYMismoCosto() {
        CU04Autenticar cu = login();
        String registrado = telefonoUnico();
        participanteConCredencial(registrado);
        String libre = telefonoUnico();

        ResultadoDeAutenticacion deRegistrado = autenticar(cu, registrado, "clave-equivocada");
        int tras1 = hasheador.verificaciones.get();
        ResultadoDeAutenticacion deLibre = autenticar(cu, libre, "clave-equivocada");
        int tras2 = hasheador.verificaciones.get();

        assertThat(deRegistrado.exitoso()).isFalse();
        assertThat(deLibre.exitoso()).isFalse();
        assertThat(deLibre.codigo()).isEqualTo(deRegistrado.codigo()).contains(CodigoError.de(4, 1));
        assertThat(deLibre.mensaje()).isEqualTo(deRegistrado.mensaje());
        assertThat(tras1).as("verificaciones del usuario existente").isEqualTo(1);
        assertThat(tras2 - tras1).as("verificaciones del usuario inexistente").isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un usuario sin credencial guardada · Cuando se ingresa · Entonces también se paga la verificación y se rechaza igual")
    void sinCredencialGuardadaTambienPagaElCosto() {
        CU04Autenticar cu = login();
        String telefono = telefonoUnico();
        fixtura.usuario(telefono);

        ResultadoDeAutenticacion resultado = autenticar(cu, telefono, "cualquiera");

        assertThat(resultado.exitoso()).isFalse();
        assertThat(resultado.codigo()).contains(CodigoError.de(4, 1));
        assertThat(hasheador.verificaciones.get()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una sucesión de ingresos con clave mala · Cuando se compara existente contra inexistente · Entonces el tiempo medio difiere menos que el margen declarado")
    void tiempoDentroDelMargen() {
        CU04Autenticar cu = login();
        String registrado = telefonoUnico();
        participanteConCredencial(registrado);
        String libre = telefonoUnico();
        autenticar(cu, libre, "calentar"); // calienta el hash señuelo y la JVM
        autenticar(cu, registrado, "calentar");

        int n = 6;
        long existente = 0;
        long inexistente = 0;
        for (int i = 0; i < n; i++) {
            long t0 = System.nanoTime();
            autenticar(cu, registrado, "clave-equivocada");
            existente += System.nanoTime() - t0;
            long t1 = System.nanoTime();
            autenticar(cu, libre, "clave-equivocada");
            inexistente += System.nanoTime() - t1;
        }
        double mediaExistenteMs = existente / (double) n / 1e6;
        double mediaInexistenteMs = inexistente / (double) n / 1e6;
        System.out.printf("MEDICION_LOGIN existente=%.1fms inexistente=%.1fms%n", mediaExistenteMs, mediaInexistenteMs);

        // Margen declarado: 50 % del tiempo del existente. Sin señuelo el inexistente es ~0 (solo la base).
        assertThat(Math.abs(mediaExistenteMs - mediaInexistenteMs)).isLessThan(mediaExistenteMs * 0.5);
    }

    private ResultadoDeAutenticacion autenticar(CU04Autenticar cu, String telefono, String clave) {
        var entrada = new EntradaAutenticacion(
                telefono,
                clave.toCharArray(),
                "huella-" + telefono,
                "ANDROID",
                "127.0.0.1",
                "prueba",
                UUID.randomUUID().toString(),
                Optional.empty(),
                false,
                Duration.ofHours(12));
        return transaccion.execute(e -> cu.ejecutar(entrada, new PoliticaDeIntentos(50, Duration.ofMinutes(30))));
    }

    private static String telefonoUnico() {
        return "+5917" + String.format("%07d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 10_000_000L));
    }
}
