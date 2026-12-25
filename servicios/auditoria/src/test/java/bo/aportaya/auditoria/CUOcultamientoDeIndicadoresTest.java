package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.PuntoDeSerie;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.dominio.FamiliasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.dominio.VisibilidadDeIndicador.MotivoOculto;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorVisibleRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · nadie deduce lo que hizo una persona, tampoco restando. Con el rol real de la base. Datos sinteticos. */
class CUOcultamientoDeIndicadoresTest extends BaseDeAuditoria {

    private static final AtomicInteger SECUENCIA = new AtomicInteger();
    private static final YearMonth MES = YearMonth.of(2044, 2);

    private final RegistroDeIndicadores registro = new RegistroDeIndicadores(
            new Datos(dsl),
            new IndicadorGuardadoRepositorio(),
            new IndicadorSinValorRepositorio(),
            new IndicadorVisibleRepositorio(),
            Reloj.delSistema());
    /** Cuando ya no se recalcula nada de lo que usan estas pruebas. */
    private OffsetDateTime calculo = OffsetDateTime.parse("2046-01-01T06:15:00Z");

    private String codigo;

    @BeforeEach
    void definicion() {
        codigo = "OCULTO_" + SECUENCIA.incrementAndGet();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
    }

    private void llega(
            String periodo, String valor, String unidad, long personas, Set<String> ocultas, long enOcultas) {
        llega(periodo, valor, unidad, new Detras(personas, ocultas, enOcultas, false));
    }

