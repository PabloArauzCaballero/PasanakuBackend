package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M16 · el estado de seguridad del step-up vive en la base, no en la memoria de una replica: con DOS instancias de
 * identidad contra la MISMA base (PostgreSQL real), el desafio que abre una lo verifica la otra y el titular recibe el codigo
 * por el canal; un solo uso, acierte o no; vencido no sirve. El armado esta en {@link BaseDeReplicasDeIdentidad}.
 */
class CU04DesafiosEntreReplicasTest extends BaseDeReplicasDeIdentidad {

    @Test
    @DisplayName(
            "Dado un step-up emitido por una replica · Cuando el codigo se verifica en otra · Entonces se acepta, y el titular recibio el codigo por el canal")
    void abreUnaVerificaOtra() {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());

        // A abre el desafio: abrir resuelve el factor y entrega el codigo por el canal (igual que el login por correo).
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        assertThat(a.correo().enviados).hasSize(1);
        assertThat(a.correo().ultimo().destino()).isEqualTo(DESTINO);
        String codigo = a.correo().ultimo().codigo();

        // B no sabe nada de A: todo el estado esta en la base.
        var evidencia = verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(usuario));

        assertThat(evidencia.jwt()).isNotBlank();
        System.out.println("M16 | desafio " + desafio.id() + " abierto en A y verificado en B: evidencia emitida, jti "
                + evidencia.jti());
    }

    @Test
    @DisplayName(
            "rechaza: un desafio ya presentado no se reutiliza, con un codigo malo o con el bueno (un solo uso, acierte o no)")
    void unSoloUsoAcierteONo() {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();
        String malo = codigo.equals("000000") ? "000001" : "000000";

        // El primer intento es malo y consume el desafio (el rechazo no deshace el consumo: noRollbackFor).
        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), malo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class);
        // Reintentar con el codigo CORRECTO sobre el mismo desafio, en cualquier replica, ya no sirve.
        assertThatThrownBy(() -> verificarComoEnProduccion(a.stepUp(), desafio.id(), codigo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-08");
    }

    @Test
    @DisplayName(
            "rechaza: un codigo malo no deshace el consumo del desafio (verificar declara noRollbackFor ErrorDeNegocio)")
    void verificarNoDeshaceElConsumo() throws Exception {
        var tx = CU04StepUp.class
                .getMethod("verificar", UUID.class, String.class, ContextoSesion.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(tx.noRollbackFor()).contains(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rechaza: el desafio de otra persona no lo consume una intrusa ni se lo quema a su dueno")
    void soloLoConsumeSuDueno() {
        UUID duena = persona();
        UUID intrusa = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(duena));
        });
        String codigo = a.correo().ultimo().codigo();

        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(intrusa)))
                .isInstanceOf(ErrorDeNegocio.class);

        var evidencia = verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(duena));
        assertThat(evidencia.jwt()).isNotBlank();
    }

    @Test
    @DisplayName("rechaza: un desafio vencido (cinco minutos) no se verifica en otra replica")
    void vencidoNoSirve() {
        UUID usuario = persona();
        Instant inicio = Instant.now();
        var a = replica(Reloj.fijo(inicio));
        var b = replica(Reloj.fijo(inicio.plus(Duration.ofMinutes(6))));
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();

        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-08");
    }

    @Test
    @DisplayName(
            "concurrencia: dos presentaciones simultaneas del mismo desafio en dos replicas, gana una sola (el UPDATE condicional de la base decide)")
    void gananteUnico() throws Exception {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();
        var salida = Executors.newFixedThreadPool(2);
        var largada = new CountDownLatch(1);
        try {
            Callable<Boolean> deA = presentar(a, desafio.id(), codigo, usuario, largada);
            Callable<Boolean> deB = presentar(b, desafio.id(), codigo, usuario, largada);
            var fa = salida.submit(deA);
            var fb = salida.submit(deB);
            largada.countDown();
            int aceptadas = (fa.get() ? 1 : 0) + (fb.get() ? 1 : 0);
            assertThat(aceptadas).isEqualTo(1);
        } finally {
            salida.shutdownNow();
        }
    }

    private static Callable<Boolean> presentar(
            Replica replica, UUID desafioId, String codigo, UUID usuario, CountDownLatch largada) {
        return () -> {
            largada.await();
            try {
                verificarComoEnProduccion(replica.stepUp(), desafioId, codigo, como(usuario));
                return true;
            } catch (ErrorDeNegocio rechazado) {
                return false;
            }
        };
    }
}
