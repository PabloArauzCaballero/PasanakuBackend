package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.OperacionesSinteticas.Hecho;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * ADR-098 · la prueba que hace de atacante. Un año de operaciones pasa por el registro y el tablero reales; despues, con todo lo
 * que ve un area, se intenta despejar lo oculto sumando, restando y multiplicando. Datos sinteticos.
 */
class CUAtaqueALosTablerosTest extends BaseDeOcultamiento {

    private static final int MINIMO = 5;
    private static final BigDecimal MARGEN = new BigDecimal("25");
    private static final List<String> SERIES = List.of("CARGADO", "RETIRADO", "RECUPERADO", "INVERTIDO", "MORA");
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** Un calculo que un servicio mando una noche. */
    private record Envio(String serie, String periodo, LocalDate noche) {}

    private final Map<String, String> codigos = new HashMap<>();
    private OperacionesSinteticas operaciones;

    @ParameterizedTest(name = "semilla {0}")
    @ValueSource(longs = {20261225, 11, 404})
    @DisplayName("ataque: con todo lo que ve un área ninguna cuenta deja a menos de cinco personas")
    void noSeDespejaNada(long semilla) {
        operaciones = new OperacionesSinteticas(semilla);
        for (String serie : List.of("CARGADO", "RETIRADO", "RECUPERADO", "INVERTIDO", "MORA", "RAZON")) {
            definicion();
            codigos.put(serie, codigo);
        }
        List<Envio> envios = envios();
        envios.forEach(this::enviar);
        calculo = OffsetDateTime.parse("2046-01-01T06:15:00Z");
        codigos.values().forEach(c -> {
            codigo = c;
            sinDatos("2045-12-31", "USD");
        });

        Map<String, Map<String, Indicador>> visto = loQueVeUnArea();
        var atacante = new Atacante(operaciones.incognitas());
        for (String serie : SERIES) {
            ecuaciones(serie, visto.get(serie), envios).forEach(atacante::conoce);
        }
        razones(atacante, visto);

        assertThat(despejados(atacante, envios)).isEmpty();
        assertThat(atacante.gruposAislados(operaciones)).isEmpty();
        // Que no se despeje nada porque no se ve nada no sirve.
        assertThat(visto.get("CARGADO")).as("doce meses y el año").hasSize(13);
        assertThat(visto.get("MORA")).isNotEmpty();
        assertThat(visto.get("INVERTIDO")).as("un saldo es del libro").isEmpty();
        assertThat(visto.get("RAZON")).isNotEmpty();
        assertThat(visto.get("RECUPERADO")).as("hay meses con poca gente").hasSizeBetween(1, 11);

        // El mismo atacante si encuentra algo en cuanto el año se calcula aparte de sus meses.
        atacante.conoce(operaciones.suma(operaciones.de("CARGADO", "2044", LocalDate.of(2046, 1, 1))));
        assertThat(atacante.gruposAislados(operaciones)).isNotEmpty();
    }

    @ParameterizedTest(name = "semilla {0}")
    @ValueSource(longs = {20261225, 11, 404})
    @DisplayName("control: mirando solo el mínimo de cada valor, como antes, el atacante despeja a personas")
    void elControlEncuentraLaFuga(long semilla) {
        operaciones = new OperacionesSinteticas(semilla);
        var atacante = new Atacante(operaciones.incognitas());
        List<Envio> envios = envios();
        for (Envio e : envios) {
            List<Hecho> hechos = operaciones.de(e.serie(), e.periodo(), e.noche());
            if (distintas(hechos) >= MINIMO) {
                atacante.conoce(operaciones.suma(hechos));
            }
        }
        assertThat(despejados(atacante, envios)).isNotEmpty();
    }

    /** Cada noche de la primera semana importa al publicar: se manda la primera, la septima y la que sigue a algo tardio. */
    private List<Envio> envios() {
        List<Envio> todos = new ArrayList<>();
        for (String periodo : operaciones.periodos()) {
            var rango = PeriodoDeTablero.de(periodo).rango();
            for (String serie : SERIES) {
                todos.add(new Envio(serie, periodo, rango.fin().plusDays(1)));
                if (periodo.length() < 10) {
                    todos.add(new Envio(serie, periodo, rango.fin().plusDays(7)));
                }
                operaciones.todos().stream()
                        .filter(h -> h.serie().equals(serie) && h.sabido().isAfter(rango.fin()))
                        .filter(h ->
                                !h.dia().isBefore(rango.inicio()) && !h.dia().isAfter(rango.fin()))
                        .map(h -> new Envio(serie, periodo, h.sabido().plusDays(1)))
                        .forEach(todos::add);
            }
        }
        todos.sort(Comparator.comparing(Envio::noche));
        return todos.stream().distinct().toList();
    }

