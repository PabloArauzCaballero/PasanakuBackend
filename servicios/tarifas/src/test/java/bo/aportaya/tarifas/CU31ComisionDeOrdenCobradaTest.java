package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.OrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.Resultado;
import bo.aportaya.tarifas.infraestructura.CotizacionRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 (D21) · la comision de Pasanaku que viajo en el QR de un aporte, DEVENGADA Y ASENTADA APARTE, contra PostgreSQL
 * real y el CU-30/CU-31 REALES (no dobles): lo que `aportes` pide a `tarifas` (cotizar la cuota) y lo que `tarifas` hace
 * cuando `aportes` avisa que el QR se pago ({@code aportes.comision_de_orden_cobrada}). El productor del aviso es un doble
 * declarado: aca se arma el evento a mano con el contenido del pacto. Tres niveles (regla 65): correcto, limite e invalido.
 *
 * <p>Regla 91: decimales exactos, un solo efecto por orden (idempotencia), el asiento propuesto CUADRA (debe = haber), el
 * importe del evento no se fia (se compara con el de la cotizacion) y no existen descuento ni exencion (D21).
 */
class CU31ComisionDeOrdenCobradaTest extends BaseDeTarifas {

    private DevengarComisionDeOrdenCobrada consumidor;

    private final List<UUID> misGrupos = new java.util.ArrayList<>();

    @AfterEach
    void limpiar() {
        // El devengo y su cargo son append-only (R-AUD-01) y cuelgan del grupo: limpiar la base DE PRUEBA exige
        // saltearse esa
        // barrera, solo aca y como superusuario (replica desactiva los triggers dentro de esta unica sentencia), igual
        // que
        // FixturaDeAportes. Se borra solo lo de los grupos de esta prueba.
        for (UUID grupo : misGrupos) {
            dsl.execute(
                    """
                    DO $$ BEGIN SET LOCAL session_replication_role = replica;
                      DELETE FROM tarifas.cargo_comision WHERE devengo_id IN (SELECT id FROM tarifas.devengo_comision WHERE grupo_id = '%s');
                      DELETE FROM tarifas.devengo_comision WHERE grupo_id = '%s'; END $$"""
                            .formatted(grupo, grupo));
        }
        misGrupos.clear();
        fixtura.limpiar();
    }

    private DevengarComisionDeOrdenCobrada consumidor() {
        if (consumidor == null) {
            consumidor = new DevengarComisionDeOrdenCobrada(new Datos(dsl), new CotizacionRepositorio(), devengoCU);
        }
        return consumidor;
    }

    private static String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    /** Un tarifario con UN concepto porcentual sobre el hecho del aporte: 2,50 % (SINTETICO de prueba) mas IVA encima. */
    private record Caso(String codigoTarifario, String hecho, UUID usuario, UUID grupo, ContextoSesion ctx) {}

