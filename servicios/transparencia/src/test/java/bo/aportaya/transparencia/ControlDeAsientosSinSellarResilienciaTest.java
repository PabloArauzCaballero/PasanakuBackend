package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.DisolucionCerrada;
import bo.aportaya.transparencia.aplicacion.ControlDeAsientosSinSellar;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** CU-72 · lo que ningun aviso va a sellar se encuentra igual, con el nucleo real contando sus asientos. */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class ControlDeAsientosSinSellarResilienciaTest extends BaseDeSelloContraServiciosReales {

    private static final OffsetDateTime AHORA =
            OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    private static final Duration MARGEN = Duration.ofDays(75);

    private final ControlDeAsientosSinSellar control = new ControlDeAsientosSinSellar(
            new Datos(dsl),
            new TransaccionAparte(transaccion.getTransactionManager()),
            new CadenaRepositorio(),
            conteo,
            Reloj.delSistema(),
            MARGEN);

    @Test
    @DisplayName(
            "grupo cerrado: el asiento posterior al ultimo aviso aparece; uno reciente espera; uno al dia no aparece")
    void grupoCerrado() {
        UUID cerrado = fixtura.grupo();
        asiento(cerrado, AHORA.minusDays(200), "PAGO", "100.00");
        var disolucion = new DisolucionCerrada(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), cerrado, AHORA.minusDays(150));
        transaccion.execute(t -> sellar.procesarDisolucion(disolucion));
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).doesNotContainKey(cerrado);

        asiento(cerrado, AHORA.minus(MARGEN).plusHours(1), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow())
                .as("todavia dentro del margen")
                .doesNotContainKey(cerrado);

        asiento(cerrado, AHORA.minusDays(100), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).containsEntry(cerrado, 1);
    }

    @Test
    @DisplayName("un grupo que nunca se sello tambien aparece, con todos sus asientos")
    void nuncaSellado() {
        UUID grupo = fixtura.grupo();
        asiento(grupo, AHORA.minusDays(120), "PAGO", "100.00");
        asiento(grupo, AHORA.minusDays(110), "ENTREGA", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).containsEntry(grupo, 2);
    }

    @Test
    @DisplayName("el nucleo pagina de verdad: con paginas de uno se llega a los dos grupos")
    void pagina() {
        UUID uno = fixtura.grupo();
        UUID dos = fixtura.grupo();
        asiento(uno, AHORA.minusDays(120), "PAGO", "100.00");
        asiento(dos, AHORA.minusDays(120), "PAGO", "100.00");
        var vistos = new java.util.HashSet<UUID>();
        Optional<UUID> cursor = Optional.empty();
        while (true) {
            var p = conteo.pagina(AHORA, cursor, 1).orElseThrow();
            if (p.isEmpty()) {
                break;
            }
            UUID este = p.keySet().iterator().next();
            assertThat(vistos.add(este)).as("ninguno se repite").isTrue();
            cursor = Optional.of(este);
        }
        assertThat(vistos).contains(uno, dos);
    }
}
