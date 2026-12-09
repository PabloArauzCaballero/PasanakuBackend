package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.aplicacion.CU72SellarDesdeElMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor.HechosDelPeriodo;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * CU-72 · F1.L5.M22 · sellar con los hechos del mayor. DOBLE declarado de {@link HechosDelMayor}: el dueno real
 * (nucleo-financiero, F4.L5.M52) todavia no expone el endpoint, asi que esto prueba el CONTRATO que transparencia
 * espera en sus tres niveles (regla 65) y no sustituye la integracion real.
 */
class SelloDesdeElMayorResilienciaTest extends BaseDeTransparencia {

    private static final OffsetDateTime HASTA = OffsetDateTime.now(ZoneOffset.UTC);
    private static final OffsetDateTime DESDE = HASTA.minusDays(30);

    private CU72SellarDesdeElMayor con(HechosDelMayor doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("mayor", doble);
        }
        return new CU72SellarDesdeElMayor(bloqueCU, fabrica.getBeanProvider(HechosDelMayor.class));
    }

    private static List<Hecho> hechos(int cuantos) {
        return java.util.stream.IntStream.range(0, cuantos)
                .mapToObj(i -> new Hecho(
                        "PAGO",
                        UUID.randomUUID(),
                        Map.of("monto", "500.00", "moneda", "BOB"),
                        HASTA.minusDays(cuantos - i)))
                .toList();
    }

    private int bloquesDe(UUID grupo) {
        return contar("SELECT count(*)::int FROM transparencia.bloque_transparencia WHERE grupo_id = ?", grupo);
    }

    @Test
    @DisplayName("correcto · el mayor da dos hechos y ninguna excepcion: se sella con los hechos del mayor")
    void correcto() {
        UUID grupo = fixtura.grupo();
        var cu = con((g, d, h) -> Optional.of(new HechosDelPeriodo(hechos(2), 0)));

        var salida = transaccion.execute(t -> cu.sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()));

        assertThat(salida.entidadesSelladas()).isEqualTo(2);
        assertThat(bloquesDe(grupo)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · periodo sin hechos: no se sella un bloque vacio; un solo hecho si se sella")
    void limite() {
        UUID grupo = fixtura.grupo();

        assertThatThrownBy(() -> con((g, d, h) -> Optional.of(new HechosDelPeriodo(List.of(), 0)))
                        .sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("bloque vacio");
        assertThat(bloquesDe(grupo)).isZero();

        var uno = transaccion.execute(t -> con((g, d, h) -> Optional.of(new HechosDelPeriodo(hechos(1), 0)))
                .sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()));
        assertThat(uno.entidadesSelladas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "invalido · mayor caido, sin respuesta, sin adaptador o con excepciones abiertas: no sella y la cadena no avanza")
    void invalido() {
        UUID grupo = fixtura.grupo();
        HechosDelMayor sinRespuesta = (g, d, h) -> Optional.empty();
        HechosDelMayor seCayo = (g, d, h) -> {
            throw new IllegalStateException("timeout");
        };

        for (var doble : java.util.Arrays.asList(sinRespuesta, seCayo, null)) {
            assertThatThrownBy(() -> con(doble).sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema()))
                    .isInstanceOf(ServicioNoDisponible.class);
        }
        assertThatThrownBy(
                        () -> transaccion.execute(t -> con((g, d, h) -> Optional.of(new HechosDelPeriodo(hechos(2), 3)))
                                .sellar(grupo, "CIERRE_PERIODO", DESDE, HASTA, contextoDeSistema())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("excepciones de conciliacion abiertas");
        assertThat(bloquesDe(grupo)).isZero();
    }
}