    private void llega(String periodo, String valor, String unidad, Detras detras) {
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            registro.registrar(new IndicadorCalculado(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    codigo,
                    "Prueba",
                    new BigDecimal(valor),
                    unidad,
                    periodo,
                    40,
                    false,
                    true,
                    calculo,
                    detras));
        });
    }

    private void tasa(String periodo, String valor, long personas) {
        llega(periodo, valor, "PORCENTAJE", personas, Set.of(), 0);
    }

    /** Todos los dias del mes con ocho personas, menos los que se piden con pocas. */
    private void dias(Set<Integer> conPocas) {
        for (int d = 1; d <= MES.lengthOfMonth(); d++) {
            tasa(MES.atDay(d).toString(), "10", conPocas.contains(d) ? 1 : 8);
        }
    }

    private Indicador ve(Publico publico, String periodo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return tableroCU
                    .ejecutar(
                            new EntradaTablero(periodo, "GLOBAL", Optional.empty(), 6),
                            contexto(),
                            FamiliasVisibles.TODAS,
                            publico)
                    .indicadores()
                    .stream()
                    .filter(i -> i.codigo().equals(codigo))
                    .findFirst()
                    .orElseThrow();
        });
    }

    @Test
    @DisplayName("cuenta personas y no operaciones: cuarenta operaciones de dos personas no se muestran")
    void personasYNoOperaciones() {
        tasa("2044-02-01", "10", 2);

        assertThat(ve(Publico.AREAS, "2044-02-01").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
        assertThat(ve(Publico.LIBRO, "2044-02-01").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
        assertThat(ve(Publico.LIBRO, "2044-02-01").casos()).isEmpty();
    }

    @Test
    @DisplayName("importes: el libro ve el día con una sola persona; las áreas, solo el mes cerrado y con el mínimo")
    void importesDelDia() {
        llega("2044-02-01", "900.00", "BOB", 1, Set.of(), 0);
        llega("2044-02-02", "900.00", "BOB", 50, Set.of(), 0);
        llega("2044-02", "1800.00", "BOB", 50, Set.of("2044-02-01"), 1);
        llega("2044-03", "70.00", "BOB", 4, Set.of("2044-03-09"), 4);

        assertThat(ve(Publico.LIBRO, "2044-02-01").valor()).isPresent();
        assertThat(ve(Publico.AREAS, "2044-02-01").oculto()).contains(MotivoOculto.IMPORTE_DIARIO);
        assertThat(ve(Publico.AREAS, "2044-02-02").oculto()).contains(MotivoOculto.IMPORTE_DIARIO);
        // No ve ningun dia: no tiene de que restar.
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isPresent();
        assertThat(ve(Publico.AREAS, "2044-03").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
        assertThat(ve(Publico.LIBRO, "2044-03").valor()).isPresent();
    }

    @Test
    @DisplayName("mes menos los días visibles: con un día oculto de una persona, el que se retiene es el mes")
    void mesMenosDias() {
        dias(Set.of(9));
        llega("2044-02", "10", "PORCENTAJE", 80, Set.of("2044-02-09"), 1);

        assertThat(ve(Publico.AREAS, "2044-02-08").valor()).isPresent();
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);
    }

    @Test
    @DisplayName("dos días ocultos con las mismas personas no suman: manda lo que contó el dueño, no la suma")
    void lasMismasPersonas() {
        dias(Set.of(9, 10));
        llega("2044-02", "10", "PORCENTAJE", 80, Set.of("2044-02-09", "2044-02-10"), 4);
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);

        // El dueño vuelve a contar y son cinco distintas: ya no se deduce a nadie.
        llega("2044-02", "10", "PORCENTAJE", 80, Set.of("2044-02-09", "2044-02-10"), 5);
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isPresent();
    }

    @Test
    @DisplayName("un día que no llegó retiene el mes; cuando llega, el mes sale")
    void diaQueFalta() {
        for (int d = 2; d <= MES.lengthOfMonth(); d++) {
            tasa(MES.atDay(d).toString(), "10", 8);
        }
        tasa("2044-02", "10", 80);
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);

        tasa("2044-02-01", "10", 8);
        tasa("2044-02", "10", 80);
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isPresent();
    }

    @Test
    @DisplayName("llegada en desorden: si el mes ya salió, el día que llega después no se muestra")
    void elMesPrimero() {
        tasa("2044-02", "10", 80);
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isPresent();

        tasa("2044-02-03", "10", 8);
        assertThat(ve(Publico.AREAS, "2044-02-03").oculto()).contains(MotivoOculto.SE_DEDUCE);
    }

    @Test
    @DisplayName("año: un mes retenido retiene el año, aunque el dueño no lo cuente entre sus partes ocultas")
    void anioMenosMeses() {
        dias(Set.of(9));
        for (int m = 1; m <= 12; m++) {
            if (m != 2) {
                tasa("2044-%02d".formatted(m), "10", 80);
            }
        }
        llega("2044-02", "10", "PORCENTAJE", 80, Set.of("2044-02-09"), 1);
        tasa("2044", "10", 500);

        assertThat(ve(Publico.AREAS, "2044").oculto()).contains(MotivoOculto.SE_DEDUCE);
    }

    @Test
    @DisplayName(
            "corrección ya vista: quien ve el libro la ve; las áreas no, porque restando sabrían qué operación la cambió")
    void correccion() {
        llega("2044-02", "10.00", "BOB", 8, Set.of(), 0);
        llega("2044-02", "12.00", "BOB", 9, Set.of(), 0);

        assertThat(ve(Publico.LIBRO, "2044-02").valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("12"));
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isEmpty();
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);
        assertThat(ve(Publico.AREAS, "2044-02").corregido()).isTrue();
    }

    @Test
    @DisplayName(
            "mientras se recalcula cada noche, las áreas no lo ven; a la semana del cierre sale el definitivo, ya corregido")
    void esperaALaSemana() {
        calculo = OffsetDateTime.parse("2044-03-01T06:15:00Z");
        llega("2044-02", "10.00", "BOB", 8, Set.of(), 0);
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isEmpty();
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.TODAVIA_CAMBIA);
        assertThat(ve(Publico.LIBRO, "2044-02").valor()).isPresent();

        calculo = OffsetDateTime.parse("2044-03-06T06:15:00Z");
        llega("2044-02", "12.00", "BOB", 9, Set.of(), 0);
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isEmpty();

        calculo = OffsetDateTime.parse("2044-03-07T06:15:00Z");
        llega("2044-02", "12.00", "BOB", 9, Set.of(), 0);
        assertThat(ve(Publico.AREAS, "2044-02").valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("12"));
    }

    @Test
    @DisplayName("saldo: el cierre del mes es el del último día, y no se muestra si ese día quedó oculto")
    void saldoDeCierre() {
        dias(Set.of(28, 29));
        var ocultas = Set.of("2044-02-28", "2044-02-29");
        // Entre los dos dias ocultos hay cinco personas, pero al ultimo lo movio una sola.
        llega("2044-02", "10", "PORCENTAJE", new Detras(80L, ocultas, 5, true));
        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);

        // El mismo caso en algo que se suma dia a dia si se muestra: faltan los dos juntos, y son cinco.
        llega("2044-02", "10", "PORCENTAJE", new Detras(80L, ocultas, 5, false));
        assertThat(ve(Publico.AREAS, "2044-02").valor()).isPresent();
    }

    @Test
    @DisplayName("la serie y la variación leen la misma decisión: el día oculto no aparece ni se compara")
    void serieYVariacion() {
        tasa("2044-02-01", "10", 8);
        tasa("2044-02-02", "99", 2);
        tasa("2044-02-03", "10", 8);

        var tercero = ve(Publico.AREAS, "2044-02-03");
        assertThat(tercero.serie()).extracting(PuntoDeSerie::periodo).containsExactly("2044-02-01");
        assertThat(tercero.variacionPeriodoAnterior()).isEmpty();
    }

    @Test
    @DisplayName("un servicio que no cuenta personas no se muestra, aunque diga cuarenta casos")
    void sinContar() {
        transaccion.executeWithoutResult(t -> registro.registrar(new IndicadorCalculado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                codigo,
                "Prueba",
                BigDecimal.TEN,
                "PORCENTAJE",
                "2044-02-01",
                40,
                false,
                true,
                calculo,
                Detras.SIN_CONTAR)));

        assertThat(ve(Publico.AREAS, "2044-02-01").oculto()).contains(MotivoOculto.POCAS_PERSONAS);
    }

    @Test
    @DisplayName("append-only: con el rol del servicio, un permiso de mostrar no se puede quitar")
    void noSeQuita() {
        tasa("2044-02-01", "10", 8);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                    dsl.execute("SET LOCAL ROLE svc_auditoria");
                    dsl.execute("DELETE FROM auditoria.indicador_visible");
                }))
                .hasStackTraceContaining("permission denied");
    }

    @Test
    @DisplayName("«sin datos» en una moneda no dice nada de la otra: el mes en bolivianos sigue retenido")
    void elHuecoEsDeSuMoneda() {
        dias(Set.of(9));
        transaccion.executeWithoutResult(t -> registro.registrarSinValor(new RegistroDeIndicadores.IndicadorSinValor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new IndicadorSinValorRepositorio.Hueco(codigo, "2044-02-09", "USD", "SIN_DATOS", true, calculo))));

        llega("2044-02", "10", "PORCENTAJE", 80, Set.of("2044-02-09"), 1);

        assertThat(ve(Publico.AREAS, "2044-02").oculto()).contains(MotivoOculto.SE_DEDUCE);
    }
}
