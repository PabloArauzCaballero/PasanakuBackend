package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.GrupoTerminado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.Retirado;
import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre.TurnoCobrado;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * La invariante del cierre (CU-215) con historias al azar: de tres a cinco personas, hasta dos que se van, y al final —en
 * cualquier orden, y tambien a la vez— el asiento de la ultima entrega, el aviso (y su repetido, y otro con otro id), cuotas que se
 * debitan tarde, reembolsos y reversos de quien se fue. Un hecho rechazado se reintenta, como lo hace Kafka.
 *
 * <p>Quien se va puede ser la misma persona que otra participacion del grupo: se fue y volvio.
 *
 * <p>Pase lo que pase: quien se fue queda como empezo, cada bolsa sale completa, el grupo queda en cero y nada espera. Con que una
 * sola persona recibiera de mas, a otra o al grupo le faltaria.
 */
class CU215InvarianteDelCierreTest extends BaseDeReparto {

    private static final int HISTORIAS = 25;

    @ParameterizedTest(name = "{index}")
    @ValueSource(booleans = {false, true})
    @DisplayName(
            "cuadre: con pagos, débitos tardíos, retiros, reembolsos, reversos y cierre en cualquier orden, nadie recibe de más y el grupo queda en cero")
    void cualquierHistoria(boolean aLaVez) throws Exception {
        for (int semilla = 1; semilla <= HISTORIAS; semilla++) {
            new Historia(semilla, aLaVez).correr();
        }
    }

    private final class Historia {
        final String nombre;
        final boolean aLaVez;
        final SplittableRandom azar;
        final List<Aporte> gente = new ArrayList<>();
        final List<BigDecimal> alEmpezar = new ArrayList<>();
        final List<Integer> pagoHasta = new ArrayList<>();
        final List<Runnable> alFinal = new ArrayList<>();
        final List<TurnoCobrado> turnos = new ArrayList<>();
        final List<BigDecimal> entregado = new ArrayList<>();

        Historia(int semilla, boolean aLaVez) {
            this.nombre = "semilla " + semilla + (aLaVez ? " a la vez" : "");
            this.aLaVez = aLaVez;
            this.azar = new SplittableRandom(semilla * 31L + (aLaVez ? 7 : 0));
        }

        void correr() throws Exception {
            armar();
            Collections.shuffle(alFinal, azar);
            var pendientes = new ArrayList<>(alFinal);
            for (int vuelta = 0; vuelta < 8 && !pendientes.isEmpty(); vuelta++) {
                pendientes = new ArrayList<>(intentar(pendientes));
                revisar();
            }
            assertThat(pendientes)
                    .as(nombre + ": algo no se pudo aplicar nunca")
                    .isEmpty();
            revisar();
            revisar();
            comprobar();
        }

