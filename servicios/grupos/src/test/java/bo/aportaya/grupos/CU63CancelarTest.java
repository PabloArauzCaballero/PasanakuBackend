package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 195 · una votacion la cancela solo quien la propuso, y solo mientras nadie voto. Rol real del servicio. */
class CU63CancelarTest extends BaseDeCU63 {

    private static final BigDecimal QUORUM = new BigDecimal("0.600");

    private UUID abrir(UUID grupo) {
        return proponer(grupo, "DISOLUCION", QUORUM, Optional.empty());
    }

    private static ContextoSesion comoPersona(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    private int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    private UUID administradorDe(UUID grupo) {
        UUID participante = fixtura.participantesConCupo(grupo, 3).get(0);
        return transaccionDelDueno.execute(e -> dslFixtura
                .fetchOne(
                        "UPDATE grupos.participante SET es_organizador = true WHERE id = ? RETURNING usuario_id",
                        participante)
                .get(0, UUID.class));
    }

    /** Se espera por condicion: la otra transaccion ya esta parada en el candado de la fila. */
    private void esperarQueAlguienAguardeUnCandado() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") == 0) {
            assertThat(System.nanoTime()).as("nadie llego al candado").isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    private int votos(UUID acuerdo) {
        return contar("SELECT count(*)::int FROM grupos.voto_participante WHERE acuerdo_id = ?", acuerdo);
    }

    @Test
    @DisplayName("rechaza que quien administra el grupo cancele una ajena: recibe lo mismo que un extraño")
    void quienAdministraNoCancelaUnaAjena() {
        UUID grupo = fixtura.grupoConformado(3);
        UUID acuerdo = abrir(grupo);

        var administrador = comoPersona(administradorDe(grupo));
        var extrano = comoPersona(fixtura.usuario());
        for (var quien : new ContextoSesion[] {administrador, extrano}) {
            assertThatThrownBy(() -> transaccion.execute(e -> acordar.cancelar(acuerdo, quien)))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU63-01"))
                    .hasMessage("Ese acuerdo no existe.");
        }
        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("ABIERTO");
    }

    @Test
    @DisplayName("rechaza que quien la propuso la cancele con un voto puesto: sigue abierta y el voto queda")
    void conUnVotoYaNoSeCancela() {
        UUID grupo = fixtura.grupoConformado(3);
        UUID acuerdo = abrir(grupo);
        votar(acuerdo, fixtura.participantesConCupo(grupo, 3).get(0), "ABSTENCION");

        assertThatThrownBy(() -> transaccion.execute(e -> acordar.cancelar(acuerdo, contexto())))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU63-10"));

        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("ABIERTO");
        assertThat(votos(acuerdo)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: quien cancela espera al voto que se esta guardando, y entonces ya no puede")
    void elVotoQueSeEstaGuardandoCuenta() throws Exception {
        UUID grupo = fixtura.grupoConformado(3);
        UUID acuerdo = abrir(grupo);
        UUID votante = fixtura.participantesConCupo(grupo, 3).get(0);
        var votado = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);

        try (var hilos = Executors.newFixedThreadPool(2)) {
            var voto = hilos.submit(() -> transaccion.execute(e -> {
                acordar.votar(acuerdo, votante, "A_FAVOR", contexto());
                votado.countDown();
                esperar(confirmar);
                return null;
            }));
            esperar(votado);
            var cancelacion = hilos.submit(
                    () -> catchThrowable(() -> transaccion.execute(e -> acordar.cancelar(acuerdo, contexto()))));
            esperarQueAlguienAguardeUnCandado();
            confirmar.countDown();

            voto.get(20, TimeUnit.SECONDS);
            assertThat(codigo(cancelacion.get(20, TimeUnit.SECONDS))).isEqualTo("AP-CU63-10");
        }
        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("ABIERTO");
        assertThat(votos(acuerdo)).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: quien vota espera a la cancelacion que se esta guardando, y su voto se rechaza")
    void noSeVotaSobreUnaCancelada() throws Exception {
        UUID grupo = fixtura.grupoConformado(3);
        UUID acuerdo = abrir(grupo);
        UUID votante = fixtura.participantesConCupo(grupo, 3).get(0);
        var cancelado = new CountDownLatch(1);
        var confirmar = new CountDownLatch(1);

        try (var hilos = Executors.newFixedThreadPool(2)) {
            var cancelacion = hilos.submit(() -> transaccion.execute(e -> {
                acordar.cancelar(acuerdo, contexto());
                cancelado.countDown();
                esperar(confirmar);
                return null;
            }));
            esperar(cancelado);
            var voto = hilos.submit(() -> catchThrowable(() -> votar(acuerdo, votante, "A_FAVOR")));
            esperarQueAlguienAguardeUnCandado();
            confirmar.countDown();

            cancelacion.get(20, TimeUnit.SECONDS);
            assertThat(codigo(voto.get(20, TimeUnit.SECONDS))).isEqualTo("AP-CU63-04");
        }
        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("CANCELADO");
        assertThat(votos(acuerdo)).isZero();
    }

    private static void esperar(CountDownLatch senal) {
        try {
            assertThat(senal.await(20, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
