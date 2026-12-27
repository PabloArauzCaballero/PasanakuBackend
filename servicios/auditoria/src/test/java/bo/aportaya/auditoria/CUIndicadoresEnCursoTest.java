package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.SalidaTablero;
import bo.aportaya.auditoria.aplicacion.MargenMinimo;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Resultado;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-98 · el valor en curso (E16 H1.S2.M6): del mes abierto solo salen cantidades sin minimo de personas, provisorias y
 * fuera de la historia. Un importe en curso no se publica.
 */
class CUIndicadoresEnCursoTest extends BaseDeRegistroDeIndicadores {

    private static final String MES =
            PeriodoDeTablero.mesEnCurso(Reloj.delSistema().hoy()).codigo();

    private static IndicadorCalculado enCurso(String codigo, String valor, String unidad) {
        return enCurso(codigo, valor, unidad, ahora(), Detras.SIN_CONTAR, false);
    }

    private static IndicadorCalculado enCurso(
            String codigo, String valor, String unidad, OffsetDateTime calculadoEn, Detras detras, boolean soloLibro) {
        return new IndicadorCalculado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                codigo,
                "En curso",
                new BigDecimal(valor),
                unidad,
                MES,
                7,
                true,
                true,
                calculadoEn,
                detras,
                soloLibro);
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static String definido(int minimo) {
        String codigo = codigoNuevo();
        fixtura.definicion(codigo, "FINANZAS", "MAYOR_ES_MEJOR", minimo, "v1");
        return codigo;
    }

    private static int enLaTabla(String tabla, String codigo) {
        return ((Number) dslFixtura
                        .fetchOne(
                                """
                SELECT count(*) FROM auditoria.%s WHERE codigo = ?"""
                                        .formatted(tabla),
                                codigo)
                        .get(0))
                .intValue();
    }