    private Caso caso() {
        String codigoTarifario = "TAR-" + corto();
        String hecho = "APORTE-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigoTarifario);
        UUID hechoId = fixtura.hechoGenerador(hecho);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hechoId,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-APORTE",
                "0.0250",
                null,
                null,
                true,
                false,
                "PLATAFORMA_ASUME");
        if (contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'") == 0) {
            facturacion.impuesto("IVA", "0.13");
        }
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID grupo = escenario.grupo();
        misGrupos.add(grupo);
        return new Caso(codigoTarifario, hecho, usuario, grupo, contextoDe(usuario));
    }

    /** Lo que hace aportes al armar la orden: cotizar la CUOTA (sin descuento ni segmento) contra el periodo. */
    private SalidaCotizacion cotizarComoAportes(Caso c, String cuota, String clave) {
        return transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        clave,
                        c.codigoTarifario(),
                        c.hecho(),
                        "PERIODO",
                        UUID.randomUUID(),
                        bob(cuota),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()),
                c.ctx()));
    }

    private OrdenCobrada cobrada(Caso c, SalidaCotizacion cot, UUID evento, UUID orden, OffsetDateTime cobradoEn) {
        return new OrdenCobrada(
                evento,
                UUID.randomUUID(),
                orden,
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                cot.montoTotal(),
                cobradoEn);
    }

    private Resultado procesar(OrdenCobrada o) {
        return transaccion.execute(t -> consumidor().procesar(o));
    }

    private int devengosDe(UUID cotizacion) {
        return contar("SELECT count(*)::int FROM tarifas.devengo_comision WHERE cotizacion_id = ?", cotizacion);
    }

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName(
            "cuadre · correcto: el cobro del QR devenga la comision contra la cotizacion vista, anota el cobro y propone el asiento que CUADRA")
    void devengaYAsientaAparte() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-1");
        // 2,50 % de 500.00 = 12.50 exactos; el IVA se suma encima y la suma es exacta.
        assertThat(cot.montoComision()).isEqualByComparingTo(bob("12.50"));
        assertThat(cot.montoComision().mas(cot.montoImpuesto())).isEqualByComparingTo(cot.montoTotal());
        UUID orden = UUID.randomUUID();
        var evento =
                cobrada(c, cot, UUID.randomUUID(), orden, OffsetDateTime.now().minusSeconds(5));

        assertThat(procesar(evento)).isEqualTo(Resultado.DEVENGADA);

        var devengo = dsl.fetchOne(
                """
                SELECT id, estado, monto_base, monto_comision, monto_descuento, monto_impuesto, monto_total, moneda,
                       referencia_tipo, referencia_id, usuario_obligado_id, grupo_id, clave_idempotencia
                  FROM tarifas.devengo_comision WHERE cotizacion_id = ?
                """,
                cot.cotizacionId());
        assertThat(devengo.get("estado")).isEqualTo("DEVENGADO");
        assertThat(devengo.get("monto_base", BigDecimal.class)).isEqualByComparingTo("500.00");
        assertThat(devengo.get("monto_comision", BigDecimal.class)).isEqualByComparingTo("12.50");
        assertThat(devengo.get("monto_descuento", BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(devengo.get("monto_total", BigDecimal.class))
                .isEqualByComparingTo(cot.montoTotal().monto());
        assertThat(devengo.get("moneda")).isEqualTo("BOB");
        assertThat(devengo.get("referencia_tipo")).isEqualTo("PAGO");
        assertThat(devengo.get("referencia_id", UUID.class)).isEqualTo(evento.pagoId());
        assertThat(devengo.get("usuario_obligado_id", UUID.class)).isEqualTo(c.usuario());
        assertThat(devengo.get("clave_idempotencia")).isEqualTo("orden:" + orden + ":comision");
        // El cobro ya entro con el QR: un cargo COBRADO por el total, via OBLIGACION_DE_APORTE.
        var cargo = dsl.fetchOne(
                "SELECT forma_cobro, estado, monto_cobrado FROM tarifas.cargo_comision WHERE devengo_id = ?",
                devengo.get("id", UUID.class));
        assertThat(cargo.get("forma_cobro")).isEqualTo("OBLIGACION_DE_APORTE");
        assertThat(cargo.get("estado")).isEqualTo("COBRADO");
        assertThat(cargo.get("monto_cobrado", BigDecimal.class))
                .isEqualByComparingTo(cot.montoTotal().monto());

        // El asiento propuesto (lo registra nucleo-financiero una sola vez): D por cobrar = H ingreso + H impuesto.
        var partidas = dsl.fetch(
                """
                SELECT p->>'cuenta' AS cuenta, p->>'cuentaCodigo' AS codigo, (p->>'debe')::numeric AS debe, (p->>'haber')::numeric AS haber
                  FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                 WHERE e.agregado_id = ? AND e.tipo = 'tarifas.comision_devengada'
                 ORDER BY p->>'cuenta'
                """,
                devengo.get("id", UUID.class));
        assertThat(partidas).hasSize(3);
        // Evidencia (regla 91.6.1): el asiento propuesto, partida por partida, con su suma.
        partidas.forEach(r -> System.out.println("EVIDENCIA asiento comision · cuenta=" + r.get("cuenta") + " codigo="
                + r.get("codigo") + " debe=" + r.get("debe") + " haber=" + r.get("haber")));
        BigDecimal debe =
                partidas.stream().map(r -> r.get("debe", BigDecimal.class)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal haber =
                partidas.stream().map(r -> r.get("haber", BigDecimal.class)).reduce(BigDecimal.ZERO, BigDecimal::add);
        System.out.println("EVIDENCIA asiento comision · SUMA debe=" + debe + " haber=" + haber + " cotizacion.total="
                + cot.montoTotal());
        assertThat(debe).isEqualByComparingTo(cot.montoTotal().monto()).isEqualByComparingTo(haber);
        assertThat(partidas.stream().map(r -> r.get("codigo", String.class)).toList())
                .containsExactlyInAnyOrder("1.2.01", "4.1", "2.2.01");
        // Una sola vez cada aviso.
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? AND tipo = 'tarifas.comision_devengada'",
                        devengo.get("id", UUID.class)))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? AND tipo = 'tarifas.comision_cobrada'",
                        devengo.get("id", UUID.class)))
                .isEqualTo(1);
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName(
            "reintento · límite (idempotencia): el MISMO evento dos veces es DUPLICADO; OTRO evento sobre la misma orden es YA_DEVENGADA: un devengo, un cargo, un asiento")
    void unSoloEfectoPorOrden() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-2");
        UUID orden = UUID.randomUUID();
        UUID eventoId = UUID.randomUUID();
        OffsetDateTime cuando = OffsetDateTime.now().minusSeconds(5);

        assertThat(procesar(cobrada(c, cot, eventoId, orden, cuando))).isEqualTo(Resultado.DEVENGADA);
        assertThat(procesar(cobrada(c, cot, eventoId, orden, cuando))).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(cobrada(c, cot, UUID.randomUUID(), orden, cuando))).isEqualTo(Resultado.YA_DEVENGADA);

        assertThat(devengosDe(cot.cotizacionId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.cargo_comision c JOIN tarifas.devengo_comision d ON d.id = c.devengo_id WHERE d.cotizacion_id = ?",
                        cot.cotizacionId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio e JOIN tarifas.devengo_comision d ON d.id = e.agregado_id WHERE d.cotizacion_id = ? AND e.tipo = 'tarifas.comision_devengada'",
                        cot.cotizacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre · límite: el evento llega TARDE (la cotizacion ya vencio) pero el pago fue dentro de su vigencia: se devenga; en el instante exacto del vencimiento, no")
    void valeLaVigenciaAlMomentoDelPago() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-3");
        // La cotizacion vencio hace una hora (el evento tardo en llegar): se fija su vigencia en el pasado.
        OffsetDateTime vence = OffsetDateTime.now().minusHours(1).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        dsl.execute(
                "UPDATE tarifas.cotizacion_comision SET valida_hasta = CAST(? AS timestamptz) WHERE id = ?",
                vence.toString(),
                cot.cotizacionId());

        // En el instante exacto en que vence ya no vale (VigenciaDeCotizacion): se rechaza y no queda nada.
        assertThatThrownBy(() -> procesar(cobrada(c, cot, UUID.randomUUID(), UUID.randomUUID(), vence)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("vencio");
        assertThat(devengosDe(cot.cotizacionId())).isZero();
        // Un milisegundo antes se pago con el precio vigente: se devenga aunque el evento llegue una hora despues.
        assertThat(procesar(cobrada(c, cot, UUID.randomUUID(), UUID.randomUUID(), vence.minusNanos(1_000_000))))
                .isEqualTo(Resultado.DEVENGADA);
        assertThat(devengosDe(cot.cotizacionId())).isEqualTo(1);
        // El periodo contable es el del hecho (cuando se pago), no el de hoy.
        assertThat(dsl.fetchOne(
                                "SELECT periodo_contable FROM tarifas.devengo_comision WHERE cotizacion_id = ?",
                                cot.cotizacionId())
                        .get(0, String.class))
                .isEqualTo(String.format("%04d-%02d", vence.getYear(), vence.getMonthValue()));
    }

    @Test
    @DisplayName(
            "cuadre · límite: una cuota chica (0.10) y una grande (9999999.99) dan comision y asiento exactos y cuadrados, sin perder un centavo")
    void bordesDeImporte() {
        for (String cuota : List.of("0.10", "9999999.99")) {
            Caso c = caso();
            SalidaCotizacion cot = cotizarComoAportes(c, cuota, "orden-comision:k-4-" + cuota);
            assertThat(cot.montoComision().mas(cot.montoImpuesto())).isEqualByComparingTo(cot.montoTotal());
            if (cuota.equals("0.10")) {
                // 2,50 % de 0.10 = 0.0025: al centavo (redondeo BANCARIO de la politica) la comision es 0.00 y NO hay
                // nada que cobrar ni asentar: aportes no emite linea de comision (monto_comision = 0).
                assertThat(cot.montoTotal().esCero()).isTrue();
                continue;
            }
            assertThat(procesar(cobrada(
                            c,
                            cot,
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            OffsetDateTime.now().minusSeconds(1))))
                    .isEqualTo(Resultado.DEVENGADA);
            BigDecimal debe = dsl.fetchOne(
                            """
                            SELECT sum((p->>'debe')::numeric) FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                             WHERE e.tipo = 'tarifas.comision_devengada'
                               AND e.agregado_id = (SELECT id FROM tarifas.devengo_comision WHERE cotizacion_id = ?)
                            """,
                            cot.cotizacionId())
                    .get(0, BigDecimal.class);
            BigDecimal haber = dsl.fetchOne(
                            """
                            SELECT sum((p->>'haber')::numeric) FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                             WHERE e.tipo = 'tarifas.comision_devengada'
                               AND e.agregado_id = (SELECT id FROM tarifas.devengo_comision WHERE cotizacion_id = ?)
                            """,
                            cot.cotizacionId())
                    .get(0, BigDecimal.class);
            assertThat(debe)
                    .as("cuota %s", cuota)
                    .isEqualByComparingTo(haber)
                    .isEqualByComparingTo(cot.montoTotal().monto());
        }
    }

    // ----------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "rechaza · inválido: un importe distinto del de la cotizacion, en otra moneda o una cotizacion que no existe se RECHAZA y no deja NADA (ni devengo, ni cargo, ni evento consumido)")
    void elEventoNoSeFia() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-5");
        OffsetDateTime cuando = OffsetDateTime.now().minusSeconds(5);
        UUID eventoDeMas = UUID.randomUUID();
        var deMas = new OrdenCobrada(
                eventoDeMas,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                cot.montoTotal().mas(bob("0.01")),
                cuando);
        var otraMoneda = new OrdenCobrada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                Dinero.de(cot.montoTotal().monto(), Moneda.USD),
                cuando);
        var sinCotizacion = new OrdenCobrada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                UUID.randomUUID(),
                cot.montoTotal(),
                cuando);

        assertThatThrownBy(() -> procesar(deMas))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no es el de la cotizacion");
        assertThatThrownBy(() -> procesar(otraMoneda)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> procesar(sinCotizacion))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no existe");

        assertThat(devengosDe(cot.cotizacionId())).isZero();
        // El rechazo NO marca el evento como consumido: al corregirse la causa se puede reprocesar.
        assertThat(contar("SELECT count(*)::int FROM tarifas.evento_consumido WHERE id_evento = ?", eventoDeMas))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · inválido (D21): no hay estado EXONERADO ni tabla de exenciones, y CU-31 sigue rechazando descuento y exencion total antes de escribir")
    void sinDescuentosNiExenciones() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-6");

        assertThat(dsl.fetchOne("SELECT to_regclass('tarifas.exencion_comision')::text")
                        .get(0))
                .isNull();
        String insertarExonerado =
                """
                INSERT INTO tarifas.devengo_comision
                    (id, concepto_tarifa_id, tarifario_id, usuario_obligado_id, referencia_tipo, referencia_id, monto_base,
                     monto_comision, monto_descuento, monto_impuesto, monto_total, moneda, estado, fecha_devengo,
                     periodo_contable, clave_idempotencia)
                SELECT gen_random_uuid(), concepto_tarifa_id, tarifario_id, '%s', 'PAGO', gen_random_uuid(), 100, 1, 0, 0, 1,
                       'BOB', 'EXONERADO', now(), '2026-12', 'exonerado-' || gen_random_uuid()
                  FROM tarifas.cotizacion_comision WHERE id = '%s'
                """
                        .formatted(c.usuario(), cot.cotizacionId());
        assertThat(rechazaLaBase(insertarExonerado)).contains("ck_devengo_comision_estado");

        for (boolean exento : new boolean[] {true, false}) {
            var entrada = new bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo(
                    "d21-" + exento,
                    cot.cotizacionId(),
                    UUID.randomUUID(),
                    "PAGO",
                    UUID.randomUUID(),
                    c.usuario(),
                    Optional.empty(),
                    exento ? bob("0.00") : bob("1.00"),
                    exento);
            assertThatThrownBy(() -> transaccion.execute(t -> devengoCU.devengar(entrada, c.ctx())))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("no admite descuentos ni exenciones");
        }
        assertThat(devengosDe(cot.cotizacionId())).isZero();
    }
}
