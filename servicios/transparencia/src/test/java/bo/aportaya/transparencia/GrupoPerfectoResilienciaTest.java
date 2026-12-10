package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto;
import bo.aportaya.transparencia.aplicacion.OtorgarGrupoPerfecto.Resultado;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo.Ciclo;
import bo.aportaya.transparencia.infraestructura.LogroDeGrupoRepositorio;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * H3.S7.M3 · «Grupo perfecto» se otorga una vez por ciclo, contra PostgreSQL real y un DOBLE declarado de
 * {@link PeriodosDelCiclo} (mayor y expediente de incumplimiento son de otros dueños): correcto, limite e invalido.
 */
class GrupoPerfectoResilienciaTest extends BaseDeTransparencia {

    private OtorgarGrupoPerfecto con(PeriodosDelCiclo doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("periodos", doble);
        }
        return new OtorgarGrupoPerfecto(
                new Datos(dsl),
                new LogroDeGrupoRepositorio(),
                new Outbox("transparencia"),
                Reloj.delSistema(),
                fabrica.getBeanProvider(PeriodosDelCiclo.class),
                3);
    }

    private Map<UUID, List<Periodo>> personas(int cuantas, Periodo cada) {
        Map<UUID, List<Periodo>> m = new HashMap<>();
        for (int i = 0; i < cuantas; i++) {
            m.put(UUID.randomUUID(), List.of(Periodo.PUNTUAL, cada));
        }
        return m;
    }

    private Resultado alCerrar(OtorgarGrupoPerfecto cu, UUID grupo, int ciclo) {
        return transaccion.execute(t -> cu.alCerrarElCiclo(grupo, ciclo, contextoDe(fixtura.usuario())));
    }

    private int logros(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.logro_de_grupo WHERE grupo_id = ?", grupo);
    }

    @Test
    @DisplayName(
            "correcto: un ciclo cerrado sin atrasos otorga el logro UNA vez y emite un solo evento aunque llegue dos veces")
    void correcto() {
        UUID grupo = fixtura.grupo();
        var cu = con((g, c) -> Optional.of(new Ciclo(true, personas(4, Periodo.PUNTUAL))));

        assertThat(alCerrar(cu, grupo, 1)).isEqualTo(Resultado.OTORGADO);
        assertThat(alCerrar(cu, grupo, 1)).isEqualTo(Resultado.YA_OTORGADO);

        assertThat(logros(grupo)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.evento_dominio WHERE tipo = 'transparencia.grupo_perfecto_otorgado' AND payload->>'grupoId' = ?",
                        grupo.toString()))
                .isEqualTo(1);
        // Otro ciclo del mismo grupo es otro logro.
        assertThat(alCerrar(cu, grupo, 2)).isEqualTo(Resultado.OTORGADO);
        assertThat(logros(grupo)).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "limite: ciclo abierto, menos del minimo, atraso en proceso o atraso firme no otorgan; el que espera expedientes lo dice")
    void limite() {
        UUID grupo = fixtura.grupo();

        assertThat(alCerrar(con((g, c) -> Optional.of(new Ciclo(false, personas(4, Periodo.PUNTUAL)))), grupo, 1))
                .isEqualTo(Resultado.NO_CORRESPONDE);
        assertThat(alCerrar(con((g, c) -> Optional.of(new Ciclo(true, personas(2, Periodo.PUNTUAL)))), grupo, 1))
                .isEqualTo(Resultado.NO_CORRESPONDE);
        var firme = personas(4, Periodo.PUNTUAL);
        firme.put(UUID.randomUUID(), List.of(Periodo.ATRASO_FIRME));
        assertThat(alCerrar(con((g, c) -> Optional.of(new Ciclo(true, firme))), grupo, 1))
                .isEqualTo(Resultado.NO_CORRESPONDE);
        var enProceso = personas(4, Periodo.PUNTUAL);
        enProceso.put(UUID.randomUUID(), List.of(Periodo.ATRASO_EN_PROCESO));
        assertThat(alCerrar(con((g, c) -> Optional.of(new Ciclo(true, enProceso))), grupo, 1))
                .isEqualTo(Resultado.PENDIENTE_DE_EXPEDIENTES);

        assertThat(logros(grupo)).isZero();
    }

    @Test
    @DisplayName(
            "invalido: si el dueño de los periodos no responde (o no hay adaptador) no se otorga nada y se reintenta")
    void invalido() {
        UUID grupo = fixtura.grupo();
        PeriodosDelCiclo seCayo = (g, c) -> {
            throw new IllegalStateException("timeout");
        };
        PeriodosDelCiclo sinRespuesta = (g, c) -> Optional.empty();

        for (var doble : java.util.Arrays.asList(seCayo, sinRespuesta, null)) {
            assertThatThrownBy(() -> alCerrar(con(doble), grupo, 1)).isInstanceOf(ServicioNoDisponible.class);
        }
        assertThat(logros(grupo)).isZero();
    }
}
