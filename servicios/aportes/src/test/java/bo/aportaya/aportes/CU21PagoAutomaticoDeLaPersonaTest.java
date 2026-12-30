package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.DatosAjenosNoDisponibles;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M4 · encender y apagar el pago automatico de la cuota, con el ROL REAL de la base ({@code svc_aportes}) y el DOBLE
 * declarado de {@code grupos} (regla 65): titular, ajeno (no escribe nada), y {@code grupos} que no contesta (falla cerrado).
 * Pendiente de verificar contra {@code grupos} real.
 */
class CU21PagoAutomaticoDeLaPersonaTest extends BaseDeObligacionesDelParticipante {

    private PagoAutomaticoDeLaPersona preferencia;

    @BeforeEach
    void armarPreferencia() {
        preferencia = preferencia(conectado);
    }

    private PagoAutomaticoDeLaPersona preferencia(DatosAjenosDelPagoAutomatico ajenos) {
        return preferencia(ajenos, new AuditoriaRepositorio());
    }

    private PagoAutomaticoDeLaPersona preferencia(DatosAjenosDelPagoAutomatico ajenos, AuditoriaRepositorio auditoria) {
        return new PagoAutomaticoDeLaPersona(
                datosDelServicio,
                new PagoAutomaticoRepositorio(),
                pertenenciaDelServicio,
                ajenos,
                new bo.aportaya.plataforma.mensajeria.Outbox("aportes"),
                auditoria,
                Reloj.delSistema(),
                transaccionesDelServicio);
    }