    private void enviar(Envio e) {
        calculo = e.noche().atTime(6, 15).atOffset(ZoneOffset.UTC);
        codigo = codigos.get(e.serie());
        List<Hecho> hechos = operaciones.de(e.serie(), e.periodo(), e.noche());
        String unidad = e.serie().equals("MORA") ? "PORCENTAJE" : "BOB";
        if (hechos.isEmpty()) {
            sinDatos(e.periodo(), unidad);
            return;
        }
        casos = hechos.size();
        if (!e.serie().equals("MORA")) {
            long personas = OperacionesSinteticas.personas(hechos, e.periodo());
            var detras = new Detras(
                    personas,
                    OperacionesSinteticas.esSaldo(e.serie()),
                    OperacionesSinteticas.margen(e.serie(), hechos, e.periodo()));
            llega(e.periodo(), pesos(hechos).toString(), unidad, detras, false);
            if (e.serie().equals("RETIRADO")) {
                razon(e, hechos);
            }
            return;
        }
        List<Hecho> tarde = hechos.stream().filter(h -> h.importe() == 1).toList();
        long menor = Math.min(tarde.size(), hechos.size() - tarde.size());
        BigDecimal tasa = CIEN.multiply(BigDecimal.valueOf(tarde.size()))
                .divide(BigDecimal.valueOf(hechos.size()), 2, RoundingMode.HALF_EVEN);
        llega(e.periodo(), tasa.toString(), unidad, menor);
    }

    /** Lo retirado sobre lo cargado: se muestra con el minimo en los dos importes. */
    private void razon(Envio e, List<Hecho> retirado) {
        List<Hecho> cargado = operaciones.de("CARGADO", e.periodo(), e.noche());
        if (OperacionesSinteticas.total(cargado) <= 0) {
            return;
        }
        codigo = codigos.get("RAZON");
        llega(
                e.periodo(),
                pesos(retirado)
                        .divide(pesos(cargado), 4, RoundingMode.HALF_EVEN)
                        .toString(),
                "RAZON",
                new Detras(
                        Math.min(
                                OperacionesSinteticas.personas(cargado, e.periodo()),
                                OperacionesSinteticas.personas(retirado, e.periodo())),
                        false,
                        OperacionesSinteticas.margen("CARGADO", cargado, e.periodo())
                                .min(OperacionesSinteticas.margen("RETIRADO", retirado, e.periodo()))),
                false);
    }

    private static long distintas(List<Hecho> hechos) {
        return hechos.stream().map(Hecho::persona).distinct().count();
    }

    private static BigDecimal pesos(List<Hecho> hechos) {
        return BigDecimal.valueOf(OperacionesSinteticas.total(hechos), 2);
    }

    /** Todos los periodos que existen, valor y serie. */
    private Map<String, Map<String, Indicador>> loQueVeUnArea() {
        Map<String, Map<String, Indicador>> visto = new HashMap<>();
        codigos.keySet().forEach(s -> visto.put(s, new HashMap<>()));
        List<Indicador> todos = new ArrayList<>();
        for (String periodo : operaciones.periodos()) {
            for (Indicador i : tablero(Publico.AREAS, periodo)) {
                codigos.entrySet().stream()
                        .filter(c ->
                                c.getValue().equals(i.codigo()) && i.valor().isPresent())
                        .forEach(c -> visto.get(c.getKey()).put(periodo, i));
                todos.add(i);
            }
        }
        for (Indicador i : todos) {
            String serie = codigos.entrySet().stream()
                    .filter(c -> c.getValue().equals(i.codigo()))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElse(null);
            if (serie != null) {
                i.serie().forEach(p -> assertThat(
                                visto.get(serie).get(p.periodo()).valor())
                        .as("la serie no muestra nada que no se vea en su período")
                        .contains(p.valor()));
            }
        }
        return visto;
    }

