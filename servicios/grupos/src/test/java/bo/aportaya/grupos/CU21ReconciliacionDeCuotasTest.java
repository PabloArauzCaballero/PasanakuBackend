package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.PeriodosPorReconciliar;
import bo.aportaya.grupos.aplicacion.ReconciliacionDeCuotas;
import bo.aportaya.grupos.dominio.puertos.CuotasDelPeriodo;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-18 / R8-20 / R8-21 · la reconciliacion de cuotas contra la fuente de verdad, sobre PostgreSQL real con el rol
 * {@code svc_grupos}; datos sinteticos. `aportes` es un DOBLE declarado del puerto {@link CuotasDelPeriodo} (su cliente HTTP
 * real tiene su prueba y el `aportes` real se ejercita en el stack). Los huecos que se reproducen: un periodo ABIERTO cuyo
 * aviso nunca genero cuotas (perdido por el listener o expirado del broker) y uno con cobertura PARCIAL (menos cuotas que
 * cupos ocupados). Y el costo: un periodo ya confirmado no se vuelve a preguntar salvo que cambien sus cupos ocupados.
 */
class CU21ReconciliacionDeCuotasTest extends BaseDeInicio {

    private static final String TIPO = "grupos.periodo_abierto";

    /**
     * El doble de aportes. Por omision tiene TODAS las cuotas (tantas como cupos ocupados con titular); se le puede fijar un
     * conteo por periodo, o tirarlo abajo. Cuenta las llamadas por periodo (R8-21).
     */
    private final class AportesDoble implements CuotasDelPeriodo {
        final Map<UUID, Integer> generadas = new ConcurrentHashMap<>();
        final Map<UUID, Integer> llamadas = new ConcurrentHashMap<>();
        volatile boolean caido;

        @Override
        public Optional<Integer> generadas(UUID periodoId) {
            llamadas.merge(periodoId, 1, Integer::sum);
            if (caido) return Optional.empty();
            return Optional.of(generadas.getOrDefault(periodoId, ocupados(periodoId)));
        }
    }

    private final AportesDoble aportes = new AportesDoble();

    /** Cada lote, re-aviso y confirmacion en su transaccion y con el rol del servicio, como los corre Spring. */
    private ReconciliacionDeCuotas reconciliacion(int lote, Duration margen) {
        return reconciliacion(lote, margen, Duration.ofMinutes(2));
    }

    private ReconciliacionDeCuotas reconciliacion(int lote, Duration margen, Duration plazo) {
        var periodos =
                new PeriodosPorReconciliar(
                        new Datos(dsl), new CalendarioDelGrupoRepositorio(), Reloj.delSistema(), new Outbox("grupos")) {
                    @Override
                    public List<CalendarioDelGrupoRepositorio.PorReconciliar> lote(
                            UUID desde, int tamano, long margenSegundos, Traza traza) {
                        return transaccion.execute(t -> {
                            dsl.execute("SET LOCAL ROLE svc_grupos");
                            return super.lote(desde, tamano, margenSegundos, traza);
                        });
                    }

                    @Override
                    public boolean reavisar(UUID periodoId, Traza traza) {
                        return transaccion.execute(t -> {
                            dsl.execute("SET LOCAL ROLE svc_grupos");
                            return super.reavisar(periodoId, traza);
                        });
                    }

                    @Override
                    public boolean confirmar(UUID periodoId, int esperados, Traza traza) {
                        return transaccion.execute(t -> {
                            dsl.execute("SET LOCAL ROLE svc_grupos");
                            return super.confirmar(periodoId, esperados, traza);
                        });
                    }
                };
        return new ReconciliacionDeCuotas(periodos, aportes, lote, margen, plazo);
    }

    private int ocupados(UUID periodo) {
        return contar(
                """
                SELECT count(*)::int FROM grupos.cupo c JOIN grupos.periodo p ON p.grupo_id = c.grupo_id
                 WHERE p.id = ? AND c.estado = 'OCUPADO' AND c.participante_id IS NOT NULL
                """,
                periodo);
    }