    @Test
    @DisplayName("correcto: una cantidad del mes abierto sale provisoria, sin meta, serie ni variación, y sin historia")
    void cantidadProvisoria() {
        String codigo = definido(0);

        assertThat(registrar(enCurso(codigo, "7", "CONTEO"))).isEqualTo(Resultado.EN_CURSO);

        var salida = tableroDe(MES, AreasVisibles.TODAS);
        assertThat(salida.provisorio()).isTrue();
        Indicador i = publicados(codigo, MES).getFirst();
        assertThat(i.valor()).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("7"));
        assertThat(i.provisorio()).isTrue();
        assertThat(i.unidad()).isEqualTo("CONTEO");
        assertThat(i.meta()).isEmpty();
        assertThat(i.cumpleMeta()).isEmpty();
        assertThat(i.variacionPeriodoAnterior()).isEmpty();
        assertThat(i.serie()).isEmpty();
        assertThat(filas(codigo)).isZero();
        assertThat(enLaTabla("indicador_publicado", codigo)).isZero();
    }

    @Test
    @DisplayName("inválido: un importe, un porcentaje, un promedio o un saldo en curso no se publican")
    void unImporteNoSale() {
        String codigo = definido(0);

        for (String unidad : List.of("BOB", "PORCENTAJE", "DIAS", "VECES")) {
            assertThat(registrar(enCurso(codigo, "1500", unidad))).isEqualTo(Resultado.EN_CURSO_IGNORADO);
        }
        assertThat(registrar(enCurso(codigo, "3", "CONTEO", ahora(), Detras.SIN_CONTAR, true)))
                .isEqualTo(Resultado.EN_CURSO_IGNORADO);
        assertThat(registrar(enCurso(codigo, "3", "CONTEO", ahora(), new Detras(9L, true, null), false)))
                .isEqualTo(Resultado.EN_CURSO_IGNORADO);

        assertThat(publicados(codigo, MES)).isEmpty();
        assertThat(filas(codigo)).isZero();
        assertThat(enLaTabla("indicador_en_curso", codigo)).isZero();
    }

    @Test
    @DisplayName("límite: con mínimo de una persona ya no sale, ni si la definición lo exige después de guardado")
    void conMinimoNoSale() {
        String conMinimo = definido(1);
        assertThat(registrar(enCurso(conMinimo, "9", "CONTEO"))).isEqualTo(Resultado.EN_CURSO_IGNORADO);
        assertThat(enLaTabla("indicador_en_curso", conMinimo)).isZero();

        String cambia = definido(0);
        registrar(enCurso(cambia, "9", "CONTEO"));
        dslFixtura.execute("UPDATE auditoria.definicion_indicador SET minimo_casos = 5 WHERE codigo = ?", cambia);
        assertThat(publicados(cambia, MES)).isEmpty();
    }

    @Test
    @DisplayName("inválido: sin definición vigente no se guarda (AP-CU98-02)")
    void sinDefinicion() {
        String codigo = codigoNuevo();

        assertThat(registrar(enCurso(codigo, "2", "CONTEO"))).isEqualTo(Resultado.SIN_DEFINICION);
        assertThat(enLaTabla("indicador_en_curso", codigo)).isZero();
    }

    @Test
    @DisplayName("límite: hay una fila que se actualiza; lo atrasado no pisa y el repetido no cuenta")
    void unaFilaQueSeActualiza() {
        String codigo = definido(0);
        OffsetDateTime antes = ahora().minusSeconds(30);
        var segundo = enCurso(codigo, "8", "CONTEO");

        registrar(enCurso(codigo, "5", "CONTEO", antes, Detras.SIN_CONTAR, false));
        registrar(segundo);
        assertThat(registrar(segundo)).isEqualTo(Resultado.DUPLICADO);
        registrar(enCurso(codigo, "4", "CONTEO", antes, Detras.SIN_CONTAR, false));

        assertThat(enLaTabla("indicador_en_curso", codigo)).isEqualTo(1);
        assertThat(publicados(codigo, MES).getFirst().valor())
                .hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("8"));
    }

    @Test
    @DisplayName("autorización negativa: quien no ve el área del indicador no lo recibe")
    void otraArea() {
        String codigo = definido(0);
        registrar(enCurso(codigo, "6", "CONTEO"));

        assertThat(tableroDe(MES, Set.of("Soporte")).indicadores())
                .noneMatch(i -> i.codigo().equals(codigo));
        assertThat(tableroDe(MES, Set.of()).indicadores()).isEmpty();
        assertThat(tableroDe(MES, Set.of("Tesorería")).indicadores())
                .anyMatch(i -> i.codigo().equals(codigo));
    }

    @Test
    @DisplayName("límite: cerrado el mes, la fila en curso no se muestra más y manda el valor definitivo")
    void cerradoElMes() {
        String codigo = definido(0);
        String sinCierre = definido(0);
        registrar(enCurso(codigo, "6", "CONTEO"));
        registrar(enCurso(sinCierre, "6", "CONTEO"));
        var finDelMes = PeriodoDeTablero.de(MES).rango().fin();
        OffsetDateTime despues = finDelMes.plusDays(2).atStartOfDay().atOffset(ZoneOffset.UTC);

        assertThat(registrar(new IndicadorCalculado(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        codigo,
                        "Cerrado",
                        new BigDecimal("11"),
                        "CONTEO",
                        MES,
                        11,
                        false,
                        true,
                        despues,
                        Detras.SIN_CONTAR,
                        false)))
                .isEqualTo(Resultado.GUARDADO);

        var alMesSiguiente = tableroAl(Reloj.fijo(despues.toInstant()));
        assertThat(alMesSiguiente.indicadores().stream().filter(i -> i.codigo().equals(codigo)))
                .singleElement()
                .satisfies(i -> {
                    assertThat(i.valor()).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("11"));
                    assertThat(i.provisorio()).isFalse();
                });
        assertThat(alMesSiguiente.indicadores()).noneMatch(i -> i.codigo().equals(sinCierre));
    }

    private static SalidaTablero tableroAl(Reloj reloj) {
        var caso = new CU98PublicarTablero(
                new Datos(dsl),
                new IndicadorRepositorio(),
                new IndicadorSinValorRepositorio(),
                new MargenMinimo(new BigDecimal("25")),
                new IndicadorEnCursoRepositorio(),
                reloj);
        return transaccion.execute(t -> caso.ejecutar(
                new EntradaTablero(MES, "GLOBAL", Optional.empty(), 6),
                contexto(),
                AreasVisibles.TODAS,
                Publico.AREAS));
    }
}
