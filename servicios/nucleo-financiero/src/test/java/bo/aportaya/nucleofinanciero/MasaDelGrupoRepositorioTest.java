package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.MasaDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-67 (dec8, decision de Pablo 2026-12-10) · la MASA de un grupo SUMADA DESDE EL MAYOR (regla 91.1.5), contra
 * PostgreSQL real y con la identidad {@code SERVICIO_GARANTIA}: haber menos debe de las cuentas logicas {@code SALDO_GRUPOS}
 * y {@code POZO_GRUPO} (aqui con codigos de prueba), sin tocar la billetera. Los asientos se escriben como los escribe el
 * libro (con sus dos patas, que el trigger de partida doble acepta). Correcto (el aporte suma, lo desembolsado resta);
 * limite (un borrador no cuenta, el contra-asiento de una reversa deja la masa en cero, otro grupo no se mezcla, un grupo
 * sin asientos es 0.00, una moneda con una sola cuenta mapeada o sin mapeo no se informa); invalido (otra identidad).
 */
class MasaDelGrupoRepositorioTest extends BaseDeBilletera {

    private static final AtomicLong NUMERO = new AtomicLong(System.nanoTime() % 1_000_000_000L);
    private static final OffsetDateTime DESDE = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime HASTA = DESDE.plusDays(30);

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private ConsultarMasaDelGrupo consulta(CuentasLogicas cuentas) {
        return new ConsultarMasaDelGrupo(new Datos(dsl), new MasaDelGrupoRepositorio(), cuentas);
    }

