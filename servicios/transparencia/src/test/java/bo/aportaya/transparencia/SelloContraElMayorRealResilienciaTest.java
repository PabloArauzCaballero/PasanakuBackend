package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.Resultado;
import bo.aportaya.transparencia.dominio.puertos.HechosRechazados;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** CU-72 · el sello de un grupo contra el nucleo y aportes reales (ver {@link BaseDeSelloContraServiciosReales}). */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class SelloContraElMayorRealResilienciaTest extends BaseDeSelloContraServiciosReales {

    private static final OffsetDateTime AHORA =
            OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);

    @Test
    @DisplayName("grupo nuevo: el primer periodo recaudado deja su primer bloque, con todos sus asientos, y verifica")
    void grupoNuevo() {
        UUID grupo = fixtura.grupo();
        UUID uno = asiento(grupo, AHORA.minusDays(5), "PAGO", "500.00");
        UUID dos = asiento(grupo, AHORA.minusDays(4), "PAGO", "500.00");

        var salida = comoServicio.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), AHORA)));

        assertThat(salida.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(sellado(grupo)).containsExactly("2:" + uno, "2:" + dos);
        assertThat(comoServicio
                        .execute(t -> verificar.verificar(grupo, contextoDeSistema()))
                        .integra())
                .isTrue();
    }

    @Test
    @DisplayName(
            "mas de un año: un solo bloque con todos los asientos, incluido el que cae justo en el borde de un tramo")
    void masDeUnAnio() {
        UUID grupo = fixtura.grupo();
        OffsetDateTime inicio = AHORA.minusDays(900);
        UUID primero = asiento(grupo, inicio, "PAGO", "100.00");
        UUID casiEnElBorde = asiento(grupo, inicio.plusDays(366).minus(1, ChronoUnit.MICROS), "PAGO", "100.00");
        UUID enElBorde = asiento(grupo, inicio.plusDays(366), "ENTREGA", "100.00");
        UUID enElSegundoBorde = asiento(grupo, inicio.plusDays(732), "PAGO", "100.00");
        UUID ultimo = asiento(grupo, AHORA.minusDays(1), "PAGO", "100.00");

        comoServicio.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), AHORA)));

        assertThat(sellado(grupo))
                .containsExactly(
                        "2:" + primero, "2:" + casiEnElBorde, "2:" + enElBorde, "2:" + enElSegundoBorde, "2:" + ultimo);
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("mas de un año entre dos bloques: el segundo arranca donde termino el primero y no repite ni saltea")
    void masDeUnAnioDespues() {
        UUID grupo = fixtura.grupo();
        OffsetDateTime corte = AHORA.minusDays(500);
        UUID antes = asiento(grupo, corte.minusDays(3), "PAGO", "100.00");
        comoServicio.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), corte)));
        UUID enElCorte = asiento(grupo, corte, "PAGO", "100.00");
        UUID despues = asiento(grupo, AHORA.minusDays(2), "PAGO", "100.00");

        comoServicio.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), AHORA)));

        assertThat(sellado(grupo)).containsExactly("2:" + antes, "3:" + enElCorte, "3:" + despues);
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("evento repetido: el mismo periodo avisado tres veces deja un bloque; reprocesar no agrega nada")
    void repetido() {
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        UUID pago = asiento(grupo, AHORA.minusDays(5), "PAGO", "500.00");

        for (int vez = 0; vez < 3; vez++) {
            comoServicio.execute(t -> sellar.procesar(aviso(grupo, periodo, AHORA)));
        }

        assertThat(sellado(grupo)).containsExactly("2:" + pago);
    }

    @Test
    @DisplayName(
            "dos eventos a la vez sobre un grupo nuevo: con el reintento del consumidor, cada asiento entra una vez")
    void dosALaVez() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID pago = asiento(grupo, AHORA.minusDays(5), "PAGO", "500.00");
        UUID entrega = asiento(grupo, AHORA.minusHours(2), "ENTREGA", "500.00");
        var avisos =
                List.of(aviso(grupo, UUID.randomUUID(), AHORA.minusHours(3)), aviso(grupo, UUID.randomUUID(), AHORA));
        var salida = new CyclicBarrier(2);

        try (var hilos = Executors.newFixedThreadPool(2)) {
            var hechos = avisos.stream()
                    .map(a -> hilos.submit(() -> {
                        salida.await();
                        return comoElConsumidor(a);
                    }))
                    .toList();
            for (var h : hechos) {
                assertThat(h.get()).isNotNull();
            }
        }

        assertThat(sellado(grupo)).extracting(x -> x.substring(2)).containsExactly(pago.toString(), entrega.toString());
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("asientos del mismo instante: el bloque se verifica igual, aunque la base los devuelva en otro orden")
    void mismoInstante() {
        for (int vez = 0; vez < 5; vez++) {
            UUID grupo = fixtura.grupo();
            for (int i = 0; i < 6; i++) {
                asiento(grupo, AHORA.minusDays(i < 3 ? 2 : 3), "PAGO", "10.00");
            }
            comoServicio.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), AHORA)));
            assertThat(integra(grupo)).as("vuelta %s", vez).isTrue();
        }
    }

    @Test
    @DisplayName(
            "limite: sin asientos no hay bloque ni marca, y cuando el mayor registra el primero el mismo aviso sella")
    void sinAsientosTodavia() {
        UUID grupo = fixtura.grupo();
        var elAviso = aviso(grupo, UUID.randomUUID(), AHORA);
        assertThatThrownBy(() -> comoServicio.execute(t -> sellar.procesar(elAviso)))
                .hasMessageContaining("bloque vacio");
        assertThat(sellado(grupo)).isEmpty();

        UUID pago = asiento(grupo, AHORA.minusMinutes(1), "PAGO", "500.00");
        comoServicio.execute(t -> sellar.procesar(elAviso));
        assertThat(sellado(grupo)).containsExactly("2:" + pago);
    }

    @Test
    @DisplayName("el mayor real rechaza una ventana de 367 dias y se dice como rechazo, con su codigo, no como caida")
    void rechazo() {
        assertThatThrownBy(() -> duenos.de(UUID.randomUUID(), AHORA.minusDays(367), AHORA))
                .isInstanceOf(HechosRechazados.class)
                .hasMessageContaining("AP-CU72-08")
                .hasMessageNotContaining("segundos")
                .satisfies(e -> assertThat(((HechosRechazados) e).estadoHttp()).isEqualTo(422));
    }

    private boolean integra(UUID grupo) {
        return comoServicio
                .execute(t -> verificar.verificar(grupo, contextoDeSistema()))
                .integra();
    }

    /** Lo que hace el consumidor: si choca con el otro sello, el mensaje vuelve a entregarse. */
    private static Object comoElConsumidor(PeriodoRecaudado a) throws InterruptedException {
        RuntimeException ultima = null;
        for (int intento = 0; intento < 6; intento++) {
            try {
                return comoServicio.execute(t -> sellar.procesar(a)).resultado();
            } catch (ErrorDeNegocio choque) {
                ultima = choque;
                TimeUnit.MILLISECONDS.sleep(100L << intento);
            }
        }
        throw ultima;
    }
}
