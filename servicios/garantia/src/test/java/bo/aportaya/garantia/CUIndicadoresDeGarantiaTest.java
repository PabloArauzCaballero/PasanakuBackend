package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.IndicadoresDeGarantia;
import bo.aportaya.garantia.infraestructura.IndicadoresDeGarantiaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.mensajeria.MinimosDeIndicadores;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H4.S1.M2 — impagos cubiertos, recuperado, recuperacion acumulada y cobertura del fondo. El contenedor se
 * comparte: se mide el DELTA de cada prueba sobre el dia de hoy.
 */
class CUIndicadoresDeGarantiaTest extends BaseDeGarantia {

    private static final MinimosDeIndicadores MINIMOS = new MinimosDeIndicadores(java.util.Map.of(
            "IMPAGOS_CUBIERTOS",
            5,
            "PENDIENTES_COBRADOS_RECUPERADO",
            5,
            "RECUPERACION_CUBIERTO",
            20,
            "COBERTURA_FONDO",
            5));

    private final IndicadoresDeGarantiaRepositorio repositorio = new IndicadoresDeGarantiaRepositorio();
    private final IndicadoresDeGarantia calculador = new IndicadoresDeGarantia(repositorio, MINIMOS);

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/La_Paz"));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Lo cubierto hoy en bolivianos (los fondos de {@link #cubrir} son en BOB); cero si no hay nada. */
    private IndicadoresDeGarantiaRepositorio.Suma cubiertoHoy() {
        List<IndicadoresDeGarantiaRepositorio.Suma> sumas = transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.cubierto(d, hoy(), hoy())));
        return sumas.stream()
                .filter(s -> s.moneda() == Moneda.BOB)
                .findFirst()
                .orElse(new IndicadoresDeGarantiaRepositorio.Suma(Moneda.BOB, BigDecimal.ZERO, 0));
    }

    private List<bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado> calcular(String periodo) {
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    /** Un expediente de Bs 500 y un fondo con saldo; la cobertura queda aplicada o solo como intento rechazado. */
    private void cubrir(String saldo, boolean aplicada) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), saldo);
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), saldo, saldo);
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        fixturaDeDeudor.cubiertoPorElFondo(expediente.expedienteId(), "500.00", gestor.usuarioId(), aplicada);
    }

    @Test
    @DisplayName("cuadre: una cobertura aplicada de Bs 500 suma 500 y un caso a los impagos cubiertos del día")
    void cubiertoSuma() {
        var antes = cubiertoHoy();

        cubrir("5000.00", true);

        var despues = cubiertoHoy();
        assertThat(despues.total().subtract(antes.total())).isEqualByComparingTo("500.00");
        assertThat(despues.casos() - antes.casos()).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre: con coberturas, la recuperación y la cobertura del fondo viajan con numerador y denominador")
    void tasasConNumeradorYDenominador() {
        cubrir("5000.00", true);

        var calculados = calcular(hoy().toString());

        assertThat(calculados)
                .extracting(c -> c.indicador().codigo())
                .containsExactly(
                        "IMPAGOS_CUBIERTOS",
                        "PENDIENTES_COBRADOS_RECUPERADO",
                        "RECUPERACION_CUBIERTO",
                        "COBERTURA_FONDO");
        var recuperacion = calculados.get(2).indicador();
        assertThat(recuperacion.denominador()).isGreaterThan(BigDecimal.ZERO);
        assertThat(recuperacion.valor()).isNotNull();
        var cobertura = calculados.get(3).indicador();
        assertThat(cobertura.numerador()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(cobertura.denominador()).isNotNull();
    }

    @Test
    @DisplayName("límite: un período sin operaciones no tiene valor en ninguno (SIN_DATOS), nunca un cero")
    void sinDatos() {
        assertThat(calcular("2001-01-01"))
                .allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("rechaza contar una cobertura RECHAZADA: el intento sin cobertura no suma a los impagos cubiertos")
    void rechazadaNoCuenta() {
        var antes = cubiertoHoy();

        cubrir("5000.00", false);

        assertThat(cubiertoHoy().total().subtract(antes.total())).isEqualByComparingTo("0.00");
    }

    /**
     * R7-21 · una cobertura aplicada en {@code dia}, en un fondo de la moneda pedida, con su deuda y un abono que la
     * recupera en parte. Todo en un dia futuro propio: los flujos del dia los mide solo esta prueba, y el acumulado de
     * hoy, que miden las demas, no los ve. Datos sinteticos.
     */
    private void cubrirYRecuperarEn(Moneda moneda, String cubierto, String recuperado, LocalDate dia) {
        OffsetDateTime instante =
                dia.atTime(12, 0).atZone(ZoneId.of("America/La_Paz")).toOffsetDateTime();
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), "5000.00", moneda);
        dslFixtura.execute(
                """
                INSERT INTO garantia.movimiento_fondo
                    (id, fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id,
                     descripcion, fecha, clave_idempotencia)
                VALUES (gen_random_uuid(), ?, 'APORTE_PERIODICO', 5000.00, 5000.00, 'PARTICIPANTE', ?,
                        'Aporte al fondo', ?::timestamptz, 'fixtura-aporte-' || gen_random_uuid())
                """,
                fondo,
                escenario.participanteId(),
                instante);
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de(cubierto, moneda),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        UUID cobertura = fixturaDeDeudor.cubiertoPorElFondo(
                expediente.expedienteId(), cubierto, gestor.usuarioId(), true, instante);
        dslFixtura.execute(
                """
                INSERT INTO garantia.abono_recuperacion
                    (id, deuda_id, monto, origen, aplicado_a_capital, aplicado_a_recargos, saldo_resultante, fecha,
                     clave_idempotencia)
                SELECT gen_random_uuid(), d.id, ?, 'PAGO_VOLUNTARIO', ?, 0, d.saldo_actual - ?, ?::timestamptz,
                       'fixtura-abono-' || gen_random_uuid()
                  FROM garantia.deuda_participante d WHERE d.cobertura_id = ?
                """,
                new BigDecimal(recuperado),
                new BigDecimal(recuperado),
                new BigDecimal(recuperado),
                instante,
                cobertura);
    }

    @Test
    @DisplayName("cuadre: con todo en USD, impagos cubiertos y recuperado del día viajan en USD, nunca en BOB")
    void unaSolaMonedaUsd() {
        LocalDate dia = LocalDate.of(2097, 3, 12);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);

        var calculados = calcular(dia.toString());

        var cubiertos = calculados.get(0).indicador();
        assertThat(cubiertos.codigo()).isEqualTo("IMPAGOS_CUBIERTOS");
        assertThat(cubiertos.moneda()).isEqualTo(Moneda.USD);
        assertThat(cubiertos.valor()).isEqualByComparingTo("70.00");
        var recuperado = calculados.get(1).indicador();
        assertThat(recuperado.codigo()).isEqualTo("PENDIENTES_COBRADOS_RECUPERADO");
        assertThat(recuperado.moneda()).isEqualTo(Moneda.USD);
        assertThat(recuperado.valor()).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("cuadre: BOB y USD el mismo día no se suman: impagos, recuperado y las dos tasas quedan sin valor")
    void variasMonedasNoSeSuman() {
        LocalDate dia = LocalDate.of(2097, 3, 11);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "100.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);

        var calculados = calcular(dia.toString());

        assertThat(calculados)
                .extracting(c -> c.indicador().codigo())
                .containsExactly(
                        "IMPAGOS_CUBIERTOS",
                        "PENDIENTES_COBRADOS_RECUPERADO",
                        "RECUPERACION_CUBIERTO",
                        "COBERTURA_FONDO");
        // 570 «en alguna moneda» no es un numero: ninguno se publica (null no es cero).
        assertThat(calculados).allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("cuadre: el desglose por moneda del día suma cada moneda por separado, en la moneda de su fila")
    void desglosePorMoneda() {
        LocalDate dia = LocalDate.of(2097, 3, 13);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "100.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "70.00", "20.00", dia);
        cubrirYRecuperarEn(Moneda.USD, "30.00", "5.00", dia);

        var cubierto =
                transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.cubierto(d, dia, dia)));
        var recuperado = transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.recuperado(d, dia, dia)));

        assertThat(cubierto)
                .extracting(IndicadoresDeGarantiaRepositorio.Suma::moneda)
                .containsExactly(Moneda.BOB, Moneda.USD);
        assertThat(cubierto.get(0).total()).isEqualByComparingTo("500.00");
        assertThat(cubierto.get(0).casos()).isEqualTo(1);
        assertThat(cubierto.get(1).total()).isEqualByComparingTo("100.00");
        assertThat(cubierto.get(1).casos()).isEqualTo(2);
        assertThat(recuperado)
                .extracting(IndicadoresDeGarantiaRepositorio.Suma::moneda)
                .containsExactly(Moneda.BOB, Moneda.USD);
        assertThat(recuperado.get(0).total()).isEqualByComparingTo("100.00");
        assertThat(recuperado.get(1).total()).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("privacidad: cada cobertura suma la persona que incumplió, y los cuatro indicadores dicen cuántas hay")
    void personas() {
        long antes = calcular(hoy().toString()).get(0).personas().total();

        cubrir("5000.00", true);
        cubrir("5000.00", true);
        cubrir("5000.00", false);

        var calculados = calcular(hoy().toString());
        assertThat(calculados.get(0).personas().total() - antes).isEqualTo(2);
        assertThat(calculados).allSatisfy(c -> assertThat(c.personas()).isNotNull());
        assertThat(calculados).extracting(c -> c.personas().esSaldo()).containsExactly(false, false, true, true);
        assertThat(calculados.get(2).personas().total())
                .as("el minimo va en cada importe: los cubiertos no salvan a los pocos que devolvieron")
                .isLessThanOrEqualTo(calculados.get(1).personas().total());
    }

    @Test
    @DisplayName("compensa: con la cobertura reversada, el día queda sin datos y retira el importe que ya se publicó")
    void reversada() {
        LocalDate dia = LocalDate.of(2171, 3, 4);
        cubrirYRecuperarEn(Moneda.BOB, "500.00", "20.00", dia);
        assertThat(calcular(dia.toString()).get(0).indicador().valor()).isEqualByComparingTo("500.00");

        dslFixtura.execute(
                """
                UPDATE garantia.cobertura_incumplimiento SET estado = 'REVERSADA'
                 WHERE (aplicada_en AT TIME ZONE 'America/La_Paz')::date = ?
                """,
                dia);

        var despues = calcular(dia.toString());
        assertThat(despues.get(0).indicador().valor()).isNull();
        assertThat(despues.subList(0, 2))
                .allSatisfy(c -> assertThat(c.reconstruible()).isTrue());
    }
}