    /** Un grupo real: asiento_contable.grupo_id es clave foranea (los asientos son append-only, el grupo queda). */
    private UUID grupo() {
        UUID grupo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.grupo
                    (id, codigo_publico, nombre, monto_aporte, moneda, periodicidad, dia_cobro,
                     num_periodos, cupos_totales, cupos_ocupados, fecha_inicio, fecha_fin_estimada,
                     estado, tipo_conformacion, modalidad_turnos, visibilidad, es_autogestionado,
                     requiere_kyc_minimo, reputacion_minima, dias_gracia, aplica_recargo_mora,
                     usa_fondo_garantia, porcentaje_fondo_garantia, quorum_decisiones)
                VALUES (?, ?, 'Grupo de prueba', 500.00, 'BOB', 'MENSUAL', 5, 3, 3, 1,
                        current_date, current_date + 90, 'ACTIVO', 'MANUAL_POR_INVITACION', 'SORTEO_ALEATORIO', 'PRIVADO',
                        true, 'BASICO', 0, 3, true, false, 0, 0.600)
                """,
                grupo,
                "GRP-" + grupo.toString().substring(0, 8));
        // Los asientos del grupo son append-only: la limpieza comun de las pruebas (limpiarBilleteras) solo conserva
        // los
        // grupos que tienen una billetera, y borrar uno con asientos dispara un UPDATE que R-AUD-01 rechaza. Con la
        // billetera GRUPO el grupo queda retenido, igual que los de ConsumoDeAportes, y no rompe a las demas clases.
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado, nivel_debida_diligencia,
                     saldo_disponible, saldo_retenido, permite_saldo_negativo, fecha_apertura, version, grupo_id)
                VALUES (gen_random_uuid(), ?, 'GRUPO', ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, false, now(), 0, ?)
                """,
                "GRP-" + grupo.toString().substring(0, 12),
                fixtura.politica(),
                grupo);
        return grupo;
    }

    private String codigo() {
        return "H" + (NUMERO.incrementAndGet() % 10_000_000);
    }

    /** Una pata del asiento: cuenta de la deuda, cuenta del haber, monto y moneda (dos movimientos). */
    private record Pata(UUID debe, UUID haber, String monto, String moneda) {}

    private UUID asiento(
            UUID grupo, OffsetDateTime fecha, String estado, UUID debe, UUID haber, String monto, String moneda) {
        return asiento(grupo, fecha, estado, null, new Pata(debe, haber, monto, moneda));
    }

    private UUID asiento(UUID grupo, OffsetDateTime fecha, String estado, UUID reversa, Pata... patas) {
        return asientoDe("PAGO", grupo, fecha, estado, reversa, patas);
    }

    private UUID asientoDe(
            String origen, UUID grupo, OffsetDateTime fecha, String estado, UUID reversa, Pata... patas) {
        UUID id = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var t = org.jooq.impl.DSL.using(config);
            t.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, numero, fecha, glosa, origen_tipo, origen_id, grupo_id, estado, asiento_reversa_id)
                    VALUES (?, ?, ?::timestamptz, 'Asiento de prueba', ?, gen_random_uuid(), ?, ?, ?)
                    """,
                    id,
                    NUMERO.incrementAndGet(),
                    fecha.toString(),
                    origen,
                    grupo,
                    estado,
                    reversa);
            for (var pata : patas) {
                for (var linea : List.of(
                        new Object[] {pata.debe(), pata.monto(), "0"},
                        new Object[] {pata.haber(), "0", pata.monto()})) {
                    t.execute(
                            """
                            INSERT INTO nucleo_financiero.movimiento_contable
                                (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                            VALUES (gen_random_uuid(), ?, ?, ?::numeric, ?::numeric, ?, 'Pata de prueba')
                            """,
                            id,
                            linea[0],
                            linea[1],
                            linea[2],
                            pata.moneda());
                }
            }
        });
        return id;
    }

    private static final OffsetDateTime HOY = OffsetDateTime.of(2026, 12, 5, 12, 0, 0, 0, ZoneOffset.UTC);

    private record Cuentas(UUID saldoGrupos, UUID pozo, UUID caja, CuentasLogicas mapa) {}

    private Cuentas cuentas() {
        String saldo = codigo() + "G";
        String pozo = codigo() + "P";
        UUID idSaldo = contable.cuentaDeMovimiento(saldo, "PASIVO", "ACREEDORA");
        UUID idPozo = contable.cuentaDeMovimiento(pozo, "PASIVO", "ACREEDORA");
        UUID caja = contable.cuentaDeMovimiento(codigo() + "C", "ACTIVO", "DEUDORA");
        CuentasLogicas mapa = (logica, moneda) -> moneda != Moneda.BOB
                ? Optional.empty()
                : Optional.ofNullable(
                        switch (logica) {
                            case "SALDO_GRUPOS" -> saldo;
                            case "POZO_GRUPO" -> pozo;
                            default -> null;
                        });
        return new Cuentas(idSaldo, idPozo, caja, mapa);
    }

    private java.util.List<ConsultarMasaDelGrupo.PorMoneda> masa(Cuentas c, UUID grupo) {
        return transaccion.execute(t -> consulta(c.mapa()).de(grupo, como("SERVICIO_GARANTIA")));
    }

    private List<ConsultarMasaDelGrupo.PorMoneda> conMapa(CuentasLogicas mapa, UUID grupo) {
        return transaccion.execute(t -> consulta(mapa).de(grupo, como("SERVICIO_GARANTIA")));
    }

    @Test
    @DisplayName(
            "correcto: el aporte cobrado suma (haber de SALDO_GRUPOS) y lo desembolsado resta (debe de POZO_GRUPO)")
    void sumaDelMayor() {
        var c = cuentas();
        UUID grupo = grupo();
        asiento(grupo, HOY, "CONFIRMADO", c.caja(), c.saldoGrupos(), "6000.00", "BOB");
        asiento(grupo, HOY.plusDays(1), "CONFIRMADO", c.pozo(), c.caja(), "1000.00", "BOB");

        var salida = masa(c, grupo);

        assertThat(salida).hasSize(1);
        assertThat(salida.get(0).moneda()).isEqualTo("BOB");
        assertThat(salida.get(0).masa()).isEqualByComparingTo("5000.00");
    }

    @Test
    @DisplayName(
            "limite: un borrador no cuenta, la reversa (contra-asiento) deja la masa en cero y otro grupo no se mezcla")
    void borradorReversaYOtroGrupo() {
        var c = cuentas();
        UUID grupo = grupo();
        UUID otro = grupo();
        asiento(grupo, HOY, "BORRADOR", c.caja(), c.saldoGrupos(), "999.00", "BOB");
        UUID original = asiento(grupo, HOY, "CONFIRMADO", c.caja(), c.saldoGrupos(), "300.00", "BOB");
        // el contra-asiento: mismo importe con el signo contrario, enlazado al original (regla 91.1.3)
        asiento(grupo, HOY.plusDays(1), "REVERSADO", original, new Pata(c.saldoGrupos(), c.caja(), "300.00", "BOB"));
        asiento(otro, HOY, "CONFIRMADO", c.caja(), c.saldoGrupos(), "777.00", "BOB");

        assertThat(masa(c, grupo).get(0).masa())
                .as("300 aportados y 300 revertidos; el borrador y el otro grupo no suman")
                .isEqualByComparingTo("0.00");
        assertThat(masa(c, otro).get(0).masa()).isEqualByComparingTo("777.00");
    }

    @Test
    @DisplayName(
            "limite: un grupo sin asientos es masa 0.00 (cero, no vacio); sin mapeo completo la moneda no se informa")
    void sinAsientosYSinMapeo() {
        var c = cuentas();
        UUID grupo = grupo();

        assertThat(masa(c, grupo)).hasSize(1);
        assertThat(masa(c, grupo).get(0).masa()).isEqualByComparingTo(BigDecimal.ZERO);

        CuentasLogicas soloUna = (logica, moneda) ->
                "SALDO_GRUPOS".equals(logica) && moneda == Moneda.BOB ? Optional.of("2.1.02") : Optional.empty();
        assertThat(conMapa(soloUna, grupo))
                .as("con una sola cuenta mapeada la masa quedaria sobreestimada: no se informa")
                .isEmpty();
        CuentasLogicas ninguna = (logica, moneda) -> Optional.empty();
        assertThat(conMapa(ninguna, grupo)).isEmpty();
    }

    @Test
    @DisplayName("invalido: cualquier identidad que no sea SERVICIO_GARANTIA se rechaza sin leer el mayor")
    void otraIdentidad() {
        var c = cuentas();
        UUID grupo = grupo();
        for (String rol : new String[] {"SERVICIO_TRANSPARENCIA", "SERVICIO_ERP", "PARTICIPANTE", "CONTABILIDAD"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta(c.mapa()).de(grupo, como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_GARANTIA");
        }
    }
}