    /** Doble de grupos: la duena de la participacion ya firmo. */
    private final DatosAjenosDelPagoAutomatico conectado = new DatosAjenosDelPagoAutomatico() {
        @Override
        public boolean conectado() {
            return true;
        }

        @Override
        public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
            return Optional.of(new Titular(grupos.duenoDe.get(participanteId), true, Optional.empty()));
        }
    };

    private int filas(UUID participante) {
        return contar(
                "SELECT count(*)::int FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                participante);
    }

    @Test
    @DisplayName("cuadre · correcto · sin tocarla esta apagada; la titular la enciende, la lee y la apaga")
    void titularEnciendeYApaga() {
        Caso c = caso();

        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(false);
        assertThat(preferencia.fijar(c.primera().participanteId(), true, como(c.usuario())))
                .contains(true);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
        assertThat(preferencia.fijar(c.primera().participanteId(), false, como(c.usuario())))
                .contains(false);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(false);
    }

    @Test
    @DisplayName("reintento · limite · repetir el mismo valor es idempotente: una sola fila por participante")
    void idempotente() {
        Caso c = caso();

        preferencia.fijar(c.primera().participanteId(), true, como(c.usuario()));
        preferencia.fijar(c.primera().participanteId(), true, como(c.usuario()));

        assertThat(filas(c.primera().participanteId())).isEqualTo(1);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
    }

    @Test
    @DisplayName("rechaza encender la participacion de otra persona: vacio (404 en la web) y NO escribe ninguna fila")
    void noEnciendeLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(preferencia.fijar(c.primera().participanteId(), true, como(otraPersona)))
                .isEqualTo(Optional.empty());
        assertThat(preferencia.ver(c.primera().participanteId(), como(otraPersona)))
                .isEmpty();
        assertThat(filas(c.primera().participanteId())).isZero();
    }

    @Test
    @DisplayName("rechaza una participacion inexistente con la misma respuesta que una ajena: vacio, sin escribir")
    void inexistente() {
        Caso c = caso();
        UUID fantasma = UUID.randomUUID();

        assertThat(preferencia.fijar(fantasma, true, como(c.usuario()))).isEmpty();
        assertThat(filas(fantasma)).isZero();
    }

    @Test
    @DisplayName("rechaza afirmar la pertenencia si grupos no contesta (AP-CU21-07): falla cerrado, no escribe")
    void gruposCaido() {
        Caso c = caso();
        grupos.caido = true;

        assertThatThrownBy(() -> preferencia.fijar(c.primera().participanteId(), true, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThat(filas(c.primera().participanteId())).isZero();
    }

    @Test
    @DisplayName("rechaza encenderlo mientras no este conectado (AP-CU21-16), sin escribir; apagarlo se puede siempre")
    void sinConectarNoSeEnciende() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        preferencia.fijar(participante, true, como(c.usuario()));
        var hoy = preferencia(new DatosAjenosNoDisponibles());

        assertThat(hoy.disponible()).isFalse();
        assertThat(hoy.fijar(participante, false, como(c.usuario()))).contains(false);
        assertThatThrownBy(() -> hoy.fijar(participante, true, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no se cobra sola")
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-16"));
        assertThat(hoy.ver(participante, como(c.usuario()))).contains(false);

        // La ajena sale igual que siempre: el rechazo no confirma que la participacion existe.
        assertThat(hoy.fijar(participante, true, como(fixtura.usuario()))).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza heredarlo: si la participacion cambia de manos, la persona nueva lo ve apagado hasta que lo enciende ella")
    void noSeHereda() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        preferencia.fijar(participante, true, como(c.usuario()));
        UUID nueva = fixtura.usuario();
        grupos.duenoDe.put(participante, nueva);

        assertThat(preferencia.ver(participante, como(nueva))).contains(false);
        assertThat(preferencia.fijar(participante, true, como(nueva))).contains(true);
        assertThat(preferencia.ver(participante, como(nueva))).contains(true);
        assertThat(encendidoPor(participante)).isEqualTo(nueva);
        preferencia.fijar(participante, false, como(nueva));
        assertThat(encendidoPor(participante)).as("apagado, no queda nadie").isNull();
    }

    @Test
    @DisplayName(
            "cuadre · cada cambio se avisa una vez a quien lo hizo; repetir lo mismo, apagarlo sin tenerlo o un intento ajeno, no")
    void avisaCadaCambio() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        preferencia.fijar(participante, false, como(c.usuario()));
        preferencia.fijar(participante, true, como(fixtura.usuario()));
        assertThat(avisos(participante)).isEmpty();

        preferencia.fijar(participante, true, como(c.usuario()));
        preferencia.fijar(participante, true, como(c.usuario()));
        preferencia.fijar(participante, false, como(c.usuario()));
        preferencia.fijar(participante, false, como(c.usuario()));
        preferencia.fijar(participante, true, como(c.usuario()));
        assertThat(avisos(participante))
                .containsExactly(c.usuario() + "/true", c.usuario() + "/false", c.usuario() + "/true");

        // Cambia de manos: a la persona nueva ya le figuraba apagado, asi que apagarlo no es noticia y encenderlo si.
        UUID nueva = fixtura.usuario();
        grupos.duenoDe.put(participante, nueva);
        preferencia.fijar(participante, false, como(nueva));
        assertThat(avisos(participante)).hasSize(3);
        assertThat(encendidoPor(participante)).isNull();
        preferencia.fijar(participante, true, como(nueva));
        assertThat(avisos(participante)).hasSize(4).last().isEqualTo(nueva + "/true");
    }

    @Test
    @DisplayName("concurrencia · dos toques a la vez para encenderlo: un solo cambio y un solo aviso")
    void dosToquesALaVez() throws Exception {
        for (int ronda = 0; ronda < 10; ronda++) {
            Caso c = caso();
            UUID participante = c.primera().participanteId();
            var juntos = new java.util.concurrent.CyclicBarrier(2);
            try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                java.util.concurrent.Callable<Optional<Boolean>> toque = () -> {
                    juntos.await();
                    return preferencia.fijar(participante, true, como(c.usuario()));
                };
                for (var r : hilos.invokeAll(java.util.List.of(toque, toque))) {
                    assertThat(r.get()).contains(true);
                }
            }
            assertThat(avisos(participante)).containsExactly(c.usuario() + "/true");
            assertThat(filas(participante)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("cuadre · pacto: el aviso trae exactamente los campos que lee notificaciones")
    void pactoDelAviso() throws Exception {
        Caso c = caso();
        preferencia.fijar(c.primera().participanteId(), true, como(c.usuario()));

        var raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pacto = json.readTree(raiz.resolve("contratos/pactos/aportes-notificaciones-pago-automatico-cambiado.json")
                .toFile());
        var fila = dslFixtura.fetchSingle(
                "SELECT agregado, payload::text AS cuerpo FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                pacto.path("tipo").asText(),
                c.primera().participanteId());
        var esperado = (com.fasterxml.jackson.databind.node.ObjectNode) pacto.path("ejemplo");
        esperado.put("participanteId", c.primera().participanteId().toString())
                .put("usuarioId", c.usuario().toString());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.path("agregado").asText());
        assertThat(json.readTree(fila.get("cuerpo", String.class))).isEqualTo(esperado);
    }

    private java.util.List<String> avisos(UUID participante) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload->>'usuarioId') || '/' || (payload->>'activo') FROM aportes.evento_dominio
                         WHERE tipo = 'aportes.pago_automatico_cambiado' AND agregado_id = ? ORDER BY ocurrido_en
                        """,
                        participante)
                .getValues(0, String.class);
    }

    private UUID encendidoPor(UUID participante) {
        return dslFixtura
                .fetchOne(
                        "SELECT encendido_por FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                        participante)
                .get(0, UUID.class);
    }
}
