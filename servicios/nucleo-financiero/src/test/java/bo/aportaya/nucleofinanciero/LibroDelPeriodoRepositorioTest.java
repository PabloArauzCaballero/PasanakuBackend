package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDelPeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H4.S5.M1 · la lectura de servicio del libro de un periodo contra PostgreSQL real. Los asientos se escriben como los
 * escribe el libro (asiento CONFIRMADO con sus dos patas, que el trigger de partida doble acepta) y se leen con la
 * identidad {@code SERVICIO_ERP}. Tres niveles: correcto (totales y saldos con el signo de la naturaleza), limite
 * (periodo sin asientos; dos monedas que NO se suman) e invalido (sin identidad de servicio; cuentas inexistentes).
 */
class LibroDelPeriodoRepositorioTest extends BaseDeBilletera {

    private static final AtomicLong NUMERO = new AtomicLong(System.nanoTime() % 1_000_000_000L);

    private final ConsultarLibroDelPeriodo consulta = new ConsultarLibroDelPeriodo(
            new Datos(dsl),
            new LibroDelPeriodoRepositorio(),
            new bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio());

    private UUID periodo;

    @BeforeEach
    void periodo() {
        UUID ejercicio = UUID.randomUUID();
        // Un anio que no choque con otras pruebas: el periodo es de erp, aca solo hace falta su id.
        int anio = 2400 + (int) (NUMERO.incrementAndGet() % 500);
        dslFixtura.execute(
                "INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado) VALUES (?, ?, ?, ?, 'ABIERTO')",
                ejercicio,
                (short) anio,
                java.time.LocalDate.of(anio, 1, 1),
                java.time.LocalDate.of(anio, 12, 31));
        periodo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado)
                VALUES (?, ?, 1, ?, ?, 'ABIERTO')
                """,
                periodo,
                ejercicio,
                java.time.LocalDate.of(anio, 1, 1),
                java.time.LocalDate.of(anio, 1, 31));
    }

    private static ContextoSesion erp() {
        return ContextoSesion.de(
                UUID.randomUUID(), "SERVICIO_ERP", new Traza(UUID.randomUUID().toString()));
    }

    private void asiento(UUID debe, UUID haber, String monto, String moneda) {
        UUID id = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var t = org.jooq.impl.DSL.using(config);
            t.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, numero, fecha, glosa, origen_tipo, origen_id, periodo_contable_id, estado)
                    VALUES (?, ?, current_date, 'Asiento de prueba', 'AJUSTE', gen_random_uuid(), ?, 'CONFIRMADO')
                    """,
                    id,
                    NUMERO.incrementAndGet(),
                    periodo);
            for (var pata : List.of(new Object[] {debe, monto, "0"}, new Object[] {haber, "0", monto})) {
                t.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?::numeric, ?::numeric, ?, 'Pata de prueba')
                        """,
                        id,
                        pata[0],
                        pata[1],
                        pata[2],
                        moneda);
            }
        });
    }

    private String codigo() {
        return "T" + (NUMERO.incrementAndGet() % 10_000_000);
    }

    @Test
    @DisplayName("correcto: debe y haber del periodo, y el saldo de cada cuenta con el signo de su naturaleza")
    void totalesYSaldos() {
        String caja = codigo();
        String aportes = codigo();
        UUID activo = contable.cuentaDeMovimiento(caja, "ACTIVO", "DEUDORA");
        UUID pasivo = contable.cuentaDeMovimiento(aportes, "PASIVO", "ACREEDORA");
        asiento(activo, pasivo, "1500.00", "BOB");
        asiento(activo, pasivo, "250.50", "BOB");

        var salida = transaccion.execute(t -> consulta.saldos(periodo, erp()));

        assertThat(salida.totales()).singleElement().satisfies(t -> {
            assertThat(t.moneda()).isEqualTo("BOB");
            assertThat(t.debe()).isEqualByComparingTo("1750.50");
            assertThat(t.haber()).isEqualByComparingTo("1750.50");
        });
        assertThat(salida.saldos())
                .extracting(
                        ConsultarLibroDelPeriodo.Saldo::codigo, s -> s.saldo().toPlainString())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(caja, "1750.50"),
                        org.assertj.core.groups.Tuple.tuple(aportes, "1750.50"));
    }

    @Test
    @DisplayName("limite: un periodo sin asientos da listas vacias; dos monedas dan dos totales, nunca una suma")
    void vacioYDosMonedas() {
        var vacio = transaccion.execute(t -> consulta.saldos(periodo, erp()));
        assertThat(vacio.totales()).isEmpty();
        assertThat(vacio.saldos()).isEmpty();

        UUID cajaBob = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA", "BOB");
        UUID pasivoBob = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA", "BOB");
        UUID cajaUsd = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA", "USD");
        UUID pasivoUsd = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA", "USD");
        asiento(cajaBob, pasivoBob, "700.00", "BOB");
        asiento(cajaUsd, pasivoUsd, "100.00", "USD");

        var dos = transaccion.execute(t -> consulta.saldos(periodo, erp()));
        assertThat(dos.totales())
                .extracting(
                        ConsultarLibroDelPeriodo.Total::moneda, t -> t.debe().toPlainString())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("BOB", "700.00"),
                        org.assertj.core.groups.Tuple.tuple("USD", "100.00"));
    }

    @Test
    @DisplayName(
            "invalido: sin identidad SERVICIO_ERP no se lee; una cuenta inexistente no aparece; la sumarizadora se marca")
    void invalidos() {
        assertThatThrownBy(() -> transaccion.execute(t -> consulta.saldos(periodo, contextoDe(UUID.randomUUID()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("SERVICIO_ERP");
        assertThatThrownBy(() -> transaccion.execute(t -> consulta.saldos(
                        periodo,
                        ContextoSesion.de(
                                UUID.randomUUID(),
                                "SERVICIO_CUMPLIMIENTO",
                                new Traza(UUID.randomUUID().toString())))))
                .isInstanceOf(ErrorDeNegocio.class);

        UUID movimiento = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA");
        UUID sumarizadora = contable.cuentaSumarizadora(codigo());
        var cuentas =
                transaccion.execute(t -> consulta.cuentas(List.of(movimiento, sumarizadora, UUID.randomUUID()), erp()));
        assertThat(cuentas)
                .extracting(ConsultarLibroDelPeriodo.Cuenta::id, ConsultarLibroDelPeriodo.Cuenta::esCuentaDeMovimiento)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(movimiento, true),
                        org.assertj.core.groups.Tuple.tuple(sumarizadora, false));
    }
}
