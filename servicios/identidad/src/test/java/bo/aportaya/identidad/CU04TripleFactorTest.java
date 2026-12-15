package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.DesafioPorTipo;
import bo.aportaya.identidad.infraestructura.FactorTotpRepositorio;
import bo.aportaya.identidad.infraestructura.LlavesDeFactor;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradorSimetrico;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.clientes.CodigoTotp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Real PostgreSQL, real OTP persistence and real TOTP cryptography; email delivery is an explicit in-memory double. */
class CU04TripleFactorTest extends BaseDeCU04 {
    private static final String LLAVE = "llave-sintetica-de-integracion-32-caracteres";
    private static final String SEMILLA = "JBSWY3DPEHPK3PXP";
    private CU04Autenticar autenticar;
    private UUID usuario;
    private String telefono;
    private String destino;

    @BeforeEach
    void preparar() {
        telefono = "+5917" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        usuario = participanteConCredencial(telefono);
        destino = UUID.randomUUID() + "@example.test";
        fixtura.correoConfirmadoEnAlta(usuario, destino, proteccion.huellaDestino(destino));
        fixtura.factor(usuario, "TOTP", true, true);
        dsl.execute(
                "UPDATE identidad.factor_mfa SET secreto_cifrado = ? WHERE usuario_id = ?",
                CifradorSimetrico.cifrar(SEMILLA, LLAVE),
                usuario);
        // La base efimera de CI carga el esquema, sin las semillas operativas.
        // Crear el rol requerido hace explicita la fixtura y conserva la comprobacion real.
        dsl.execute(
                """
                INSERT INTO identidad.rol (id, codigo, nombre, ambito, es_sistema)
                VALUES (?, 'SUPER_ADMIN', 'Super administrador de prueba', 'GLOBAL', true)
                ON CONFLICT (codigo) DO NOTHING
                """,
                UUID.randomUUID());
        UUID rol = dsl.fetchSingle("SELECT id FROM identidad.rol WHERE codigo = 'SUPER_ADMIN'")
                .get(0, UUID.class);
        fixtura.asignarRol(usuario, rol);
        var datos = new Datos(dsl);
        var verificador = new VerificadorTotp(
                datos,
                new FactorTotpRepositorio(),
                new LlavesDeFactor("1:" + LLAVE, "1"),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
        var desafio = new DesafioPorTipo(
                new DesafioLocal(
                        correo,
                        new CodigosDeDesafioEnBase(
                                dsl, new SecretoDeInvitacion("pepper-de-prueba-de-al-menos-32-caracteres")),
                        Reloj.delSistema()),
                verificador);
        autenticar = new CU04Autenticar(
                datos,
                new UsuarioRepositorio(),
                new AccesoRepositorio(),
                new Argon2Hasheador("pimienta-de-prueba"),
                desafio,
                new CorreoDeAccesoRepositorio(proteccion),
                new Outbox("identidad"),
                Reloj.delSistema(),
                FactorPorCorreoDeOperador.APAGADO);
    }

    private ResultadoDeAutenticacion ingresar(String clave, String email, String totp) {
        var entrada = new EntradaAutenticacion(
                telefono,
                clave.toCharArray(),
                "triple-" + usuario,
                "WEB",
                "127.0.0.1",
                "prueba",
                UUID.randomUUID().toString(),
                Optional.ofNullable(totp),
                false,
                Duration.ofMinutes(15),
                Optional.ofNullable(email));
        return transaccion.execute(
                e -> autenticar.ejecutar(entrada, new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }

    private String codigoEnviado() {
        return correo.enviados.stream()
                .filter(e -> e.destino().equals(destino))
                .reduce((a, b) -> b)
                .orElseThrow()
                .codigo();
    }

    @Test
    void soloLosTresFactoresAbrenUnaSesion() {
        assertThat(ingresar("clave-correcta", null, null).codigo().orElseThrow().valor())
                .isEqualTo("AP-CU04-13");
        assertThat(sesionesDe(usuario)).isZero();
        String email = codigoEnviado();
        assertThat(ingresar("clave-correcta", email, null).exitoso()).isFalse();
        assertThat(sesionesDe(usuario)).isZero();
        String totp = CodigoTotp.de(SEMILLA, Instant.now());
        assertThat(ingresar("clave-correcta", email, totp).exitoso()).isTrue();
        assertThat(sesionesDe(usuario)).isEqualTo(1);
        assertThat(ingresar("clave-correcta", email, totp).exitoso()).isFalse();
        assertThat(sesionesDe(usuario)).isEqualTo(1);
    }

    @Test
    void unaClaveIncorrectaNoEnviaCorreo() {
        assertThat(ingresar("incorrecta", null, null).exitoso()).isFalse();
        assertThat(correo.enviados).noneMatch(e -> e.destino().equals(destino));
        assertThat(sesionesDe(usuario)).isZero();
    }

    @Test
    void totpSoloNoAbreSesionAunqueElDispositivoSeaConfiable() {
        fixtura.dispositivoConfiable(usuario, "triple-" + usuario);
        var respuesta = ingresar("clave-correcta", null, CodigoTotp.de(SEMILLA, Instant.now()));
        assertThat(respuesta.codigo().orElseThrow().valor()).isEqualTo("AP-CU04-13");
        assertThat(sesionesDe(usuario)).isZero();
    }

    @Test
    void cincoCodigosIncorrectosBloqueanAunqueLaClaveSeaCorrecta() {
        for (int i = 0; i < 5; i++) {
            ingresar("clave-correcta", null, null);
            String real = codigoEnviado();
            String incorrecto = "000000".equals(real) ? "111111" : "000000";
            assertThat(ingresar("clave-correcta", incorrecto, CodigoTotp.de(SEMILLA, Instant.now()))
                            .exitoso())
                    .isFalse();
        }
        assertThat(tieneBloqueoVigente(usuario)).isTrue();
        assertThat(sesionesDe(usuario)).isZero();
    }
}