    private Integer marca(UUID periodo) {
        return dslFixtura
                .fetchOne("SELECT cuotas_confirmadas FROM grupos.periodo WHERE id = ?", periodo)
                .get(0, Integer.class);
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private UUID iniciado() {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dslFixtura.execute("UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?", LocalDate.now(), grupo);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, UUID.randomUUID(), de(organizador));
        });
        return grupo;
    }

    private UUID periodo(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
                .get(0, UUID.class);
    }

    private int avisos(UUID periodo) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?", periodo, TIPO);
    }

    @Test
    @DisplayName(
            "Dado un periodo ABIERTO cuyo aviso de apertura nunca genero cuotas en aportes · Cuando corre la reconciliacion "
                    + "· Entonces se lo detecta y se vuelve a publicar su aviso una sola vez · Y cuando aportes ya tiene las cuotas, otra "
                    + "vuelta no publica nada")
    void elHuecoSeDetectaYSeCierra() {
        UUID uno = periodo(iniciado(), 1);
        aportes.generadas.put(uno, 0);

        var primera = reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(avisos(uno)).isEqualTo(2);
        assertThat(primera.sinRespuesta()).isZero();
        assertThat(marca(uno)).isNull();

        aportes.generadas.remove(uno);
        var segunda = reconciliacion(100, Duration.ZERO).reconciliar(traza());

        assertThat(avisos(uno)).isEqualTo(2);
        assertThat(marca(uno)).isEqualTo(ocupados(uno));
        assertThat(primera.incompletos()).isGreaterThanOrEqualTo(1);
        assertThat(primera.reavisados()).isGreaterThanOrEqualTo(1);
        assertThat(segunda.sinRespuesta()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un periodo recien abierto, dentro del margen del listener · Cuando corre la reconciliacion · Entonces "
                    + "no se le pregunta a aportes ni se lo vuelve a avisar")
    void respetaElMargenDelListener() {
        UUID uno = periodo(iniciado(), 1);
        aportes.generadas.put(uno, 0);

        reconciliacion(100, Duration.ofHours(1)).reconciliar(traza());

        assertThat(avisos(uno)).isEqualTo(1);
        assertThat(aportes.llamadas).doesNotContainKey(uno);
    }

    @Test
    @DisplayName(
            "Dado que aportes no contesta · Cuando corre la reconciliacion · Entonces cuenta los periodos sin respuesta "
                    + "y no supone nada: no publica ningun aviso")
    void aportesCaidoNoEsSinCuotas() {
        UUID uno = periodo(iniciado(), 1);
        aportes.caido = true;

        var vuelta = reconciliacion(100, Duration.ZERO).reconciliar(traza());

        assertThat(vuelta.sinRespuesta()).isGreaterThanOrEqualTo(1);
        assertThat(vuelta.reavisados()).isZero();
        assertThat(avisos(uno)).isEqualTo(1);
        assertThat(marca(uno)).isNull();
    }

    @Test
    @DisplayName(
            "Dados dos grupos con periodos sin cuotas y lotes de a uno · Cuando corre la reconciliacion · Entonces recorre "
                    + "todos los lotes y re-avisa a los dos; un periodo PROGRAMADO o de un grupo SUSPENDIDO no se revisa")
    void recorreTodosLosLotes() {
        UUID a = periodo(iniciado(), 1);
        UUID gb = iniciado();
        UUID b = periodo(gb, 1);
        UUID programado = periodo(gb, 2);
        UUID gc = iniciado();
        UUID suspendido = periodo(gc, 1);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'SUSPENDIDO' WHERE id = ?", gc);
        for (UUID p : List.of(a, b, programado, suspendido)) aportes.generadas.put(p, 0);

        reconciliacion(1, Duration.ZERO).reconciliar(traza());

        assertThat(avisos(a)).isEqualTo(2);
        assertThat(avisos(b)).isEqualTo(2);
        assertThat(avisos(programado)).isZero();
        assertThat(avisos(suspendido)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R8-20 · Dado un periodo ABIERTO con una sola cuota para tres cupos ocupados · Cuando corre la reconciliacion · "
                    + "Entonces se lo cuenta incompleto y se vuelve a publicar su aviso, y no queda confirmado")
    void coberturaParcialSeReavisa() {
        UUID uno = periodo(iniciado(), 1);
        assertThat(ocupados(uno)).isEqualTo(3);
        aportes.generadas.put(uno, 1);

        var vuelta = reconciliacion(100, Duration.ZERO).reconciliar(traza());

        assertThat(avisos(uno)).isEqualTo(2);
        assertThat(vuelta.incompletos()).isGreaterThanOrEqualTo(1);
        assertThat(marca(uno)).isNull();
    }

    @Test
    @DisplayName(
            "R8-21 · Dado un periodo ya confirmado con todas sus cuotas · Cuando corre otra vuelta · Entonces no se le "
                    + "vuelve a preguntar a aportes · Y si cambia su cantidad de cupos ocupados, la vuelta siguiente si pregunta")
    void confirmadoNoSeVuelveAPreguntar() {
        UUID grupo = iniciado();
        UUID uno = periodo(grupo, 1);

        reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(aportes.llamadas.get(uno)).isEqualTo(1);
        assertThat(marca(uno)).isEqualTo(3);

        var segunda = reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(aportes.llamadas.get(uno)).isEqualTo(1);
        assertThat(segunda.consultas()).isZero();

        dslFixtura.execute(
                """
                UPDATE grupos.cupo SET estado = 'EN_TRASPASO'
                 WHERE id = (SELECT id FROM grupos.cupo WHERE grupo_id = ? AND estado = 'OCUPADO' ORDER BY numero LIMIT 1)
                """,
                grupo);
        reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(aportes.llamadas.get(uno)).isEqualTo(2);
        assertThat(marca(uno)).isEqualTo(2);
        assertThat(avisos(uno)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "R8-21 · Dado un plazo de vuelta ya agotado · Cuando corre la reconciliacion · Entonces se corta antes de "
                    + "preguntar, sin fallar ni marcar nada, y la vuelta siguiente con plazo lo confirma")
    void plazoAgotadoCortaOrdenado() {
        UUID uno = periodo(iniciado(), 1);

        var cortada = reconciliacion(100, Duration.ZERO, Duration.ZERO).reconciliar(traza());
        assertThat(cortada.cortada()).isTrue();
        assertThat(cortada.consultas()).isZero();
        assertThat(marca(uno)).isNull();

        var completa = reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(completa.cortada()).isFalse();
        assertThat(marca(uno)).isEqualTo(3);
    }
}
