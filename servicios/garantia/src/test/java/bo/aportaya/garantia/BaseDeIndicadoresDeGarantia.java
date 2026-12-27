package bo.aportaya.garantia;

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
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/**
 * Lo que comparten las pruebas de los tableros de garantia: coberturas y abonos, y el calculador. El contenedor se comparte: se
 * mide el DELTA de cada prueba.
 */
abstract class BaseDeIndicadoresDeGarantia extends BaseDeGarantia {

    protected final IndicadoresDeGarantiaRepositorio repositorio = new IndicadoresDeGarantiaRepositorio();
    protected final IndicadoresDeGarantia calculador = new IndicadoresDeGarantia(repositorio);

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/La_Paz"));
    }

    protected static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Lo cubierto hoy en bolivianos (los fondos de {@link #cubrir} son en BOB); cero si no hay nada. */
    protected IndicadoresDeGarantiaRepositorio.Suma cubiertoHoy() {
        List<IndicadoresDeGarantiaRepositorio.Suma> sumas = transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> repositorio.cubierto(d, hoy(), hoy())));
        return sumas.stream()
                .filter(s -> s.moneda() == Moneda.BOB)
                .findFirst()
                .orElse(new IndicadoresDeGarantiaRepositorio.Suma(Moneda.BOB, BigDecimal.ZERO, 0));
    }

    protected List<bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado> calcular(String periodo) {
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema(), d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    /** Un expediente de Bs 500 y un fondo con saldo; la cobertura queda aplicada o solo como intento rechazado. */
    protected void cubrir(String saldo, boolean aplicada) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), saldo);
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), saldo, saldo);
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + SufijoUnico.nuevo(),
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

    /**
     * R7-21 · una cobertura aplicada en {@code dia}, en un fondo de la moneda pedida, con su deuda y un abono que la
     * recupera en parte. Todo en un dia futuro propio: los flujos del dia los mide solo esta prueba, y el acumulado de
     * hoy, que miden las demas, no los ve. Datos sinteticos.
     */
    protected void cubrirYRecuperarEn(Moneda moneda, String cubierto, String recuperado, LocalDate dia) {
        cubrirYRecuperarEn(moneda, cubierto, recuperado, dia, null);
    }

    protected void cubrirYRecuperarEn(
            Moneda moneda, String cubierto, String recuperado, LocalDate dia, LocalDate revertido) {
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
                        "EXP-" + SufijoUnico.nuevo(),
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
                     clave_idempotencia, revertido_en)
                SELECT gen_random_uuid(), d.id, ?, 'PAGO_VOLUNTARIO', ?, 0, d.saldo_actual - ?, ?::timestamptz,
                       'fixtura-abono-' || gen_random_uuid(), CAST(? AS date)::timestamp AT TIME ZONE 'America/La_Paz'
                  FROM garantia.deuda_participante d WHERE d.cobertura_id = ?
                """,
                new BigDecimal(recuperado),
                new BigDecimal(recuperado),
                new BigDecimal(recuperado),
                instante,
                revertido,
                cobertura);
    }
}