    /** Que operaciones suma cada valor visible. El del mes es uno de los calculos que llegaron; el del año, sus meses. */
    private List<int[]> ecuaciones(String serie, Map<String, Indicador> visto, List<Envio> envios) {
        Map<String, List<Hecho>> meses = new HashMap<>();
        List<int[]> todas = new ArrayList<>();
        visto.forEach((periodo, i) -> {
            assertThat(periodo.length()).as("un área no ve ningún día").isLessThan(10);
            if (periodo.length() == 7) {
                List<Hecho> publicado = envios.stream()
                        .filter(e -> e.serie().equals(serie) && e.periodo().equals(periodo))
                        .map(e -> operaciones.de(serie, periodo, e.noche()))
                        .filter(h -> h.size() == i.casos().orElseThrow() && total(i) == OperacionesSinteticas.total(h))
                        .findFirst()
                        .orElseThrow();
                assertThat(OperacionesSinteticas.personas(publicado, periodo)).isGreaterThanOrEqualTo(MINIMO);
                meses.put(periodo, publicado);
                todas.add(operaciones.suma(publicado));
            }
        });
        if (!serie.equals("MORA")) {
            // Quien puso la segunda parte mas grande resta la suya: no puede quedarle casi lo que puso la primera.
            meses.forEach((p, h) ->
                    assertThat(OperacionesSinteticas.margen(serie, h, p)).isGreaterThanOrEqualTo(MARGEN));
        }
        Indicador anio = visto.get("2044");
        if (anio != null) {
            assertThat(total(anio))
                    .as("el año es la suma de lo publicado, o el cierre de diciembre")
                    .isEqualTo(meses.entrySet().stream()
                            .filter(m -> !OperacionesSinteticas.esSaldo(serie)
                                    || m.getKey().endsWith("-12"))
                            .mapToLong(m -> OperacionesSinteticas.total(m.getValue()))
                            .sum());
        }
        return todas;
    }

    /** Los centavos de un importe; de una tasa, cuantos no pagaron: la tasa por sus casos. */
    private static long total(Indicador i) {
        BigDecimal valor = i.valor().orElseThrow();
        return i.unidad().equals("BOB")
                ? valor.movePointRight(2).longValueExact()
                : valor.multiply(BigDecimal.valueOf(i.casos().orElseThrow()))
                        .divide(CIEN, 0, RoundingMode.HALF_EVEN)
                        .longValue();
    }

    /** Con la razon y uno de los dos importes se tiene el otro: se repite hasta que no agrega nada. */
    private void razones(Atacante atacante, Map<String, Map<String, Indicador>> visto) {
        boolean aprendio = true;
        while (aprendio) {
            aprendio = false;
            for (String periodo : visto.get("RAZON").keySet()) {
                LocalDate noche = PeriodoDeTablero.de(periodo).rango().fin().plusDays(7);
                int[] cargado = operaciones.suma(operaciones.de("CARGADO", periodo, noche));
                int[] retirado = operaciones.suma(operaciones.de("RETIRADO", periodo, noche));
                if (atacante.despeja(cargado) != atacante.despeja(retirado)) {
                    aprendio |= atacante.conoce(cargado) | atacante.conoce(retirado);
                }
            }
        }
    }

    /** Lo que deberia estar oculto y se puede calcular: una operacion, una persona, o un periodo con menos que el minimo. */
    private List<String> despejados(Atacante atacante, List<Envio> envios) {
        List<String> hallados = new ArrayList<>();
        Map<String, List<Hecho>> buscados = new HashMap<>();
        for (Hecho h : operaciones.todos()) {
            buscados.put("operación " + h.incognita(), List.of(h));
        }
        operaciones.todos().stream()
                .collect(Collectors.groupingBy(h -> "persona " + h.persona() + " en " + h.serie() + " mes "
                        + h.dia().getMonthValue()))
                .forEach(buscados::put);
        operaciones.todos().stream()
                .collect(Collectors.groupingBy(h -> "persona " + h.persona() + " en " + h.serie()))
                .forEach(buscados::put);
        for (Envio e : envios) {
            List<Hecho> hechos = operaciones.de(e.serie(), e.periodo(), e.noche());
            if (!hechos.isEmpty() && distintas(hechos) < MINIMO) {
                buscados.put(e.toString(), hechos);
            }
        }
        buscados.forEach((que, hechos) -> {
            int[] suma = operaciones.suma(hechos);
            if (java.util.Arrays.stream(suma).anyMatch(c -> c != 0) && atacante.despeja(suma)) {
                hallados.add(que);
            }
        });
        return hallados;
    }
}
