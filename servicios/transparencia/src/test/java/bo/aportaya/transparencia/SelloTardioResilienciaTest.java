package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.dominio.CadenaDeBloques;
import bo.aportaya.transparencia.dominio.ContenidoCanonico;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** CU-72 · lo que llega tarde, lo que viene del futuro y lo sellado a mano, contra el nucleo y aportes reales. */
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class SelloTardioResilienciaTest extends BaseDeSelloContraServiciosReales {

    private static final OffsetDateTime AHORA =
            OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);

    private void avisar(UUID grupo, OffsetDateTime cuando) {
        transaccion.execute(t -> sellar.procesar(aviso(grupo, UUID.randomUUID(), cuando)));
    }

    private boolean integra(UUID grupo) {
        return transaccion
                .execute(t -> cadenaCU.verificar(grupo, contextoDeSistema()))
                .integra();
    }

    @Test
    @DisplayName("asientos que aparecen tarde, antes del primer bloque y dentro de uno sellado: entran en el siguiente")
    void tardios() {
        UUID grupo = fixtura.grupo();
        UUID a = asiento(grupo, AHORA.minusDays(20), "PAGO", "100.00");
        avisar(grupo, AHORA.minusDays(10));
        UUID anteriorAlPrimero = asiento(grupo, AHORA.minusDays(25), "PAGO", "100.00");
        UUID dentroDeLoSellado = asiento(grupo, AHORA.minusDays(15), "PAGO", "100.00");
        UUID b = asiento(grupo, AHORA.minusDays(5), "PAGO", "100.00");

        avisar(grupo, AHORA.minusDays(1));

        assertThat(sellado(grupo))
                .containsExactly("2:" + a, "3:" + anteriorAlPrimero, "3:" + dentroDeLoSellado, "3:" + b);
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("solo hay tardios: tambien se sellan, aunque la ventana nueva no tenga nada")
    void soloTardios() {
        UUID grupo = fixtura.grupo();
        UUID a = asiento(grupo, AHORA.minusDays(20), "PAGO", "100.00");
        avisar(grupo, AHORA.minusDays(10));
        UUID tarde = asiento(grupo, AHORA.minusDays(15), "PAGO", "100.00");
        avisar(grupo, AHORA.minusDays(1));
        assertThat(sellado(grupo)).containsExactly("2:" + a, "3:" + tarde);
    }

    @Test
    @DisplayName("el primer aviso de un grupo sale antes que su primer asiento: se espera, y pasada la espera se sella")
    void primerAsientoDespuesDelAviso() {
        UUID recien = fixtura.grupo();
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        asiento(recien, ahora.minusSeconds(1), "PAGO", "100.00");
        assertThatThrownBy(() -> avisar(recien, ahora.minusSeconds(2)))
                .as("puede faltar el resto de sus asientos")
                .hasMessageContaining("no tiene hechos");
        assertThat(sellado(recien)).isEmpty();

        UUID grupo = fixtura.grupo();
        OffsetDateTime cuando = AHORA.minusMinutes(1);
        UUID a = asiento(grupo, cuando.plusNanos(86_000_000), "PAGO", "100.00");
        UUID b = asiento(grupo, cuando.plusNanos(190_000_000), "PAGO", "100.00");
        avisar(grupo, cuando);
        assertThat(sellado(grupo)).containsExactly("2:" + a, "2:" + b);
        assertThat(integra(grupo)).isTrue();

        UUID vacio = fixtura.grupo();
        assertThatThrownBy(() -> avisar(vacio, cuando))
                .as("sin ningun asiento el nucleo no escribio lo suyo: a la cola, que alguien lo mire")
                .hasMessageContaining("no tiene hechos");
    }

    @Test
    @DisplayName("un aviso con fecha futura sella hasta ahora y no tapa lo que ocurra despues")
    void futuro() {
        UUID grupo = fixtura.grupo();
        UUID a = asiento(grupo, AHORA.minusDays(2), "PAGO", "100.00");
        avisar(grupo, AHORA.plusDays(30));
        assertThat(dslFixtura
                        .fetchOne(
                                "select max(periodo_cubierto_hasta) as h from transparencia.bloque_transparencia where grupo_id = ?",
                                grupo)
                        .get("h", OffsetDateTime.class))
                .isBeforeOrEqualTo(OffsetDateTime.now(ZoneOffset.UTC));

        UUID despues = asiento(grupo, OffsetDateTime.now(ZoneOffset.UTC), "PAGO", "100.00");
        avisar(grupo, OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(1));
        assertThat(sellado(grupo)).containsExactly("2:" + a, "3:" + despues);
    }

    @Test
    @DisplayName("un aviso con nanosegundos en el borde: el asiento del microsegundo siguiente entra una vez, despues")
    void nanosegundos() {
        UUID grupo = fixtura.grupo();
        OffsetDateTime borde = AHORA.minusDays(3);
        UUID a = asiento(grupo, borde.minusDays(1), "PAGO", "100.00");
        UUID enElBorde = asiento(grupo, borde, "PAGO", "100.00");
        avisar(grupo, borde.plusNanos(999));
        avisar(grupo, AHORA);
        assertThat(sellado(grupo)).containsExactly("2:" + a, "3:" + enElBorde);
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("sellos a mano superpuestos y viejos: el aviso siguiente no repite sus asientos ni deja huecos")
    void despuesDeSellarAMano() {
        UUID grupo = fixtura.grupo();
        UUID a = asiento(grupo, AHORA.minusDays(20), "PAGO", "100.00");
        avisar(grupo, AHORA.minusDays(10));
        UUID b = asiento(grupo, AHORA.minusDays(4), "PAGO", "100.00");
        String asientoDeB = dslFixtura
                .fetchOne("select id::text as id from nucleo_financiero.asiento_contable where origen_id = ?", b)
                .get("id", String.class);
        var aMano = new Hecho("PAGO", b, Map.of("asientoId", asientoDeB), AHORA.minusDays(4));
        transaccion.execute(t -> bloqueCU.sellar(
                new EntradaBloque(grupo, "HITO", List.of(aMano), AHORA.minusDays(30), AHORA.minusDays(15), 0),
                contextoDeSistema()));
        UUID c = asiento(grupo, AHORA.minusDays(2), "PAGO", "100.00");

        avisar(grupo, AHORA.minusDays(1));

        assertThat(sellado(grupo)).containsExactly("2:" + a, "3:" + b, "4:" + c);
        assertThat(integra(grupo)).isTrue();
    }

    @Test
    @DisplayName("invalido: a mano no se puede sellar un periodo que termina en el futuro")
    void aManoEnElFuturo() {
        var hecho = new Hecho("PAGO", UUID.randomUUID(), Map.of("monto", "1.00"), AHORA);
        assertThatThrownBy(() -> transaccion.execute(t -> bloqueCU.sellar(
                        new EntradaBloque(
                                fixtura.grupo(),
                                "HITO",
                                List.of(hecho),
                                AHORA.minusDays(1),
                                OffsetDateTime.now(ZoneOffset.UTC).plusDays(1),
                                0),
                        contextoDeSistema())))
                .hasMessageContaining("futuro");
    }

    @Test
    @DisplayName("un bloque sellado con el orden anterior (por numero de asiento, ids al azar) sigue verificando")
    void bloqueViejo() {
        UUID grupo = fixtura.grupo();
        OffsetDateTime desde = AHORA.minusDays(30);
        OffsetDateTime hasta = AHORA.minusDays(10);
        var hojas = new java.util.ArrayList<String>();
        var contenidos = new java.util.ArrayList<String>();
        for (int i = 1; i <= 5; i++) {
            contenidos.add(ContenidoCanonico.serializar(
                    Map.of("numero", "" + i, "asientoId", UUID.randomUUID().toString())));
            hojas.add(CadenaDeBloques.sha256(contenidos.get(i - 1)));
        }
        String raiz = CadenaDeBloques.raizMerkle(hojas);
        String hash = CadenaDeBloques.hashDelBloque(
                CadenaDeBloques.PRIMER_NUMERO,
                CadenaDeBloques.GENESIS,
                raiz,
                ContenidoCanonico.instante(desde),
                ContenidoCanonico.instante(hasta));
        var cadenas = new CadenaRepositorio();
        transaccion.executeWithoutResult(t -> {
            UUID bloque = cadenas.sellarBloque(
                    dsl,
                    grupo,
                    CadenaDeBloques.PRIMER_NUMERO,
                    CadenaDeBloques.GENESIS,
                    raiz,
                    hash,
                    5,
                    desde,
                    hasta,
                    hasta);
            for (int i = 0; i < 5; i++) {
                cadenas.sellarRegistro(
                        dsl,
                        UUID.randomUUID(),
                        bloque,
                        "PAGO",
                        UUID.randomUUID(),
                        hojas.get(i),
                        contenidos.get(i),
                        desde.plusDays(i + 1));
            }
        });
        assertThat(integra(grupo)).isTrue();

        asiento(grupo, AHORA.minusDays(2), "PAGO", "100.00");
        avisar(grupo, AHORA.minusDays(1));
        assertThat(integra(grupo)).as("con un bloque nuevo encima").isTrue();
    }
}
