package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.Resultado;
import bo.aportaya.grupos.aplicacion.MarcarTurnoCobrado.TurnoEntregado;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El retiro decide con lo que esta pasando en el ciclo, y no con lo que se leyo antes (hallazgos de importes en #1048). */
class CU65RetiroContraElCicloTest extends BaseDeCicloCompleto {

    @Test
    @DisplayName(
            "Dado un período abierto cuyas cuotas aportes todavía no confirmó · Cuando alguien pide su retiro · Entonces espera con AP-CU65-05, y confirmadas las cuotas se resuelve")
    void conCuotasSinConfirmar() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        entregar(grupo, turnos.get(0), UUID.randomUUID());
        abrir(turnos.get(1));
        Turno ultimo = turnos.get(2);

        assertThatThrownBy(() -> pedirRetiroSinConfirmar(ultimo, "100.00"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU65-05"));
        // Confirmadas DESPUES de preguntarle a aportes cuanto debe: su respuesta no las incluye.
        confirmarCuotas(ultimo, OffsetDateTime.now().plusMinutes(1));
        assertThatThrownBy(() -> pedirRetiroSinConfirmar(ultimo, "100.00"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).contains("CU65-05"));

        assertThat(pedirRetiro(ultimo, "100.00").posicion().momentoDeLiquidacion())
                .isEqualTo(Momento.AL_CIERRE_DEL_CICLO);
    }

    @Test
    @DisplayName(
            "concurrencia: la entrega se confirma mientras pide el retiro; espera y se rechaza como quien ya cobró")
    void laEntregaEntraMientrasPideElRetiro() throws Exception {
        UUID grupo = iniciado();
        Turno primero = turnos(grupo).get(0);
        var tomado = new java.util.concurrent.CountDownLatch(1);
        var pedido = new java.util.concurrent.CountDownLatch(1);

        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var entrega = hilos.submit(() -> transaccion.execute(t -> {
                dsl.execute("SET LOCAL ROLE svc_grupos");
                var r = marcar.procesar(new TurnoEntregado(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        grupo,
                        primero.periodoId(),
                        primero.id(),
                        primero.participanteId(),
                        entregaDe(primero),

                        java.time.OffsetDateTime.now()));
                tomado.countDown();
                esperar(pedido);
                return r;
            }));
            esperar(tomado);
            var retiro = hilos.submit(() -> pedirRetiroSinConfirmar(primero, "100.00"));
            esperarQueHayaAlguienEsperando();
            pedido.countDown();

            assertThat(entrega.get(20, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(Resultado.APLICADO);
            assertThatThrownBy(() -> retiro.get(20, java.util.concurrent.TimeUnit.SECONDS))
                    .cause()
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().toString()).contains("CU65-02"));
        }
        assertThat(uno("SELECT estado FROM grupos.participante WHERE id = ?", primero.participanteId()))
                .isEqualTo("ACTIVO");
    }

    @Test
    @DisplayName(
            "Dado un turno cuyo dueño se retiró · Cuando otro servicio pregunta de quién es · Entonces grupos contesta que de nadie, y con dueño lo nombra")
    void elDuenoDelTurno() {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        assertThat(dueno(ultimo.id())).contains(Optional.of(ultimo.participanteId()));

        pedirRetiro(ultimo, "100.00");

        assertThat(dueno(ultimo.id())).contains(Optional.empty());
        assertThat(dueno(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado quien se retiró y terminó cobrando su turno · Cuando el grupo termina · Entonces no se le anuncia además la devolución")
    void quienCobroNoRecibeAdemasLaDevolucion() {
        UUID grupo = iniciado();
        List<Turno> turnos = turnos(grupo);
        Turno ultimo = turnos.get(2);
        SalidaRetiro salida = pedirRetiro(ultimo, "100.00");
        for (Turno t : turnos) {
            abrir(t);
            entregar(grupo, t, UUID.randomUUID());
        }

        assertThat(cerrar()).contains(grupo);
        comoServicio(() -> retirarse.liquidarAlCierre(100, sistema()));

        assertThat(liquidados(salida)).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia: con el cierre de un grupo a medio hacer, otro grupo en curso se puede escribir sin esperar")
    void elCierreNoFrenaALosDemas() throws Exception {
        UUID termina = iniciado();
        for (Turno t : turnos(termina)) {
            abrir(t);
            entregar(termina, t, UUID.randomUUID());
        }
        UUID enCurso = iniciado();

        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            assertThat(cierre.cerrarLosTerminados(new Traza(UUID.randomUUID().toString())))
                    .contains(termina);
            // El dueño de la base escribe por OTRA conexion mientras el cierre sigue abierto.
            return dslFixtura.connectionResult(otra -> {
                var ajena = org.jooq.impl.DSL.using(otra, org.jooq.SQLDialect.POSTGRES);
                ajena.execute("SET lock_timeout = '1500ms'");
                try {
                    return ajena.execute("UPDATE grupos.grupo SET dias_gracia = dias_gracia WHERE id = ?", enCurso);
                } finally {
                    ajena.execute("RESET lock_timeout");
                }
            });
        });

        assertThat(uno("SELECT estado FROM grupos.grupo WHERE id = ?", enCurso)).isEqualTo("CONFORMADO");
    }

    @Test
    @DisplayName(
            "concurrencia: cuatro pedidos de retiro a la vez dejan uno solo, y los demás reciben que ya no está activo")
    void cuatroPedidosALaVez() throws Exception {
        UUID grupo = iniciado();
        Turno ultimo = turnos(grupo).get(2);
        confirmarCuotas(ultimo, java.time.OffsetDateTime.now().minusMinutes(1));
        var salidas = new java.util.concurrent.ConcurrentLinkedQueue<String>();
        var juntos = new java.util.concurrent.CyclicBarrier(4);
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < 4; i++) {
                hilos.submit(() -> {
                    try {
                        juntos.await(20, java.util.concurrent.TimeUnit.SECONDS);
                        pedirRetiroSinConfirmar(ultimo, "100.00");
                        salidas.add("CREADO");
                    } catch (ErrorDeNegocio e) {
                        salidas.add(e.codigo().toString());
                    } catch (Exception e) {
                        salidas.add(e.getClass().getSimpleName());
                    }
                });
            }
        }
        assertThat(salidas).containsExactlyInAnyOrder("CREADO", "AP-CU65-01", "AP-CU65-01", "AP-CU65-01");
    }

    private Optional<Optional<UUID>> dueno(UUID turno) {
        var consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
        return comoServicio(() -> consultas.titularDelTurno(turno, sistema()));
    }

    private static void esperar(java.util.concurrent.CountDownLatch senal) {
        try {
            assertThat(senal.await(20, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException cortado) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(cortado);
        }
    }

    /** Espera por condicion: hasta que el retiro quede frenado en la fila del turno que la entrega tiene tomada. */
    private void esperarQueHayaAlguienEsperando() {
        long tope = System.nanoTime() + java.time.Duration.ofSeconds(20).toNanos();
        while (contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") == 0) {
            assertThat(System.nanoTime())
                    .as("el retiro no llego a esperar la fila")
                    .isLessThan(tope);
            java.util.concurrent.locks.LockSupport.parkNanos(20_000_000L);
        }
    }
}