        private void armar() {
            int n = 3 + azar.nextInt(3);
            var primera = aporte("5000.00");
            gente.add(primera);
            while (gente.size() < n) {
                gente.add(companeroCon(primera, "5000.00"));
            }
            gente.forEach(p -> alEmpezar.add(saldoDelLibro(p.billetera())));
            // Se va gente que cobra despues del turno 2: hasta que cuota pago cada una.
            int seVan = azar.nextInt(Math.min(2, n - 2) + 1);
            // A veces quien se va habia vuelto al grupo, o vuelve: es la misma persona que otra participacion, que
            // cobra o que
            // tambien se fue.
            for (int i = n - seVan; i < n; i++) {
                if (azar.nextInt(2) == 0) {
                    int otra = azar.nextInt(i);
                    gente.set(i, gente.get(otra).deVuelta());
                    alEmpezar.set(i, alEmpezar.get(otra));
                }
            }
            for (int i = 0; i < n; i++) {
                boolean seVa = i >= n - seVan;
                pagoHasta.add(seVa ? azar.nextInt(i) + 1 : n);
            }
            UUID grupo = primera.grupo();
            var suyos = new ArrayList<AporteCobrado>();
            for (int periodo = 1; periodo <= n; periodo++) {
                BigDecimal entro = BigDecimal.ZERO;
                for (int i = 0; i < n; i++) {
                    if (periodo > pagoHasta.get(i)) {
                        continue;
                    }
                    var pago = cobrado(gente.get(i), "100.00");
                    if (seFue(i)) {
                        suyos.add(pago);
                        if (periodo == pagoHasta.get(i) && azar.nextInt(3) == 0) {
                            alFinal.add(() -> procesar(pago)); // la mando a pagar, se fue, y se debita al final
                            continue;
                        }
                    }
                    procesar(pago);
                    entro = entro.add(new BigDecimal("100.00"));
                }
                int cobra = periodo - 1;
                if (!seFue(cobra)) {
                    var turno = new TurnoCobrado(
                            periodo,
                            UUID.randomUUID(),
                            gente.get(cobra).participante(),
                            gente.get(cobra).usuario());
                    turnos.add(turno);
                    entregado.add(entro);
                    var evento = entrega(turno.entregaId(), grupo, entro.toPlainString(), "0.00");
                    if (periodo >= n - 1 && azar.nextBoolean()) {
                        alFinal.add(() -> entregar(evento));
                    } else {
                        entregar(evento);
                    }
                }
            }
            for (var pago : suyos) {
                // Cada via por su cuenta: la misma cuota puede caer en varias, y en cualquier orden.
                if (azar.nextInt(3) == 0) {
                    var parcial = reembolso(pago, (10 + azar.nextInt(90)) + ".00");
                    alFinal.add(() -> conRolReal(() -> reembolsos.procesar(parcial)));
                    alFinal.add(() -> conRolReal(() -> reembolsos.procesar(parcial)));
                    if (azar.nextBoolean()) {
                        alFinal.add(() -> reversar("reembolso-ejecutado:" + parcial.reembolsoId()));
                    }
                }
                if (azar.nextInt(3) == 0) {
                    alFinal.add(() -> conRolReal(() -> reembolsos.procesar(reembolso(pago, "100.00"))));
                    alFinal.add(() -> conRolReal(() -> reembolsos.procesar(reembolso(pago, "100.00"))));
                }
                if (azar.nextInt(3) == 0) {
                    alFinal.add(() -> reversar("aporte-cobrado:" + pago.pagoId()));
                }
            }
            var aviso = avisar(grupo, n);
            alFinal.add(() -> repartir(aviso));
            alFinal.add(() -> repartir(aviso));
            var otroId = new GrupoTerminado(
                    UUID.randomUUID(),
                    aviso.correlationId(),
                    grupo,
                    aviso.bolsa(),
                    aviso.turnos(),
                    aviso.retirados(),
                    List.of());
            alFinal.add(() -> repartir(otroId));
        }

        private boolean seFue(int i) {
            return pagoHasta.get(i) < gente.size();
        }

        private GrupoTerminado avisar(UUID grupo, int n) {
            var retirados = new ArrayList<Retirado>();
            for (int i = 0; i < n; i++) {
                if (seFue(i)) {
                    // El tope no alcanza a proposito: manda la deuda, que es cero.
                    retirados.add(new Retirado(
                            UUID.randomUUID(),
                            gente.get(i).participante(),
                            gente.get(i).usuario(),
                            bs("0.00"),
                            Optional.of(bs("0.00"))));
                }
            }
            return new GrupoTerminado(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    grupo,
                    bs(n + "00.00"),
                    List.copyOf(turnos),
                    retirados,
                    List.of());
        }

