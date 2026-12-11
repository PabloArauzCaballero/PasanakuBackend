package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04Autenticar;
import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.EntradaAutenticacion;
import bo.aportaya.identidad.dominio.FactorPorCorreoDeOperador;
import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D39 (supuesto a confirmar con Pablo) · el codigo por correo para el OPERADOR, solo en TEST, en tres niveles
 * (regla 65) contra PostgreSQL real; el envio va a un DOBLE ({@link CorreoEnMemoria}). Datos sinteticos.
 */
class CU04FactorPorCorreoDeOperadorTest extends BaseDeCU04 {

    private CU04Autenticar encendido;
    private CU04StepUp stepUpEncendido;
    private CU04StepUp stepUpApagado;

    @BeforeEach
    void armarEncendido() {
        var datos = new Datos(dsl);
        var desafio = new DesafioLocal(
                correo,
                new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion("pepper-de-prueba-de-al-menos-32-caracteres")),
                Reloj.delSistema());
        var correos = new CorreoDeAccesoRepositorio(proteccion);
        encendido = new CU04Autenticar(
                datos,
                new UsuarioRepositorio(),
                new AccesoRepositorio(),
                new Argon2Hasheador("pimienta-de-prueba"),
                desafio,
                correos,
                new Outbox("identidad"),
                Reloj.delSistema(),
                new FactorPorCorreoDeOperador(true));
        stepUpEncendido = stepUp(datos, desafio, correos, new FactorPorCorreoDeOperador(true));
        stepUpApagado = stepUp(datos, desafio, correos, FactorPorCorreoDeOperador.APAGADO);
    }

    private static CU04StepUp stepUp(
            Datos datos,
            DesafioLocal desafio,
            CorreoDeAccesoRepositorio correos,
            FactorPorCorreoDeOperador interruptor) {
        return new CU04StepUp(
                datos,
                new AccesoRepositorio(),
                desafio,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosDeStepUpRepositorio(),
                Reloj.delSistema(),
                correos,
                interruptor);
    }

    // ---- CORRECTO ----

    @Test
    @DisplayName(
            "Dado el interruptor ENCENDIDO y un operador con correo verificado y sin TOTP · Cuando ingresa · Entonces recibe AP-CU04-10, le llega el codigo por correo y con ese codigo abre sesion")
    void operadorSinTotpEntraConElCodigoDelCorreo() {
        Operador op = operadorConCorreo();

        ResultadoDeAutenticacion pedido = ingresar(encendido, op, Optional.empty());

        assertThat(pedido.codigo()).map(c -> c.valor()).contains("AP-CU04-10");
        List<CorreoEnMemoria.Enviado> enviados = enviadosA(op.correo());
        assertThat(enviados).hasSize(1);
        ResultadoDeAutenticacion conCodigo =
                ingresar(encendido, op, Optional.of(enviados.get(0).codigo()));
        assertThat(conCodigo.exitoso()).as("rechazo: %s", conCodigo.codigo()).isTrue();
        assertThat(conCodigo.esOperador()).isTrue();
        assertThat(sesionesDe(op.id())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el interruptor ENCENDIDO y un operador con correo verificado y sin TOTP · Cuando abre un step-up de operador (ADMIN) · Entonces el desafio es CORREO, le llega el codigo y la evidencia se emite")
    void stepUpDeOperadorPorCorreo() {
        Operador op = operadorConCorreo();
        ContextoSesion ctx = ContextoSesion.de(
                op.id(), "ADMIN_PLATAFORMA", new Traza(UUID.randomUUID().toString()));

        CU04StepUp.Desafio abierto = transaccion.execute(e -> stepUpEncendido.abrir("ADMIN", ctx));

        assertThat(abierto.tipoDeFactor()).isEqualTo("CORREO");
        String codigo = enviadosA(op.correo()).get(0).codigo();
        var evidencia = transaccion.execute(e -> stepUpEncendido.verificar(abierto.id(), codigo, ctx));
        assertThat(evidencia.jwt()).isNotBlank();
    }

    // ---- LIMITE ----

    @Test
    @DisplayName(
            "Dado el interruptor ENCENDIDO y un operador que YA tiene TOTP · Cuando ingresa · Entonces sigue el TOTP (AP-CU04-03) y no se manda ningun correo")
    void conTotpSigueElTotp() {
        Operador op = operadorConCorreo();
        fixtura.factor(op.id(), "TOTP", true, true);

        ResultadoDeAutenticacion pedido = ingresar(encendido, op, Optional.empty());

        assertThat(pedido.requiereFactorAdicional()).isTrue();
        assertThat(pedido.codigo()).map(c -> c.valor()).isNotEqualTo(Optional.of("AP-CU04-10"));
        assertThat(enviadosA(op.correo())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado el interruptor ENCENDIDO y un operador SIN correo verificado ni TOTP · Cuando ingresa · Entonces AP-CU04-06 y no se manda correo")
    void sinCorreoVerificadoSigueRechazado() {
        String telefono = telefono();
        UUID id = participanteConCredencial(telefono);
        fixtura.asignarRol(id, fixtura.rolGlobal("OPX" + telefono.substring(8)));
        Operador op = new Operador(id, telefono, "sin-verificar@example.com");

        ResultadoDeAutenticacion resultado = ingresar(encendido, op, Optional.empty());

        assertThat(resultado.codigo()).map(c -> c.valor()).contains("AP-CU04-06");
        assertThat(enviadosA(op.correo())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un PARTICIPANTE con correo verificado y el interruptor encendido · Cuando ingresa · Entonces nada cambia para el: AP-CU04-10")
    void elParticipanteNoCambia() {
        String telefono = telefono();
        String destino = "part-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        UUID id = participanteConCredencial(telefono);
        fixtura.correoConfirmadoEnAlta(id, destino, proteccion.huellaDestino(destino));

        ResultadoDeAutenticacion pedido = ingresar(encendido, new Operador(id, telefono, destino), Optional.empty());

        assertThat(pedido.codigo()).map(c -> c.valor()).contains("AP-CU04-10");
    }

    // ---- INVALIDO ----

    @Test
    @DisplayName(
            "Dado el interruptor APAGADO (como en produccion) y un operador con correo verificado y sin TOTP · Cuando ingresa · Entonces AP-CU04-06 y no se manda correo, igual que hoy")
    void apagadoIgualQueHoy() {
        Operador op = operadorConCorreo();

        ResultadoDeAutenticacion resultado = ingresar(cu04, op, Optional.empty());

        assertThat(resultado.codigo()).map(c -> c.valor()).contains("AP-CU04-06");
        assertThat(enviadosA(op.correo())).isEmpty();
        assertThat(sesionesDe(op.id())).isZero();
    }

    @Test
    @DisplayName(
            "Dado el interruptor APAGADO · Cuando un operador sin TOTP abre un step-up · Entonces AP-CU04-06 (tenes que enrolar tu segundo factor)")
    void stepUpApagadoSigueSinFactor() {
        Operador op = operadorConCorreo();
        ContextoSesion ctx = ContextoSesion.de(
                op.id(), "ADMIN_PLATAFORMA", new Traza(UUID.randomUUID().toString()));

        assertThatThrownBy(() -> transaccion.execute(e -> stepUpApagado.abrir("ADMIN", ctx)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("enrolar");
    }

    @Test
    @DisplayName(
            "Dado el interruptor ENCENDIDO y el codigo del correo · Cuando el operador escribe otro codigo · Entonces AP-CU04-04 y no abre sesion")
    void codigoEquivocadoNoEntra() {
        Operador op = operadorConCorreo();
        ingresar(encendido, op, Optional.empty());
        String enviado = enviadosA(op.correo()).get(0).codigo();
        String otro = enviado.equals("123456") ? "654321" : "123456";

        ResultadoDeAutenticacion resultado = ingresar(encendido, op, Optional.of(otro));

        assertThat(resultado.exitoso()).isFalse();
        assertThat(resultado.codigo()).map(c -> c.valor()).contains("AP-CU04-04");
        assertThat(sesionesDe(op.id())).isZero();
    }

    @Test
    @DisplayName(
            "Dado el interruptor por omision · Cuando se pregunta si un operador admite el factor CORREO · Entonces solo lo admite si esta ENCENDIDO y nunca admite SMS")
    void porOmisionApagado() {
        var operador = new bo.aportaya.identidad.dominio.PerfilDeAcceso(List.of("GLOBAL"));
        assertThat(FactorPorCorreoDeOperador.APAGADO.encendido()).isFalse();
        assertThat(bo.aportaya.identidad.dominio.FactorAdmisible.para(operador, "CORREO"))
                .isFalse();
        assertThat(bo.aportaya.identidad.dominio.FactorAdmisible.para(
                        operador, "CORREO", FactorPorCorreoDeOperador.APAGADO))
                .isFalse();
        assertThat(bo.aportaya.identidad.dominio.FactorAdmisible.para(
                        operador, "CORREO", new FactorPorCorreoDeOperador(true)))
                .isTrue();
        assertThat(bo.aportaya.identidad.dominio.FactorAdmisible.para(
                        operador, "SMS", new FactorPorCorreoDeOperador(true)))
                .isFalse();
    }

    @Test
    @DisplayName(
            "Dado un operador con correo verificado y sin TOTP · Cuando se intenta abrir su sesion SIN la declaracion de TEST (produccion) · Entonces la BASE la rechaza con R-SEG-10")
    void labaseRechazaSinLaDeclaracion() {
        Operador op = operadorConCorreo();
        ingresar(encendido, op, Optional.empty());
        ingresar(encendido, op, Optional.of(enviadosA(op.correo()).get(0).codigo()));
        assertThat(sesionesDe(op.id())).isEqualTo(1);

        String rechazo;
        try {
            transaccion.execute(estado -> {
                dsl.execute(
                        """
                        INSERT INTO identidad.sesion (usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en,
                                                      expira_en, ip_origen)
                        SELECT usuario_id, dispositivo_id, now(), now(), now() + interval '1 hour', '127.0.0.1'::inet
                          FROM identidad.sesion WHERE usuario_id = ?
                        """,
                        op.id());
                estado.setRollbackOnly();
                return null;
            });
            rechazo = "";
        } catch (RuntimeException e) {
            Throwable raiz = e;
            while (raiz.getCause() != null && raiz.getCause() != raiz) {
                raiz = raiz.getCause();
            }
            rechazo = String.valueOf(raiz.getMessage());
        }

        assertThat(rechazo).contains("R-SEG-10");
    }

    // ---- apoyo ----

    private record Operador(UUID id, String telefono, String correo) {}

    private Operador operadorConCorreo() {
        String telefono = telefono();
        String destino = "op-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        UUID id = participanteConCredencial(telefono);
        fixtura.asignarRol(id, fixtura.rolGlobal("OPD" + telefono.substring(8)));
        fixtura.correoConfirmadoEnAlta(id, destino, proteccion.huellaDestino(destino));
        return new Operador(id, telefono, destino);
    }

    private static List<CorreoEnMemoria.Enviado> enviadosA(String destino) {
        return correo.enviados.stream().filter(e -> e.destino().equals(destino)).toList();
    }

    private static String telefono() {
        return "+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999);
    }

    private ResultadoDeAutenticacion ingresar(CU04Autenticar caso, Operador op, Optional<String> codigo) {
        var entrada = new EntradaAutenticacion(
                op.telefono(),
                "clave-correcta".toCharArray(),
                "huella-nueva",
                "WEB",
                "127.0.0.1",
                "prueba",
                UUID.randomUUID().toString(),
                codigo,
                true,
                Duration.ofHours(12));
        return transaccion.execute(e -> caso.ejecutar(entrada, new PoliticaDeIntentos(5, Duration.ofMinutes(30))));
    }
}
