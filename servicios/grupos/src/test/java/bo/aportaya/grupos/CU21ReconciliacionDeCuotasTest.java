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
 * R8-18 · la reconciliacion de cuotas contra la fuente de verdad, sobre PostgreSQL real con el rol {@code svc_grupos}; datos
 * sinteticos. `aportes` es un DOBLE declarado del puerto {@link CuotasDelPeriodo} (su cliente HTTP real tiene su prueba y
 * el `aportes` real se ejercita en el stack). El hueco que se reproduce: un periodo ABIERTO cuyo aviso de apertura nunca
 * llego a generar cuotas (perdido por el listener o expirado del broker).
 */
class CU21ReconciliacionDeCuotasTest extends BaseDeInicio {

    private static final String TIPO = "grupos.periodo_abierto";

    /** El doble de aportes: lo que se le diga por periodo; con cuotas por omision; o caido. */
    private static final class AportesDoble implements CuotasDelPeriodo {
        final Map<UUID, Estado> estados = new ConcurrentHashMap<>();
        volatile boolean caido;

        @Override
        public Optional<Estado> delPeriodo(UUID periodoId) {
            if (caido) return Optional.empty();
            return Optional.of(estados.getOrDefault(periodoId, Estado.CON_CUOTAS));
        }
    }

    private final AportesDoble aportes = new AportesDoble();

    /** Cada lote y cada re-aviso en su transaccion y con el rol del servicio, como los corre Spring. */
    private ReconciliacionDeCuotas reconciliacion(int lote, Duration margen) {
        var periodos =
                new PeriodosPorReconciliar(
                        new Datos(dsl), new CalendarioDelGrupoRepositorio(), Reloj.delSistema(), new Outbox("grupos")) {
                    @Override
                    public List<UUID> lote(UUID desde, int tamano, long margenSegundos, Traza traza) {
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
                };
        return new ReconciliacionDeCuotas(periodos, aportes, lote, margen, Duration.ofMinutes(2));
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private UUID iniciado() {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dsl.execute("UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?", LocalDate.now(), grupo);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, UUID.randomUUID(), de(organizador));
        });
        return grupo;
    }

    private UUID periodo(UUID grupo, int numero) {
        return dsl.fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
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
        aportes.estados.put(uno, CuotasDelPeriodo.Estado.SIN_CUOTAS);

        var primera = reconciliacion(100, Duration.ZERO).reconciliar(traza());
        assertThat(avisos(uno)).isEqualTo(2);
        assertThat(primera.sinRespuesta()).isZero();

        aportes.estados.put(uno, CuotasDelPeriodo.Estado.CON_CUOTAS);
        var segunda = reconciliacion(100, Duration.ZERO).reconciliar(traza());

        assertThat(avisos(uno)).isEqualTo(2);
        assertThat(primera.sinCuotas()).isGreaterThanOrEqualTo(1);
        assertThat(primera.reavisados()).isGreaterThanOrEqualTo(1);
        assertThat(segunda.sinRespuesta()).isZero();
    }

    @Test
    @DisplayName(
            "Dado un periodo recien abierto, dentro del margen del listener · Cuando corre la reconciliacion · Entonces "
                    + "no se le pregunta a aportes ni se lo vuelve a avisar")
    void respetaElMargenDelListener() {
        UUID uno = periodo(iniciado(), 1);
        aportes.estados.put(uno, CuotasDelPeriodo.Estado.SIN_CUOTAS);

        reconciliacion(100, Duration.ofHours(1)).reconciliar(traza());

        assertThat(avisos(uno)).isEqualTo(1);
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
        dsl.execute("UPDATE grupos.grupo SET estado = 'SUSPENDIDO' WHERE id = ?", gc);
        for (UUID p : List.of(a, b, programado, suspendido)) aportes.estados.put(p, CuotasDelPeriodo.Estado.SIN_CUOTAS);

        reconciliacion(1, Duration.ZERO).reconciliar(traza());

        assertThat(avisos(a)).isEqualTo(2);
        assertThat(avisos(b)).isEqualTo(2);
        assertThat(avisos(programado)).isZero();
        assertThat(avisos(suspendido)).isEqualTo(1);
    }
}
