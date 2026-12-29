package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Quien, cuando y que: encender y apagar el pago automatico queda en la bitacora. Con el rol real de la base. */
class CU21PagoAutomaticoBitacoraTest extends BaseDeObligacionesDelParticipante {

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

    private PagoAutomaticoDeLaPersona preferencia(AuditoriaRepositorio auditoria) {
        return new PagoAutomaticoDeLaPersona(
                datosDelServicio,
                new PagoAutomaticoRepositorio(),
                pertenenciaDelServicio,
                conectado,
                new Outbox("aportes"),
                auditoria,
                Reloj.delSistema(),
                transaccionesDelServicio);
    }

    private List<String> rastro(UUID participante) {
        return dslFixtura
                .fetch(
                        """
                        SELECT actor_usuario_id || ' ' || (valor_anterior->>'activo') || '>' || (valor_nuevo->>'activo')
                               || ' ' || COALESCE(valor_nuevo->>'encendidoPor', '-')
                          FROM comun.bitacora_evento
                         WHERE entidad = 'preferencia_pago_automatico' AND entidad_id = ?
                           AND fecha_hora BETWEEN now() - interval '5 minutes' AND now() + interval '1 minute'
                         ORDER BY fecha_hora
                        """,
                        participante)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("cuadre · encender y apagar dejan quién, cuándo y qué; repetir lo mismo no agrega nada")
    void quienCuandoYQue() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        var preferencia = preferencia(new AuditoriaRepositorio());
        for (boolean activo : new boolean[] {false, true, true, false, false}) {
            preferencia.fijar(participante, activo, como(c.usuario()));
        }

        // La primera, apagar sin haberlo encendido nunca, no cambia nada.
        assertThat(rastro(participante))
                .containsExactly(c.usuario() + " false>true " + c.usuario(), c.usuario() + " true>false -");
    }

    @Test
    @DisplayName("cuadre · si la bitácora no se puede escribir, el cambio tampoco queda")
    void enLaMismaTransaccion() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        var sinBitacora = preferencia(new AuditoriaRepositorio() {
            @Override
            public UUID registrar(
                    DSLContext dsl,
                    String entidad,
                    UUID entidadId,
                    String accion,
                    UUID actorUsuarioId,
                    String actorRol,
                    UUID correlationId,
                    String valorAnteriorJson,
                    String valorNuevoJson,
                    String motivo,
                    OffsetDateTime ahora) {
                throw new IllegalStateException("sin bitacora");
            }
        });

        assertThatThrownBy(() -> sinBitacora.fijar(participante, true, como(c.usuario())))
                .hasMessageContaining("sin bitacora");

        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                        participante))
                .isZero();
        assertThat(rastro(participante)).isEmpty();
    }

    @Test
    @DisplayName(
            "concurrencia · la primera vez, encender y apagar a la vez: la bitácora cuenta todo lo que pasó y termina en lo guardado")
    void laPrimeraVezALaVez() {
        for (int vuelta = 0; vuelta < 15; vuelta++) {
            Caso c = caso();
            UUID participante = c.primera().participanteId();
            var preferencia = preferencia(new AuditoriaRepositorio());
            var listos = new CyclicBarrier(2);
            var pedidos = Stream.of(true, false)
                    .map(activo -> CompletableFuture.runAsync(() -> {
                        try {
                            listos.await();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                        preferencia.fijar(participante, activo, como(c.usuario()));
                    }))
                    .toList();
            pedidos.forEach(CompletableFuture::join);

            boolean quedo = preferencia.ver(participante, como(c.usuario())).orElseThrow();
            String encendio = c.usuario() + " false>true " + c.usuario();
            // Si apagar llego primero no cambio nada. Si llego despues, tiene que figurar.
            assertThat(rastro(participante))
                    .isEqualTo(quedo ? List.of(encendio) : List.of(encendio, c.usuario() + " true>false -"));
        }
    }
}
