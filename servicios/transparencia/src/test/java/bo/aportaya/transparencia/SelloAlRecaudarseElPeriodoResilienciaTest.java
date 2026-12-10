package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.PeriodoRecaudado;
import bo.aportaya.transparencia.aplicacion.CU72SellarAlRecaudarseElPeriodo.Resultado;
import bo.aportaya.transparencia.consumo.ConsumidorDePeriodoRecaudadoKafka;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L5.M22 (l3l5 H1.S2.M13) · un periodo recaudado queda sellado SIN que nadie llame: el caso de uso REAL, el adaptador
 * HTTP REAL y PostgreSQL real, contra servidores HTTP de verdad que emiten la forma de los pactos del mayor y de aportes.
 * El evento se entrega directo al caso de uso; Kafka NO esta en la prueba (el borde se prueba aparte: lectura del sobre).
 *
 * <p>Tres niveles: correcto (sella, y la ventana del segundo periodo empieza donde termino la del primero), limite (el
 * mismo periodo avisado dos veces con otro event_id sella una vez; un evento fuera de orden no abre ventana; un periodo
 * sin hechos no sella y no se marca consumido), invalido (el dueño de los hechos APAGADO: 503, ni bloque ni marca; vuelve
 * y el mismo evento sella; un sobre ilegible se rechaza).
 */
class SelloAlRecaudarseElPeriodoResilienciaTest extends BaseDeSelloDesdeElMayor {

    private static PeriodoRecaudado aviso(UUID grupo, UUID periodo, String motivo, OffsetDateTime ocurridoEn) {
        return new PeriodoRecaudado(UUID.randomUUID(), UUID.randomUUID(), periodo, grupo, motivo, ocurridoEn);
    }

    @Test
    @DisplayName("correcto · el periodo recaudado se sella solo y el siguiente empieza donde terminó el anterior")
    void correcto() throws Exception {
        UUID grupo = fixtura.grupo();
        var cu = conDuenos();

        var primero =
                transaccion.execute(t -> cu.procesar(aviso(grupo, UUID.randomUUID(), "COMPLETO", T0.plusDays(1))));
        var segundo =
                transaccion.execute(t -> cu.procesar(aviso(grupo, UUID.randomUUID(), "COMPLETO", T0.plusDays(2))));

        assertThat(primero.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(segundo.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(2);
        assertThat(desdeDelBloque(grupo, 1).toInstant())
                .isEqualTo(hastaDelBloque(grupo, 0).toInstant());
        assertThat(hastaDelBloque(grupo, 0).toInstant())
                .isEqualTo(T0.plusDays(1).toInstant());
    }

    @Test
    @DisplayName(
            "límite · el mismo periodo con otro event_id (GRACIA_VENCIDA tras COMPLETO) sella una vez; fuera de orden no abre ventana; sin hechos no sella ni marca")
    void limite() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        var cu = conDuenos();

        var a = transaccion.execute(t -> cu.procesar(aviso(grupo, periodo, "COMPLETO", T0.plusDays(3))));
        var b = transaccion.execute(t -> cu.procesar(aviso(grupo, periodo, "GRACIA_VENCIDA", T0.plusDays(4))));
        assertThat(a.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(b.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(bloquesDe(grupo)).as("el segundo aviso no abrio otro bloque").isEqualTo(1);
        assertThat(marcasDe(periodo)).isEqualTo(1);

        UUID anterior = UUID.randomUUID();
        var viejo = transaccion.execute(t -> cu.procesar(aviso(grupo, anterior, "COMPLETO", T0.plusDays(2))));
        assertThat(viejo.resultado()).isEqualTo(Resultado.YA_CUBIERTO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);

        UUID vacio = UUID.randomUUID();
        asientos.set(0);
        assertThatThrownBy(() -> transaccion.execute(t -> cu.procesar(aviso(grupo, vacio, "COMPLETO", T0.plusDays(6)))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("bloque vacio");
        assertThat(marcasDe(vacio))
                .as("un rechazo no marca el evento como consumido")
                .isZero();
        assertThat(bloquesDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "inválido · el dueño de los hechos apagado: 503, ni bloque ni marca; al volver, el mismo evento sella; un sobre ilegible se rechaza")
    void invalido() throws Exception {
        UUID grupo = fixtura.grupo();
        UUID periodo = UUID.randomUUID();
        var evento = aviso(grupo, periodo, "COMPLETO", T0.plusDays(5));
        var cu = conDuenos();
        mayor.stop(0);

        assertThatThrownBy(() -> transaccion.execute(t -> cu.procesar(evento)))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThat(bloquesDe(grupo)).isZero();
        assertThat(marcasDe(periodo))
                .as("la marca se deshizo con la transaccion")
                .isZero();

        apagar();
        var recuperado = conDuenos();
        var reintento = transaccion.execute(t -> recuperado.procesar(evento));
        assertThat(reintento.resultado()).isEqualTo(Resultado.SELLADO);
        assertThat(bloquesDe(grupo)).isEqualTo(1);

        var sinCabecera = new ConsumerRecord<>("aportaya.aportes.periodo_recaudado", 0, 0L, periodo.toString(), "{}");
        assertThatThrownBy(() -> ConsumidorDePeriodoRecaudadoKafka.leer(sinCabecera))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no se puede leer");
    }
}