        /** El operador reversa la cuota, o su reembolso. Si ya se devolvio, o todavia no se debito, no hay nada que reversar. */
        private void reversar(String clave) {
            var transaccion = (UUID) dslFixtura.fetchValue(
                    "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave);
            if (transaccion == null) {
                return;
            }
            try {
                var solicitud = conRolReal(() -> reversoCU.solicitar(
                                new EntradaReverso(
                                        UUID.randomUUID().toString(),
                                        transaccion,
                                        "ERROR_OPERATIVO",
                                        "se cobro por error a quien no correspondia"),
                                reversoCU.porComprobar(transaccion, operadorDe(fixtura.usuario())),
                                operadorDe(fixtura.usuario())))
                        .solicitudId();
                conRolReal(() -> reversoCU.autorizar(
                        solicitud,
                        reversoCU.porComprobar(
                                reversoCU
                                        .verSolicitud(solicitud, operadorDe(fixtura.usuario()))
                                        .transaccionOriginalId(),
                                operadorDe(fixtura.usuario())),
                        operadorDe(fixtura.usuario())));
            } catch (bo.aportaya.plataforma.dominio.ErrorDeNegocio rechazado) {
                assertThat(rechazado.codigo().toString()).isEqualTo("AP-CU14-01");
            }
        }

        /** @return los que se rechazaron, para la vuelta siguiente. */
        private List<Runnable> intentar(List<Runnable> hechos) throws Exception {
            var rechazados = Collections.synchronizedList(new ArrayList<Runnable>());
            java.util.function.Consumer<Runnable> uno = h -> {
                try {
                    h.run();
                } catch (RuntimeException e) {
                    rechazados.add(h);
                }
            };
            if (!aLaVez) {
                hechos.forEach(uno);
                return rechazados;
            }
            var hilos = Executors.newFixedThreadPool(4);
            hechos.forEach(h -> hilos.submit(() -> uno.accept(h)));
            hilos.shutdown();
            assertThat(hilos.awaitTermination(60, TimeUnit.SECONDS))
                    .as(nombre + ": se trabó")
                    .isTrue();
            return rechazados;
        }

        private void revisar() {
            reintentar(gente.get(0).grupo());
        }

        private void comprobar() {
            int n = gente.size();
            UUID grupo = gente.get(0).grupo();
            BigDecimal bolsa = new BigDecimal(n + "00.00");
            // Cada billetera: lo que puso quien cobro se compensa con su bolsa, que sale afuera salvo lo que se le
            // completo aca;
            // quien se fue no pierde ni gana.
            for (int i = 0; i < n; i++) {
                UUID suya = gente.get(i).billetera();
                BigDecimal esperado = BigDecimal.ZERO;
                for (int t = 0; t < turnos.size(); t++) {
                    if (turnos.get(t).usuarioId().equals(gente.get(i).usuario())) {
                        esperado = esperado.subtract(entregado.get(t));
                    }
                }
                assertThat(saldoDelLibro(suya).subtract(alEmpezar.get(i)))
                        .as(nombre + ": lo que le quedo a cada persona")
                        .isEqualByComparingTo(esperado);
            }
            assertThat(contar(
                            "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE grupo_id = ? AND nucleo_financiero.fn_bil_vigente(id) < 0",
                            grupo))
                    .as(nombre + ": devuelto de más")
                    .isZero();
            for (int t = 0; t < turnos.size(); t++) {
                BigDecimal completado = (BigDecimal) dslFixtura.fetchValue(
                        "SELECT coalesce(sum(monto), 0) FROM nucleo_financiero.reparto_del_cierre WHERE referencia_id = ? AND estado = 'PAGADO'",
                        turnos.get(t).entregaId());
                assertThat(entregado.get(t).add(completado))
                        .as(nombre + ": la bolsa")
                        .isEqualByComparingTo(bolsa);
            }
            assertThat(saldoDelLibro(gente.get(0).billeteraDelGrupo()))
                    .as(nombre + ": el grupo")
                    .isEqualByComparingTo("0.00");
            assertThat(contar(
                            "SELECT count(*) FROM nucleo_financiero.reparto_del_cierre WHERE grupo_id = ? AND estado = 'PENDIENTE'",
                            grupo))
                    .as(nombre + ": lo que espera")
                    .isZero();
            assertThat(contar(
                            "SELECT count(*) FROM nucleo_financiero.cierre_de_grupo WHERE grupo_id = ? AND estado = 'REPARTIDO' AND queda_sin_dueno = 0",
                            grupo))
                    .as(nombre + ": el cierre")
                    .isEqualTo(1);
        }
    }
}
