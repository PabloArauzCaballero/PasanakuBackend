package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F4.L5.M52 · la lectura de servicio de los hechos de un grupo contra PostgreSQL real. Los asientos se escriben como los
 * escribe el libro (CONFIRMADO con sus dos patas, que el trigger de partida doble acepta) y se leen con la identidad
 * {@code SERVICIO_TRANSPARENCIA}. Tres niveles: correcto (un hecho por asiento, con el debe y el haber por moneda);
 * limite (el intervalo es [desde, hasta): el borde superior es del periodo siguiente; un borrador no es un hecho; un
 * asiento de otro grupo no entra; dos monedas son dos asientos y dos hechos (R-AUD-12), nunca una suma); invalido (sin identidad de
 * servicio, periodo invertido o de mas de 366 dias).
 */
class HechosDelGrupoRepositorioTest extends BaseDeBilletera {

    private static final AtomicLong NUMERO = new AtomicLong(System.nanoTime() % 1_000_000_000L);
    private static final OffsetDateTime DESDE = OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
    private static final OffsetDateTime HASTA = DESDE.plusDays(30);

    /** El codigo bajo prueba entra con el rol de su servicio (ADR-093); las fixturas, como dueno. */
    private static final javax.sql.DataSource SERVICIO = ComoElServicio.conRol("svc_nucleo_financiero");

