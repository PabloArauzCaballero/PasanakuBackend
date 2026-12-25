package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.DisolucionCerrada;
import bo.aportaya.transparencia.aplicacion.ControlDeAsientosSinSellar;
import bo.aportaya.transparencia.dominio.puertos.CuotasPorCobrar;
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

    private static final Duration SIN_CUOTAS = Duration.ofDays(7);

    private final ControlDeAsientosSinSellar control = con(cuotas);

    private static ControlDeAsientosSinSellar con(CuotasPorCobrar cuotas) {
        return new ControlDeAsientosSinSellar(
                new Datos(dsl),
                new TransaccionAparte(transaccion.getTransactionManager()),
                new CadenaRepositorio(),
                conteo,
                cuotas,
                Reloj.delSistema(),
                MARGEN,
                SIN_CUOTAS);
    }

    /** Una cuota pendiente del grupo. Sin sus padres: solo importa que aportes la cuente. */
    private static void cuotaPendiente(UUID grupo) {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(
                    """
                    INSERT INTO aportes.obligacion_aporte
                        (grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado, moneda, estado,
                         fecha_vencimiento, fecha_fin_gracia, dias_mora)
                    VALUES (?, gen_random_uuid(), gen_random_uuid(), gen_random_uuid(), 'APORTE_PERIODICO', 100, 'BOB',
                            'PENDIENTE', current_date + 5, current_date + 8, 0)
                    """,
                    grupo);
        });
    }

    private static void sellarTodo(UUID grupo, OffsetDateTime hasta) {
        var aviso = new DisolucionCerrada(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), grupo, hasta);
        transaccion.execute(t -> sellar.procesarDisolucion(aviso));
    }

    @Test
    @DisplayName("sin cuotas por cobrar: el asiento posterior al ultimo aviso aparece a la semana, no a los 75 dias")
    void grupoCerrado() {
        UUID cerrado = fixtura.grupo();
        asiento(cerrado, AHORA.minusDays(200), "PAGO", "100.00");
        sellarTodo(cerrado, AHORA.minusDays(150));
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).doesNotContainKey(cerrado);

        asiento(cerrado, AHORA.minus(SIN_CUOTAS).plusHours(1), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow())
                .as("todavia dentro de la semana")
                .doesNotContainKey(cerrado);

        asiento(cerrado, AHORA.minus(SIN_CUOTAS).minusHours(1), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).containsEntry(cerrado, 1);
    }

    @Test
    @DisplayName("con una cuota por cobrar espera los 75 dias, y entonces cuenta solo lo que ya los paso")
    void conCuotas() {
        UUID abierto = fixtura.grupo();
        cuotaPendiente(abierto);
        asiento(abierto, AHORA.minusDays(60), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).doesNotContainKey(abierto);

        asiento(abierto, AHORA.minus(MARGEN).minusHours(1), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).containsEntry(abierto, 1);
    }

    @Test
    @DisplayName("un asiento sellado dos veces no tapa a otro que falta")
    void selladoDosVeces() {
        UUID grupo = fixtura.grupo();
        asiento(grupo, AHORA.minusDays(120), "PAGO", "100.00");
        sellarTodo(grupo, AHORA.minusDays(110));
        dslFixtura.execute(
                """
                INSERT INTO transparencia.registro_sellado
                    (id, bloque_id, tipo_entidad, entidad_id, hash_contenido, resumen_publico, ocurrido_en)
                SELECT gen_random_uuid(), r.bloque_id, r.tipo_entidad, r.entidad_id, r.hash_contenido, r.resumen_publico,
                       r.ocurrido_en
                  FROM transparencia.registro_sellado r
                  JOIN transparencia.bloque_transparencia b ON b.id = r.bloque_id
                 WHERE b.grupo_id = ?
                """,
                grupo);
        asiento(grupo, AHORA.minusDays(100), "PAGO", "100.00");
        assertThat(control.revisar(contextoDeSistema()).orElseThrow()).containsEntry(grupo, 1);
    }

    @Test
    @DisplayName("invalido: si aportes no contesta no se sabe, y no se dice que esta todo sellado")
    void aportesNoContesta() {
        UUID grupo = fixtura.grupo();
        asiento(grupo, AHORA.minusDays(30), "PAGO", "100.00");
        assertThat(con(g -> Optional.empty()).revisar(contextoDeSistema())).isEmpty();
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
