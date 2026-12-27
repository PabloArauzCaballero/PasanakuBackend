package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.aplicacion.InvitacionesDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-196 · Perder el telefono no puede ser un atajo para tomar una cuenta. */
class CU196RecuperacionTest extends BaseDeAccesoDeOperador {

    /** Un telefono propio por aprobador: al azar, a veces repetia el de otra prueba. */
    private static final AtomicInteger APROBADORES = new AtomicInteger(500);

    @Test
    @DisplayName(
            "Dado un operador con sesiones abiertas que perdió su teléfono · Cuando otra persona aprueba el cambio de autenticador · Entonces sus sesiones se cierran en ese momento y se avisa al dueño · Y el enlace no sale antes de la espera")
    void alAprobarSeCierranLasSesiones() {
        UUID usuario = operadorSinAutenticador("+59176196001");
        activar(usuario);
        fixtura.sesionAbierta(usuario);
        fixtura.sesionAbierta(usuario);
        UUID solicitud = pedir(usuario, "FACTOR");

        assertThatThrownByAprobar(solicitud, comoOperador(usuario));
        assertThat(sesionesVivasDe(usuario)).isEqualTo(2);
        assertThatThrownBy(() -> siembra.execute(
                        "UPDATE identidad.solicitud_recuperacion_acceso SET decidida_por = usuario_id WHERE id = ?",
                        solicitud))
                .as("R-SEG-16: la base tampoco deja que el titular decida su pedido")
                .hasMessageContaining("ck_recuperacion_no_autoaprobada");

        aprobar(solicitud);

        assertThat(sesionesVivasDe(usuario)).isZero();
        assertThat(dispositivosConfiablesDe(usuario)).isZero();
        assertThat(avisosDe(usuario, "RECUPERACION_SOLICITADA")).isEqualTo(1);
        assertThat(avisosDe(usuario, "RECUPERACION_APROBADA")).isEqualTo(1);
        correrElTrabajo();
        assertThat(correo.enlaces).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un pedido de cambio de autenticador que el dueño no hizo · Cuando el dueño entra con su autenticador · Entonces el pedido se cancela y su enlace deja de servir")
    void elDuenoLoCancelaEntrando() {
        UUID usuario = operadorSinAutenticador("+59176196002");
        var activado = activar(usuario);
        UUID solicitud = pedir(usuario, "FACTOR");
        aprobar(solicitud);
        cumplirEspera(solicitud);
        correrElTrabajo();
        String enlace = correo.ultimoToken();
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("EMITIDA");

        // Entrar con un codigo de respaldo no lo cancela: es lo que haria quien de verdad perdio el telefono.
        assertThat(ingresar(usuario, CLAVE, null, activado.respaldos().get(0)).sesionId())
                .isPresent();
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("EMITIDA");

        pasaElTiempo(usuario);
        assertThat(ingresar(usuario, CLAVE, null, totp(activado.semilla())).sesionId())
                .isPresent();
        assertThat(estadoDeLaSolicitud(solicitud)).isEqualTo("VENCIDA");
        assertThat(rechazoDe(() -> comoServicio(() -> invitaciones.iniciarFactor(enlace, origen()))))
                .isEqualTo("AP-CU09-04");
        assertThat(avisosDe(usuario, "RECUPERACION_CANCELADA")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado una recuperación de clave aprobada o reciente · Cuando se quiere aprobar además el cambio de autenticador · Entonces se rechaza hasta que pase el plazo, y al revés también")
    void claveYAutenticadorNoSeEncadenan() {
        UUID usuario = operadorSinAutenticador("+59176196003");
        activar(usuario);
        UUID clave = pedir(usuario, "CLAVE");
        UUID factor = pedir(usuario, "FACTOR");
        aprobar(clave);

        assertThat(rechazoDe(() -> aprobar(factor))).isEqualTo("AP-CU09-13");
        siembra.execute(
                "UPDATE identidad.solicitud_recuperacion_acceso SET estado = 'COMPLETADA', completada_en = now() - interval '71 hours' WHERE id = ?",
                clave);
        assertThat(rechazoDe(() -> aprobar(factor))).isEqualTo("AP-CU09-13");
        siembra.execute(
                "UPDATE identidad.solicitud_recuperacion_acceso SET completada_en = now() - interval '73 hours' WHERE id = ?",
                clave);
        aprobar(factor);
        assertThat(estadoDeLaSolicitud(factor)).isEqualTo("APROBADA");

        UUID otraClave = pedir(usuario, "CLAVE");
        assertThat(rechazoDe(() -> aprobar(otraClave))).isEqualTo("AP-CU09-13");
    }

    @Test
    @DisplayName(
            "Dado un operador que completó el cambio de autenticador aprobado por otra persona · Cuando quiere confirmar una acción sensible o cambiarlo otra vez antes de 24 horas · Entonces todavía no puede, ni con el código nuevo ni con uno de respaldo · Y no le quedan sesiones abiertas")
    void trasElCambioHayQueEsperar() {
        UUID usuario = operadorSinAutenticador("+59176196004");
        activar(usuario);
        UUID solicitud = pedir(usuario, "FACTOR");
        aprobar(solicitud);
        cumplirEspera(solicitud);
        correrElTrabajo();
        String enlace = correo.ultimoToken();
        fixtura.sesionAbierta(usuario);

        var inicio = comoServicio(() -> invitaciones.iniciarFactor(enlace, origen()));
        var hecho = comoServicio(() -> invitaciones.completar(
                new InvitacionesDeCuenta.Entrada(enlace, null, CLAVE, inicio.factorId(), totp(inicio.semillaBase32())),
                origen()));

        assertThat(hecho.exito()).isTrue();
        assertThat(sesionesVivasDe(usuario)).isZero();
        // Las dos clases de sesion de un operador. La de roles comerciales (OPERADOR) no ve las solicitudes con su
        // politica.
        for (String rolDeSesion : List.of("OPERADOR", "BACKOFFICE")) {
            assertThat(accionSensible(usuario, rolDeSesion)).as(rolDeSesion).isEqualTo("AP-CU04-11");
        }
        pasaElTiempo(usuario);
        assertThat(rechazoDe(
                        () -> comoServicio(() -> rotar.iniciar(totp(inicio.semillaBase32()), comoOperador(usuario)))))
                .isEqualTo("AP-CU04-11");
        assertThat(rechazoDe(() -> comoServicio(
                        () -> rotar.iniciar(hecho.codigosDeRespaldo().get(0), comoOperador(usuario)))))
                .isEqualTo("AP-CU04-11");

        siembra.execute(
                "UPDATE identidad.solicitud_recuperacion_acceso SET completada_en = now() - interval '25 hours' WHERE id = ?",
                solicitud);
        assertThat(accionSensible(usuario, "OPERADOR")).as("pasado el plazo").isEqualTo("SIN RECHAZO");
    }

    private String accionSensible(UUID usuario, String rolDeSesion) {
        var ctx = ContextoSesion.de(
                usuario, rolDeSesion, new Traza(UUID.randomUUID().toString()));
        var stepUp = new CU04StepUp(
                new Datos(dsl),
                new AccesoRepositorio(),
                desafio,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosDeStepUpRepositorio(),
                Reloj.delSistema(),
                PiezasDeOperador.correos());
        return rechazoDe(() -> comoServicio(() -> stepUp.abrir("ADMIN", ctx)));
    }

    private UUID pedir(UUID usuario, String alcance) {
        String destino = correoDe(usuario);
        comoServicio(() -> {
            recuperaciones.solicitar(destino, alcance, "Perdí mi teléfono", origen());
            return null;
        });
        return (UUID) siembra.fetchValue(
                "SELECT id FROM identidad.solicitud_recuperacion_acceso WHERE usuario_id = ? AND alcance = ? AND estado = 'PENDIENTE'",
                usuario,
                alcance);
    }

    private void aprobar(UUID solicitud) {
        UUID aprobador = operadorConClaveInutilizable("+59176196" + APROBADORES.incrementAndGet());
        comoServicio(() -> recuperaciones.aprobar(
                solicitud, "Verifiqué su identidad en persona", "evidencia", comoOperador(aprobador)));
    }

    private void cumplirEspera(UUID solicitud) {
        siembra.execute(
                "UPDATE identidad.solicitud_recuperacion_acceso SET enfriamiento_hasta = now() - interval '1 minute' WHERE id = ?",
                solicitud);
    }
}