    private final TransactionTemplate comoServicio =
            new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));
    private final ConsultarHechosDelGrupo consulta = new ConsultarHechosDelGrupo(
            new Datos(DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES)),
            new HechosDelGrupoRepositorio());

    private static ContextoSesion transparencia() {
        return ContextoSesion.de(
                UUID.randomUUID(),
                "SERVICIO_TRANSPARENCIA",
                new Traza(UUID.randomUUID().toString()));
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
            var t = DSL.using(config);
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

    @Test
    @DisplayName("correcto: un hecho por asiento, en orden de numero, con debe y haber de su moneda")
    void unHechoPorAsiento() {
        UUID grupo = grupo();
        UUID caja = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA");
        UUID pasivo = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA");
        UUID primero = asiento(grupo, DESDE.plusDays(1), "CONFIRMADO", caja, pasivo, "500.00", "BOB");
        UUID segundo = asiento(grupo, DESDE.plusDays(2), "CONFIRMADO", caja, pasivo, "20.50", "BOB");

        var hechos = comoServicio.execute(t -> consulta.de(grupo, DESDE, HASTA, transparencia()));

        assertThat(hechos).extracting(ConsultarHechosDelGrupo.Asiento::id).containsExactly(primero, segundo);
        assertThat(hechos.get(0).porMoneda()).singleElement().satisfies(p -> {
            assertThat(p.moneda()).isEqualTo("BOB");
            assertThat(p.debe()).isEqualByComparingTo("500.00");
            assertThat(p.haber()).isEqualByComparingTo("500.00");
        });
        assertThat(hechos.get(1).estado()).isEqualTo("CONFIRMADO");
    }

    @Test
    @DisplayName(
            "limite: [desde, hasta) excluye el borde superior; un borrador, un asiento de otro grupo y uno de origen no sellable (AJUSTE, COMISION) no son hechos")
    void bordesBorradorYOtroGrupo() {
        UUID grupo = grupo();
        UUID caja = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA");
        UUID pasivo = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA");
        UUID enElBordeInferior = asiento(grupo, DESDE, "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, HASTA, "CONFIRMADO", caja, pasivo, "2.00", "BOB");
        asiento(grupo, DESDE.plusDays(3), "BORRADOR", caja, pasivo, "3.00", "BOB");
        asiento(grupo(), DESDE.plusDays(3), "CONFIRMADO", caja, pasivo, "4.00", "BOB");
        UUID contra = asiento(grupo, DESDE.plusDays(40), "CONFIRMADO", caja, pasivo, "5.00", "BOB");
        // AJUSTE y COMISION no estan en el catalogo cerrado de registro_sellado: no son hechos sellables hoy.
        asientoDe("AJUSTE", grupo, DESDE.plusDays(6), "CONFIRMADO", null, new Pata(caja, pasivo, "6.00", "BOB"));
        asientoDe("COMISION", grupo, DESDE.plusDays(7), "CONFIRMADO", null, new Pata(caja, pasivo, "7.00", "BOB"));
        UUID reverso = asiento(grupo, DESDE.plusDays(4), "REVERSADO", contra, new Pata(caja, pasivo, "5.00", "BOB"));

        var hechos = comoServicio.execute(t -> consulta.de(grupo, DESDE, HASTA, transparencia()));

        assertThat(hechos).extracting(ConsultarHechosDelGrupo.Asiento::id).containsExactly(enElBordeInferior, reverso);
    }

    @Test
    @DisplayName("limite: sin asientos la lista es vacia; dos monedas son dos hechos, nunca una suma")
    void vacioYDosMonedas() {
        UUID grupo = grupo();
        List<ConsultarHechosDelGrupo.Asiento> ninguno =
                comoServicio.execute(t -> consulta.de(grupo, DESDE, HASTA, transparencia()));
        assertThat(ninguno).isEmpty();

        UUID cajaBob = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA", "BOB");
        UUID pasivoBob = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA", "BOB");
        UUID cajaUsd = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA", "USD");
        UUID pasivoUsd = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA", "USD");
        // R-AUD-12: un asiento no mezcla monedas, asi que dos monedas son dos asientos y dos hechos.
        asiento(grupo, DESDE.plusDays(1), "CONFIRMADO", cajaBob, pasivoBob, "700.00", "BOB");
        asiento(grupo, DESDE.plusDays(2), "CONFIRMADO", cajaUsd, pasivoUsd, "100.00", "USD");

        var hechos = comoServicio.execute(t -> consulta.de(grupo, DESDE, HASTA, transparencia()));

        assertThat(hechos).hasSize(2);
        assertThat(hechos)
                .extracting(
                        h -> h.porMoneda().get(0).moneda(),
                        h -> h.porMoneda().get(0).debe().toPlainString())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("BOB", "700.00"),
                        org.assertj.core.groups.Tuple.tuple("USD", "100.00"));
    }

    @Test
    @DisplayName("invalido: otra identidad de servicio, periodo invertido o de mas de 366 dias se rechazan")
    void rechazos() {
        UUID grupo = UUID.randomUUID();
        var erp = ContextoSesion.de(
                UUID.randomUUID(), "SERVICIO_ERP", new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() -> comoServicio.execute(t -> consulta.de(grupo, DESDE, HASTA, erp)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("SERVICIO_TRANSPARENCIA");
        assertThatThrownBy(() -> comoServicio.execute(t -> consulta.de(grupo, HASTA, DESDE, transparencia())))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() ->
                        comoServicio.execute(t -> consulta.de(grupo, DESDE, DESDE.plusDays(367), transparencia())))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("primer hecho: el mas viejo de los sellables; vacio sin asientos; otra identidad se rechaza")
    void primero() {
        UUID grupo = grupo();
        Optional<OffsetDateTime> ninguno = comoServicio.execute(t -> consulta.primero(grupo, transparencia()));
        assertThat(ninguno).isEmpty();
        UUID caja = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA");
        UUID pasivo = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA");
        asiento(grupo, DESDE.plusDays(5), "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, DESDE.plusDays(2), "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, DESDE.plusDays(1), "BORRADOR", caja, pasivo, "1.00", "BOB");
        asientoDe("AJUSTE", grupo, DESDE, "CONFIRMADO", null, new Pata(caja, pasivo, "1.00", "BOB"));
        asiento(grupo(), DESDE.minusDays(9), "CONFIRMADO", caja, pasivo, "1.00", "BOB");

        Optional<OffsetDateTime> primero = comoServicio.execute(t -> consulta.primero(grupo, transparencia()));
        assertThat(primero).hasValueSatisfying(f -> assertThat(f.toInstant())
                .isEqualTo(DESDE.plusDays(2).toInstant()));
        var erp = ContextoSesion.de(
                UUID.randomUUID(), "SERVICIO_ERP", new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() -> comoServicio.execute(t -> consulta.primero(grupo, erp)))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("conteo por grupo: solo sellables anteriores al corte, por grupo ascendente y a partir del cursor")
    void porGrupo() {
        UUID grupo = grupo();
        UUID caja = contable.cuentaDeMovimiento(codigo(), "ACTIVO", "DEUDORA");
        UUID pasivo = contable.cuentaDeMovimiento(codigo(), "PASIVO", "ACREEDORA");
        asiento(grupo, DESDE, "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, DESDE.plusDays(1), "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, DESDE.plusDays(2), "CONFIRMADO", caja, pasivo, "1.00", "BOB");
        asiento(grupo, DESDE, "BORRADOR", caja, pasivo, "1.00", "BOB");
        asientoDe("AJUSTE", grupo, DESDE, "CONFIRMADO", null, new Pata(caja, pasivo, "1.00", "BOB"));
        var corte = DESDE.plusDays(2);

        List<ConsultarHechosDelGrupo.Conteo> todos =
                comoServicio.execute(t -> consulta.porGrupo(corte, Optional.empty(), 500, transparencia()));
        assertThat(todos).contains(new ConsultarHechosDelGrupo.Conteo(grupo, 2));
        assertThat(todos).extracting(c -> c.grupoId().toString()).isSorted();
        List<ConsultarHechosDelGrupo.Conteo> despues =
                comoServicio.execute(t -> consulta.porGrupo(corte, Optional.of(grupo), 500, transparencia()));
        assertThat(despues).extracting(ConsultarHechosDelGrupo.Conteo::grupoId).allSatisfy(g -> assertThat(g.toString())
                .isGreaterThan(grupo.toString()));
        var erp = ContextoSesion.de(
                UUID.randomUUID(), "SERVICIO_ERP", new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() -> comoServicio.execute(t -> consulta.porGrupo(corte, Optional.empty(), 1, erp)))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
