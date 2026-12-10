package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.DisolucionCerrada;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.Resultado;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * tanda2-l3l5 H1.S2.M14 (F1.L5.M22) · una disolucion CERRADA deja el grupo sellado SIN que nadie llame (motivo DISOLUCION):
 * caso de uso real, adaptador HTTP real y PostgreSQL real, contra servidores HTTP que emiten la forma de los pactos del
 * mayor y de aportes. El evento se entrega directo al caso de uso; Kafka NO esta en la prueba.
 *
 * <p>Correcto: sella con ventana contigua a la del periodo recaudado. Limite: la misma disolucion con otro event_id sella una
 * vez; el mismo UUID como periodo y como disolucion NO colisiona (marcas por consumidor). Invalido: el mayor APAGADO (503,
 * ni bloque ni marca; el mismo evento sella al volver) y el mayor sin hechos (no marca).
 */
class SelloAlCerrarseLaDisolucionResilienciaTest extends BaseDeSelloDesdeElMayor {

    private static DisolucionCerrada aviso(UUID grupo, UUID disolucion, OffsetDateTime cerradaEn) {
        return new DisolucionCerrada(UUID.randomUUID(), UUID.randomUUID(), disolucion, grupo, cerradaEn);
    }

    @Test
    @DisplayName("correcto · la disolucion cerrada sella el grupo y su ventana empieza donde termino la del periodo")
    void correcto() throws Exception {
        UUID grupo = fixtura.grupo();
        var cu = conDuenos();

        var periodo = transaccion.execute(t -> cu.procesar(new PeriodoRecaudado(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), grupo, "COMPLETO", T0.plusDays(1))));
        var disolucion =
                transaccion.execute(t -> cu.procesarDisolucion(aviso(grupo, UUID.randomUUID(), T0.plusDays(2))));

        assertThat(periodo.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(disolucion.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(2);
        assertThat(desdeDelBloque(grupo, 1).toInstant())
                .isEqualTo(hastaDelBloque(grupo, 0).toInstant());
        assertThat(hastaDelBloque(grupo, 1).toInstant())
                .isEqualTo(T0.plusDays(2).toInstant());
        assertThat(dsl.fetchValue(
                        "SELECT count(*)::int FROM transparencia.evento_dominio WHERE payload->>'motivo' = 'DISOLUCION'"
                                + " AND payload->>'grupoId' = ?",
                        grupo.toString()))
                .as("el bloque quedo con el motivo DISOLUCION")
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · la misma disolucion con otro event_id sella UNA vez; el mismo UUID como periodo y como disolucion no colisiona")
    void limite() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID disolucion = UUID.randomUUID();
        var cu = conDuenos();

        var a = transaccion.execute(t -> cu.procesarDisolucion(aviso(grupo, disolucion, T0.plusDays(3))));
        var b = transaccion.execute(t -> cu.procesarDisolucion(aviso(grupo, disolucion, T0.plusDays(4))));

        assertThat(a.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(b.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);
        assertThat(marcasDe(disolucion)).isEqualTo(1);

        // Mismo UUID usado como periodo: otro consumidor, otra marca, sella (no lo confunde con la disolucion).
        var comoPeriodo = transaccion.execute(t -> cu.procesar(new PeriodoRecaudado(
                UUID.randomUUID(), UUID.randomUUID(), disolucion, grupo, "COMPLETO", T0.plusDays(5))));
        assertThat(comoPeriodo.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "invalido · el mayor apagado: 503, ni bloque ni marca; al volver el mismo evento sella; sin hechos no sella ni marca")
    void invalido() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID disolucion = UUID.randomUUID();
        var evento = aviso(grupo, disolucion, T0.plusDays(6));
        var cu = conDuenos();
        mayor.stop(0);

        assertThatThrownBy(() -> transaccion.execute(t -> cu.procesarDisolucion(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(bloquesDe(grupo)).isZero();
        assertThat(marcasDe(disolucion))
                .as("la marca se deshizo con la transaccion")
                .isZero();

        apagar();
        var recuperado = conDuenos();
        assertThat(transaccion
                        .execute(t -> recuperado.procesarDisolucion(evento))
                        .resultado())
                .isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);

        UUID sinHechos = UUID.randomUUID();
        asientos.set(0);
        assertThatThrownBy(() -> transaccion.execute(
                        t -> recuperado.procesarDisolucion(aviso(grupo, sinHechos, T0.plusDays(7)))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("bloque vacio");
        assertThat(marcasDe(sinHechos)).isZero();
    }
}
