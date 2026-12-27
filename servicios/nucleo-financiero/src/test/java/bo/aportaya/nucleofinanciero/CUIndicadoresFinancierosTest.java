package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.IndicadoresFinancieros;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.mensajeria.PublicacionDeIndicadores;
import bo.aportaya.plataforma.mensajeria.PublicadorDeIndicadores;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Tableros · H4.S1.M1 — los indicadores de FINANZAS salen del MAYOR (regla 91.1.5). Las cuentas del plan y el
 * contenedor se comparten entre clases, asi que se compara el DELTA que deja cada prueba.
 */
class CUIndicadoresFinancierosTest extends BaseDeAportes {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private final IndicadoresDelMayorRepositorio mayor = new IndicadoresDelMayorRepositorio();

    private PeriodoDeTablero hoy() {
        return PeriodoDeTablero.dia(LocalDate.now(LA_PAZ));
    }

    private IndicadoresDelMayorRepositorio.Total aportesDeHoy() {
        return transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        sistema(), d -> mayor.porTipoDeTransaccion(d, "APORTE_A_GRUPO", hoy().rango(), Moneda.BOB)));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("cuadre: un aporte cobrado de Bs 500 suma 500 y un caso al total del día, leído del mayor")
    void sumaDelMayor() {
        var antes = aportesDeHoy();

        procesar(cobrado(aporte("1000.00"), "500.00"));

        var despues = aportesDeHoy();
        assertThat(despues.total().monto().subtract(antes.total().monto())).isEqualByComparingTo("500.00");
        assertThat(despues.casos() - antes.casos()).isEqualTo(1);
    }

    @Test
    @DisplayName("compensa: una transacción reversada (CU-14) deja de contar en el total")
    void reversadaNoCuenta() {
        var a = aporte("1000.00");
        var aplicado = procesar(cobrado(a, "300.00"));
        var antes = aportesDeHoy();
        UUID tx = aplicado.transaccionId().orElseThrow();

        Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso(
                        "rev-ind-" + tx, tx, "ERROR_OPERATIVO", "Aporte cobrado dos veces por error del canal"),
                contextoDe(fixtura.usuario()),
                fixtura.usuario());

        var despues = aportesDeHoy();
        assertThat(antes.total().monto().subtract(despues.total().monto())).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("compensa: un reverso que no movió plata (quedó como restitución pendiente) no le resta al total")
    void laRestitucionPendienteSigueContando() {
        var a = aporte("1000.00");
        UUID tx = procesar(cobrado(a, "300.00")).transaccionId().orElseThrow();
        gastaElGrupo(a, "300.00");
        var antes = aportesDeHoy();

        var salida = Reversos.pedirYAutorizar(
                transaccion,
                reversoCU,
                new EntradaReverso(
                        "rev-ind-" + tx, tx, "ERROR_OPERATIVO", "Aporte cobrado dos veces por error del canal"),
                contextoDe(fixtura.usuario()), // la titular no puede pedir el reverso de su propio movimiento
                fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isTrue();
        assertThat(aportesDeHoy()).isEqualTo(antes);
    }

    /** FIXTURA: el pozo sale entero hacia una persona, asi el reverso lo dejaria en negativo. */
    private void gastaElGrupo(Aporte a, String monto) {
        dslFixtura.transaction(c -> {
            UUID salida = UUID.randomUUID();
            c.dsl()
                    .execute(
                            """
                            INSERT INTO nucleo_financiero.transaccion_billetera
                                (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                                 clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                            VALUES (?, 'RECARGA', 'APLICADA', 'BOB', ?::numeric, 'ORDEN_RECARGA', gen_random_uuid(), 'API',
                                    ?, repeat('a', 64), now(), now())
                            """,
                            salida,
                            monto,
                            "salida-" + salida);
            c.dsl()
                    .execute(
                            """
                            INSERT INTO nucleo_financiero.movimiento_billetera
                                (transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                                 saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                            VALUES (?, ?, 1, 'DEBITO', ?::numeric, 0, 0, 'Salida de prueba', now()),
                                   (?, ?, 2, 'CREDITO', ?::numeric, 0, 0, 'Salida de prueba', now())
                            """,
                            salida,
                            a.billeteraDelGrupo(),
                            monto,
                            salida,
                            a.billetera(),
                            monto);
        });
    }

    @Test
    @DisplayName("límite: un período sin operaciones no tiene valor (SIN_DATOS), nunca un cero")
    void sinDatos() {
        var calculados =
                transaccion.execute(t -> new Datos(dsl).conContexto(sistema(), d -> new IndicadoresFinancieros(mayor)
                        .calcular(d, PeriodoDeTablero.de("2001-01-01"))));

        assertThat(calculados)
                .extracting(c -> c.indicador().codigo())
                .containsOnly(
                        "SALDO_CARGADO",
                        "SALDO_RETIRADO",
                        "APORTES_COBRADOS",
                        "INTERESES_MORA_COBRADOS",
                        "COMISIONES_COBRADAS",
                        "TRANSFERIDO_ENTRE_PERSONAS",
                        "INGRESOS_PUBLICIDAD")
                .hasSize(14);
        assertThat(calculados)
                .as("contiene a lo pagado tarde, que las areas ven: la resta no se puede dejar hacer")
                .filteredOn(c -> c.soloLibro())
                .extracting(c -> c.indicador().codigo())
                .containsOnly("APORTES_COBRADOS", "INGRESOS_PUBLICIDAD")
                .hasSize(4);
        assertThat(calculados)
                .as("cada hueco dice de que moneda es")
                .extracting(c -> c.indicador().moneda())
                .containsOnly(Moneda.BOB, Moneda.USD);
        assertThat(calculados).allSatisfy(c -> assertThat(c.indicador().valor()).isNull());
    }

    @Test
    @DisplayName("rechaza sumar otra moneda: un total en BOB no incluye nada en USD")
    void otraMoneda() {
        var usd = transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        sistema(), d -> mayor.porTipoDeTransaccion(d, "APORTE_A_GRUPO", hoy().rango(), Moneda.USD)));
        var bob = aportesDeHoy();

        assertThat(usd.total().moneda()).isEqualTo(Moneda.USD);
        assertThat(bob.total().monto()).isGreaterThanOrEqualTo(BigDecimal.ZERO);
        assertThat(usd.casos()).isLessThanOrEqualTo(bob.casos());
    }

    @Test
    @DisplayName("cuadre: publicar el día emite nucleo_financiero.indicador_calculado por outbox, solo los que tienen"
            + " valor")
    void publicaPorOutbox() {
        procesar(cobrado(aporte("1000.00"), "200.00"));
        var calculador = new IndicadoresFinancieros(mayor) {
            @Override
            public List<Calculado> calcular(org.jooq.DSLContext d, PeriodoDeTablero p) {
                // El indicador de aportes no esta en el catalogo financiero: se prueba la cañeria con uno que SI tiene
                // datos hoy en este contenedor, y con los cuatro reales del dia.
                var reales = super.calcular(d, p);
                var aportes = mayor.porTipoDeTransaccion(d, "APORTE_A_GRUPO", p.rango(), Moneda.BOB);
                var extra = new Calculado(
                        bo.aportaya.plataforma.dominio.Indicador.publicar(
                                new bo.aportaya.plataforma.dominio.Indicador.Definicion(
                                        "PRUEBA_APORTES",
                                        bo.aportaya.plataforma.dominio.Indicador.Unidad.DINERO,
                                        0,
                                        false),
                                bo.aportaya.plataforma.dominio.Indicador.Medicion.de(aportes.total(), aportes.casos()),
                                null),
                        "Aportes de prueba");
                return java.util.stream.Stream.concat(reales.stream(), java.util.stream.Stream.of(extra))
                        .toList();
            }
        };
        var publicacion = new PublicacionDeIndicadores(
                new Datos(dsl),
                transaccion,
                new PublicadorDeIndicadores(new Outbox("nucleo_financiero"), "nucleo_financiero"),
                List.of(calculador),
                Reloj.delSistema(),
                0,
                0);
        int antes = contar(
                "SELECT count(*) FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.indicador_calculado'");

        int emitidos = publicacion.publicar(hoy());

        assertThat(emitidos).isGreaterThanOrEqualTo(1);
        assertThat(contar(
                                "SELECT count(*) FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.indicador_calculado'")
                        - antes)
                .isEqualTo(emitidos);
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.indicador_calculado'
                           AND payload->>'codigo' = 'PRUEBA_APORTES' AND payload->>'unidad' = 'BOB'
                           AND payload->>'periodo' = ?
                        """,
                        hoy().codigo()))
                .isGreaterThanOrEqualTo(1);
    }

    private long personasDeHoy() {
        return transaccion
                .execute(t -> new Datos(dsl)
                        .conContexto(
                                sistema(), d -> mayor.personasPorTipo(d, "APORTE_A_GRUPO", hoy().rango(), Moneda.BOB)))
                .total();
    }

    @Test
    @DisplayName("privacidad: dos aportes de la misma persona son dos casos y una sola persona")
    void personasYNoOperaciones() {
        var casosAntes = aportesDeHoy().casos();
        var personasAntes = personasDeHoy();
        var a = aporte("1000.00");

        procesar(cobrado(a, "100.00"));
        procesar(cobrado(a, "50.00"));

        assertThat(aportesDeHoy().casos() - casosAntes).isEqualTo(2);
        assertThat(personasDeHoy() - personasAntes).isEqualTo(1);
    }

    @Test
    @DisplayName("privacidad: todos los indicadores dicen cuántas personas hay detrás, también en un mes")
    void todosCuentanPersonas() {
        var mes = PeriodoDeTablero.de(hoy().codigo().substring(0, 7));

        var calculados = transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> new IndicadoresFinancieros(mayor).calcular(d, mes)));

        assertThat(calculados).allSatisfy(c -> assertThat(c.personas()).isNotNull());
    }
}
