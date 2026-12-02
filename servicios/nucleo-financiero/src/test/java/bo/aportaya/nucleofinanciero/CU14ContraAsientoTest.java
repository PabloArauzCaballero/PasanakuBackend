package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.SalidaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.jooq.Record;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * B-47 (EJEC-5, fallo B7) · el reverso de una transaccion que tiene asiento en el mayor deja su CONTRA-ASIENTO, en la
 * misma transaccion de base que el espejo en billetera (reglas 91.1.3 y 91.1.5).
 *
 * <p>Cada acto de CU-14 corre con el rol REAL de la aplicacion ({@code SET LOCAL ROLE svc_nucleo_financiero}), no con el
 * dueño de la base del contenedor: los permisos y las politicas de fila que valen en produccion valen aca.
 *
 * <p>La transaccion original es un aporte cobrado aplicado por {@code ConsumoDeAportes}, que es el camino real que
 * escribe asiento {@code PAGO} + transaccion {@code APORTE_A_GRUPO} enlazados (el mismo del recorrido de EJEC-5).
 */
class CU14ContraAsientoTest extends BaseDeAportes {

    private static final String MOTIVO = "El aporte se cobro por error de conciliacion y se devuelve completo";

    @AfterEach
    void limpiar() {
        // Solo lo que se puede borrar (limites, solicitudes): el libro y el mayor son append-only (R-AUD-01).
        fixtura.limpiarBilleteras();
    }

    /** Un aporte de {@code monto} aplicado de verdad: transaccion de billetera + asiento PAGO enlazados. */
    private record Aplicado(Aporte aporte, UUID transaccion, UUID asiento) {}

    private Aplicado aporteAplicado(String monto) {
        Aporte a = aporte("1000.00");
        var salida = procesar(cobrado(a, monto));
        assertThat(salida.resultado()).isEqualTo(Resultado.APLICADO);
        return new Aplicado(
                a, salida.transaccionId().orElseThrow(), salida.asientoId().orElseThrow());
    }

    /** Un acto de CU-14 con el rol real de la aplicacion. {@code SET LOCAL ROLE} muere con la transaccion. */
    private <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return acto.get();
        });
    }

    /**
     * Quien pide y quien autoriza un reverso es un operador: {@code REVERSO_AUTORIZAR} es un permiso de backoffice y su
     * token trae {@code rol = BACKOFFICE}. Con {@code PARTICIPANTE} la politica de fila (pol_movimiento_billetera_titular)
     * esconde los movimientos de cuentas ajenas y R-BIL-01 no los ve al cerrar: no es el camino real.
     */
    private static ContextoSesion operador(UUID usuario) {
        return ContextoSesion.de(
                usuario, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID solicitar(UUID original, String clave, ContextoSesion solicita) {
        return comoServicio(
                        () -> reversoCU.solicitar(new EntradaReverso(clave, original, "ANULACION", MOTIVO), solicita))
                .solicitudId();
    }

    private SalidaReverso autorizar(UUID solicitud, UUID autoriza) {
        return comoServicio(() -> reversoCU.autorizar(solicitud, operador(autoriza)));
    }

    /** Los contra-asientos del asiento original: los que lo nombran en {@code asiento_reversa_id}. */
    private List<UUID> contraAsientosDe(UUID asientoOriginal) {
        return dsl.fetch(
                        "SELECT id FROM nucleo_financiero.asiento_contable WHERE asiento_reversa_id = ?",
                        asientoOriginal)
                .map(r -> r.get(0, UUID.class));
    }

    /** debe/haber de un asiento, por cuenta, con su moneda: para comparar el inverso exacto. */
    private List<String> lineasDe(UUID asiento) {
        return dsl.fetch(
                        """
                        SELECT c.codigo, m.debe, m.haber, m.moneda FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE m.asiento_id = ? ORDER BY c.codigo
                        """,
                        asiento)
                .map(r -> r.get(0) + "|" + r.get(1, BigDecimal.class).setScale(2) + "|"
                        + r.get(2, BigDecimal.class).setScale(2) + "|"
                        + r.get(3, String.class).trim());
    }

    /**
     * CUADRE mayor contra billetera para la operacion y su reverso (la consulta que se pega en la evidencia). Por
     * transaccion: lo que movio la billetera y lo que asento el mayor. Y en neto, original + espejo: cada billetera y cada
     * cuenta del mayor vuelven a cero.
     */
    static final String CUADRE =
            """
            WITH par AS (SELECT unnest(?::uuid[]) AS transaccion_id)
            SELECT
              (SELECT COALESCE(SUM(t.monto_total), 0) FROM nucleo_financiero.transaccion_billetera t
                 JOIN par ON par.transaccion_id = t.id)                                          AS billetera_movida,
              (SELECT COALESCE(SUM(m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                 JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                 JOIN par ON par.transaccion_id = t.id)                                          AS mayor_debe,
              (SELECT COALESCE(SUM(m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                 JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                 JOIN par ON par.transaccion_id = t.id)                                          AS mayor_haber,
              (SELECT count(*) FROM (
                 SELECT mb.cuenta_billetera_id FROM nucleo_financiero.movimiento_billetera mb
                   JOIN par ON par.transaccion_id = mb.transaccion_id
                  GROUP BY mb.cuenta_billetera_id
                 HAVING SUM(CASE WHEN mb.sentido = 'CREDITO' THEN mb.monto ELSE -mb.monto END) <> 0) x)
                                                                                                  AS billeteras_sin_volver_a_cero,
              (SELECT count(*) FROM (
                 SELECT m.cuenta_id FROM nucleo_financiero.movimiento_contable m
                   JOIN nucleo_financiero.transaccion_billetera t ON t.asiento_contable_id = m.asiento_id
                   JOIN par ON par.transaccion_id = t.id
                  GROUP BY m.cuenta_id HAVING SUM(m.debe - m.haber) <> 0) y)                    AS cuentas_del_mayor_sin_volver_a_cero
            """;

    private Record cuadre(UUID... transacciones) {
        return dsl.fetchOne(CUADRE, (Object) transacciones);
    }

    @Test
    @DisplayName(
            "Dado un aporte con su asiento en el mayor · Cuando otra persona autoriza su reverso · Entonces el espejo en billetera y el contra-asiento en el mayor se escriben juntos y los dos libros cuadran")
    void reversaSimpleDejaContraAsiento() {
        Aplicado ap = aporteAplicado("500.00");
        UUID solicita = fixtura.usuario();
        UUID solicitud = solicitar(ap.transaccion(), "b47-simple-" + UUID.randomUUID(), operador(solicita));

        SalidaReverso salida = autorizar(solicitud, fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isFalse();
        UUID espejo = salida.transaccionReversoId();
        // Un contra-asiento, y solo uno.
        List<UUID> contra = contraAsientosDe(ap.asiento());
        assertThat(contra).hasSize(1);
        UUID contraAsiento = contra.get(0);
        // El espejo nace apuntando a su contra-asiento: billetera y mayor quedan enlazados como en el original.
        assertThat((UUID) dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                espejo)
                        .get(0))
                .isEqualTo(contraAsiento);
        // El contra-asiento es REVERSADO y es el inverso exacto: cada linea cambia debe por haber, misma moneda.
        assertThat((String) dsl.fetchOne(
                                "SELECT estado FROM nucleo_financiero.asiento_contable WHERE id = ?", contraAsiento)
                        .get(0))
                .isEqualTo("REVERSADO");
        List<String> inversoEsperado = lineasDe(ap.asiento()).stream()
                .map(l -> {
                    String[] p = l.split("\\|");
                    return p[0] + "|" + p[2] + "|" + p[1] + "|" + p[3];
                })
                .toList();
        assertThat(lineasDe(contraAsiento)).containsExactlyElementsOf(inversoEsperado);
        // Cuadre: cada transaccion asento lo que movio, y original + espejo dejan billeteras y mayor en cero.
        Record c = cuadre(ap.transaccion(), espejo);
        assertThat(c.get("billetera_movida", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("mayor_debe", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("mayor_haber", BigDecimal.class)).isEqualByComparingTo("1000.00");
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        assertThat(saldoDelLibro(ap.aporte().billetera())).isEqualByComparingTo("1000.00");
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("0.00");

        // Evidencia 91.6: los dos asientos con sus lineas y sumas, y la salida de CUADRE (ids sinteticos, sin
        // personas).
        for (UUID asiento : List.of(ap.asiento(), contraAsiento)) {
            System.out.println("ASIENTO " + asiento + " | "
                    + dsl.fetchOne(
                                    """
                            SELECT a.estado || ' | reversa_de=' || COALESCE(a.asiento_reversa_id::text, '-')
                                   || ' | debe=' || SUM(m.debe) || ' | haber=' || SUM(m.haber)
                              FROM nucleo_financiero.asiento_contable a
                              JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                             WHERE a.id = ? GROUP BY a.estado, a.asiento_reversa_id
                            """,
                                    asiento)
                            .get(0)
                    + " | lineas=" + lineasDe(asiento));
        }
        System.out.println("CUADRE " + c.formatCSV(false).trim()
                + "  (billetera_movida, mayor_debe, mayor_haber, billeteras_sin_volver_a_cero,"
                + " cuentas_del_mayor_sin_volver_a_cero)");
    }

    @Test
    @DisplayName(
            "Dado un aporte reversado · Cuando se publica el reverso · Entonces billetera y mayor cuadran y el evento lleva a aportes la obligación, el importe y el contra-asiento")
    void tresFuentes() throws Exception {
        // R5-17: billetera, mayor y obligacion de aportes. Las dos primeras son de este servicio y se verifican aca; la
        // tercera es de aportes (98.1): nucleo NO la toca, y lo unico que le corresponde es publicarle el hecho, por
        // outbox, en la misma transaccion. Lo que aportes haga con la cuota es una decision de negocio pendiente.
        Aplicado ap = aporteAplicado("400.00");
        String obligacionAntes = (String) dsl.fetchOne(
                        "SELECT estado FROM aportes.obligacion_aporte WHERE id = ?",
                        ap.aporte().obligacion())
                .get(0);

        var salida = autorizar(
                solicitar(ap.transaccion(), "b47-tres-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        // 1 y 2: billetera y mayor, cuadrados para el par original + espejo.
        Record c = cuadre(ap.transaccion(), salida.transaccionReversoId());
        assertThat(c.get("mayor_debe", BigDecimal.class))
                .isEqualByComparingTo(c.get("billetera_movida", BigDecimal.class));
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        UUID contra = contraAsientosDe(ap.asiento()).get(0);
        // 3: el hecho hacia aportes, en el outbox, con lo que necesita para converger sin leer esta base.
        var evento = new com.fasterxml.jackson.databind.ObjectMapper().readTree((String) dsl.fetchOne(
                        """
                                SELECT payload::text FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.transaccion_reversada'
                                   AND payload->>'transaccionOriginalId' = ?
                                """,
                        ap.transaccion().toString())
                .get(0));
        assertThat(evento.path("transaccionReversoId").asText())
                .isEqualTo(salida.transaccionReversoId().toString());
        assertThat(evento.path("origenTipo").asText()).isEqualTo("OBLIGACION_APORTE");
        assertThat(evento.path("origenId").asText())
                .isEqualTo(ap.aporte().obligacion().toString());
        assertThat(evento.path("monto").asText()).isEqualTo("400.00");
        assertThat(evento.path("moneda").asText()).isEqualTo("BOB");
        assertThat(evento.path("asientoContraId").asText()).isEqualTo(contra.toString());
        // Estado intermedio declarado (98.4): nucleo no escribe la base de aportes; la obligacion queda como estaba
        // hasta
        // que aportes consuma el evento con la regla que decida negocio.
        assertThat((String) dsl.fetchOne(
                                "SELECT estado FROM aportes.obligacion_aporte WHERE id = ?",
                                ap.aporte().obligacion())
                        .get(0))
                .isEqualTo(obligacionAntes);
        System.out.println("TRES_FUENTES billetera_movida=" + c.get("billetera_movida") + " mayor_debe="
                + c.get("mayor_debe") + " mayor_haber=" + c.get("mayor_haber") + " billeteras_sin_cero="
                + c.get("billeteras_sin_volver_a_cero") + " mayor_sin_cero="
                + c.get("cuentas_del_mayor_sin_volver_a_cero")
                + " | evento=" + evento + " | obligacion(aportes, sin tocar)=" + obligacionAntes);
    }

    // ------------------------------------------------------------------ REV-7 tercera vuelta (R7-14, R7-15, R7-17)

    @Test
    @DisplayName(
            "rechaza por R-BIL-33: una segunda transaccion de billetera enlazada al mismo asiento la rechaza la base")
    void rechazaRBIL33() {
        Aplicado ap = aporteAplicado("100.00");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO nucleo_financiero.transaccion_billetera
                            (id, tipo, estado, moneda, monto_total, asiento_contable_id, origen_tipo, origen_id, canal,
                             clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                        VALUES (gen_random_uuid(), 'AJUSTE_OPERATIVO', 'APLICADA', 'BOB', 100.00, '%s', 'AJUSTE',
                                gen_random_uuid(), 'API', 'r-bil-33-%s', repeat('a', 64), now(), now())
                        """
                                .formatted(ap.asiento(), UUID.randomUUID())))
                .contains("uq_transaccion_billetera_asiento");
    }

    @Test
    @DisplayName(
            "Dado un asiento que ya fue reversado por otro camino · Cuando se autoriza el reverso de su transacción · Entonces se adopta ese contra-asiento, el reverso queda ejecutado y el mayor sigue con uno solo")
    void adoptaElContraAsientoPrevio() {
        Aplicado ap = aporteAplicado("250.00");
        // Otro camino corrige el mayor primero (CU-24 directo), sin tocar la billetera.
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        UUID previo = transaccion
                .execute(t -> new bo.aportaya.plataforma.datos.Datos(dsl).conContexto(sistema, d -> mayorCU()
                        .reversar(d, ap.asiento(), "correccion por otro camino", sistema)))
                .asientoId();

        var salida = autorizar(
                solicitar(ap.transaccion(), "b47-adopta-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        assertThat(salida.transaccionReversoId()).isNotNull();
        assertThat(contraAsientosDe(ap.asiento())).containsExactly(previo);
        assertThat((UUID) dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionReversoId())
                        .get(0))
                .isEqualTo(previo);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.solicitud_reverso WHERE transaccion_original_id = ? AND estado = 'EJECUTADA'",
                        ap.transaccion()))
                .isEqualTo(1);
        Record c = cuadre(ap.transaccion(), salida.transaccionReversoId());
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un asiento con un contra-asiento escrito por fuera que no es su inverso · Cuando se autoriza el reverso · Entonces se rechaza con AP-CU14-06 y no se escribe nada")
    void noAdoptaUnContraAsientoQueNoEsElInverso() {
        // R7-18 (caso de REV-7): un "contra-asiento" de 1.00 sobre un original de 300.00, cuadrado y enlazado, escrito
        // por
        // fuera de CU-14. La base lo acepta (cuadra y apunta al original). Adoptarlo dejaria el mayor revertido en 1.00
        // y la
        // billetera en 300.00: dos libros que mienten distinto.
        Aplicado ap = aporteAplicado("300.00");
        UUID falso = UUID.randomUUID();
        var lineas = dsl.fetch(
                "SELECT cuenta_id, debe, haber, moneda FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                ap.asiento());
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, now(), 'inverso parcial escrito por fuera', 'PAGO', ?, 'REVERSADO', ?)
                    """,
                    falso,
                    ap.transaccion(),
                    ap.asiento());
            for (var l : lineas) {
                // Cada linea invertida, pero por 1.00 en vez de su importe.
                boolean eraDebe = l.get("debe", BigDecimal.class).signum() > 0;
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 'inverso parcial')
                        """,
                        falso,
                        l.get("cuenta_id", UUID.class),
                        eraDebe ? BigDecimal.ZERO : BigDecimal.ONE,
                        eraDebe ? BigDecimal.ONE : BigDecimal.ZERO,
                        l.get("moneda", String.class));
            }
        });
        UUID solicitud = solicitar(ap.transaccion(), "r7-18-" + UUID.randomUUID(), operador(fixtura.usuario()));

        assertThatThrownBy(() -> autorizar(solicitud, fixtura.usuario()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-06"));
        // Nada se escribio: sin espejo, el contra-asiento falso sigue siendo el unico, y la solicitud sigue pendiente.
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(contraAsientosDe(ap.asiento())).containsExactly(falso);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.solicitud_reverso WHERE id = ? AND estado = 'SOLICITADA'",
                        solicitud))
                .isEqualTo(1);
    }

    /** Una linea de un asiento: cuenta, debe, haber, moneda (la de la cuenta: R-CTB-10). */
    private record Linea(UUID cuenta, BigDecimal debe, BigDecimal haber, String moneda) {}

    /** El inverso exacto del asiento: cada linea en su cuenta y moneda, con debe y haber intercambiados. */
    private List<Linea> inversoDe(UUID asiento) {
        return dsl.fetch(
                        "SELECT cuenta_id, debe, haber, moneda FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ? ORDER BY debe DESC",
                        asiento)
                .map(r -> new Linea(
                        r.get("cuenta_id", UUID.class),
                        r.get("haber", BigDecimal.class),
                        r.get("debe", BigDecimal.class),
                        r.get("moneda", String.class).trim()));
    }

    /**
     * Un contra-asiento escrito POR FUERA de CU-14 (como el caso de REV-7): enlazado al original y en estado REVERSADO,
     * con las lineas dadas. Si no cuadra, la base lo rechaza al confirmar (R-AUD-05, disparador diferido).
     */
    private UUID contraAsientoPorFuera(Aplicado ap, List<Linea> lineas) {
        UUID falso = UUID.randomUUID();
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                        (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, now(), 'contra-asiento escrito por fuera', 'PAGO', ?, 'REVERSADO', ?)
                    """,
                    falso,
                    ap.transaccion(),
                    ap.asiento());
            for (Linea l : lineas) {
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_contable
                            (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, 'por fuera')
                        """,
                        falso,
                        l.cuenta(),
                        l.debe(),
                        l.haber(),
                        l.moneda());
            }
        });
        return falso;
    }

    /** R7-27: las formas de «casi inverso» que CU-14 no puede adoptar. Todas cuadran: la base las acepta. */
    enum CasiInverso {
        MONEDA_DISTINTA,
        CUENTA_DISTINTA,
        LINEA_DE_MAS
    }

    private List<Linea> casiInverso(CasiInverso caso, List<Linea> inverso) {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        var lineas = new java.util.ArrayList<>(inverso);
        switch (caso) {
            case MONEDA_DISTINTA -> {
                // Mismos importes y lados, pero en cuentas USD: la base no deja una linea BOB en cuenta USD (R-CTB-10),
                // asi que «otra moneda» siempre es «otras cuentas, en USD». Cuadra en USD; no es el inverso.
                lineas.clear();
                int i = 0;
                for (Linea l : inverso) {
                    UUID usd = contable.cuentaDeMovimiento("R27.USD." + i++ + sufijo, "PASIVO", "ACREEDORA", "USD");
                    lineas.add(new Linea(usd, l.debe(), l.haber(), "USD"));
                }
            }
            case CUENTA_DISTINTA -> {
                // La segunda linea va a otra cuenta de la misma moneda: mismos importes, la cuenta equivocada.
                Linea l = lineas.get(1);
                UUID otra = contable.cuentaDeMovimiento("R27.OTRA." + sufijo, "PASIVO", "ACREEDORA", l.moneda());
                lineas.set(1, new Linea(otra, l.debe(), l.haber(), l.moneda()));
            }
            case LINEA_DE_MAS -> {
                // El inverso exacto mas un par que se anula (5.00 al debe y al haber de la primera cuenta).
                Linea l = lineas.get(0);
                lineas.add(new Linea(l.cuenta(), new BigDecimal("5.00"), BigDecimal.ZERO, l.moneda()));
                lineas.add(new Linea(l.cuenta(), BigDecimal.ZERO, new BigDecimal("5.00"), l.moneda()));
            }
        }
        return lineas;
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(CasiInverso.class)
    @DisplayName(
            "Dado un asiento con un contra-asiento escrito por fuera que cuadra pero difiere del inverso en la moneda, en una cuenta o en una línea de más · Cuando se autoriza el reverso · Entonces se rechaza con AP-CU14-06, no se escribe nada y la solicitud sigue pendiente")
    void noAdoptaUnCasiInverso(CasiInverso caso) {
        Aplicado ap = aporteAplicado("300.00");
        List<Linea> inverso = inversoDe(ap.asiento());
        assertThat(inverso).as("el original de un aporte tiene dos lineas").hasSize(2);
        UUID falso = contraAsientoPorFuera(ap, casiInverso(caso, inverso));
        UUID solicitud = solicitar(ap.transaccion(), "r7-27-" + caso + "-" + UUID.randomUUID(), operador(fixtura.usuario()));

        assertThatThrownBy(() -> autorizar(solicitud, fixtura.usuario()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-06"));
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(contraAsientosDe(ap.asiento())).containsExactly(falso);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.solicitud_reverso WHERE id = ? AND estado = 'SOLICITADA'",
                        solicitud))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un asiento de dos líneas · Cuando por fuera se escribe un contra-asiento con una línea de menos · Entonces la base lo rechaza por descuadrado y el reverso autorizado escribe su propio inverso exacto")
    void unaLineaDeMenosNoLlegaAlMayor() {
        // Con un original de dos lineas, un contra-asiento con una sola no puede cuadrar (y una linea no puede tener
        // debe y haber a la vez: ck_movimiento_contable_un_lado): la base lo rechaza al confirmar (R-AUD-05) y CU-14
        // nunca ve algo que adoptar. El reverso sigue su camino normal con el inverso exacto.
        Aplicado ap = aporteAplicado("300.00");
        List<Linea> inverso = inversoDe(ap.asiento());

        assertThatThrownBy(() -> contraAsientoPorFuera(ap, List.of(inverso.get(0))))
                .hasStackTraceContaining("R-AUD-05");
        assertThat(contraAsientosDe(ap.asiento())).isEmpty();

        var salida = autorizar(
                solicitar(ap.transaccion(), "r7-27-menos-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        assertThat(salida.transaccionReversoId()).isNotNull();
        UUID contra = contraAsientosDe(ap.asiento()).get(0);
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
        assertThat(lineasDe(contra))
                .containsExactlyElementsOf(lineasDe(ap.asiento()).stream()
                        .map(l -> {
                            String[] p = l.split("\\|");
                            return p[0] + "|" + p[2] + "|" + p[1] + "|" + p[3];
                        })
                        .sorted()
                        .toList());
    }

    @Test
    @DisplayName(
            "Dado un aporte en dólares con su asiento · Cuando se reversa · Entonces el contra-asiento y el evento van en USD")
    void reversaEnDolares() throws Exception {
        String sufijo = UUID.randomUUID().toString().substring(0, 6);
        contable.cuentaDeMovimiento("SU.USD." + sufijo, "PASIVO", "ACREEDORA", "USD");
        contable.cuentaDeMovimiento("SG.USD." + sufijo, "PASIVO", "ACREEDORA", "USD");
        var consumoUsd = armar(
                libroReal,
                java.util.Map.of("SALDO_USUARIOS.USD", "SU.USD." + sufijo, "SALDO_GRUPOS.USD", "SG.USD." + sufijo));
        UUID usuario = fixtura.usuario();
        UUID billeteraUsd =
                new FixturaDeSistema(dslFixtura, fixtura).billeteraEn(usuario, "USD", new BigDecimal("90.00"));
        UUID obligacion = obligaciones.obligacionDeAporte(usuario);
        UUID grupo = (UUID) dsl.fetchOne("SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?", obligacion)
                .get(0);
        Aporte a = new Aporte(usuario, obligacion, grupo, billeteraUsd, billeteraDelGrupo(grupo, "USD", false));
        var aplicado = transaccion.execute(t -> consumoUsd.procesar(cobrado(a, "40.00", "USD", "BILLETERA_MOVIL")));
        assertThat(aplicado.resultado()).isEqualTo(Resultado.APLICADO);
        UUID asiento = aplicado.asientoId().orElseThrow();

        var salida = autorizar(
                solicitar(
                        aplicado.transaccionId().orElseThrow(),
                        "b47-usd-" + UUID.randomUUID(),
                        operador(fixtura.usuario())),
                fixtura.usuario());

        UUID contra = contraAsientosDe(asiento).get(0);
        assertThat(lineasDe(contra)).allSatisfy(l -> assertThat(l).endsWith("|USD"));
        assertThat(lineasDe(contra))
                .containsExactlyInAnyOrder(
                        "SG.USD." + sufijo + "|40.00|0.00|USD", "SU.USD." + sufijo + "|0.00|40.00|USD");
        var evento = new com.fasterxml.jackson.databind.ObjectMapper().readTree((String) dsl.fetchOne(
                        """
                                SELECT payload::text FROM nucleo_financiero.evento_dominio
                                 WHERE tipo = 'nucleo_financiero.transaccion_reversada' AND payload->>'transaccionReversoId' = ?
                                """,
                        salida.transaccionReversoId().toString())
                .get(0));
        assertThat(evento.path("moneda").asText()).isEqualTo("USD");
        assertThat(evento.path("monto").asText()).isEqualTo("40.00");
        Record c = cuadre(aplicado.transaccionId().orElseThrow(), salida.transaccionReversoId());
        assertThat(c.get("cuentas_del_mayor_sin_volver_a_cero", Long.class)).isZero();
        assertThat(c.get("billeteras_sin_volver_a_cero", Long.class)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un aporte cuyo grupo ya gastó el dinero · Cuando se reversa · Entonces se genera la restitución y ni la billetera ni el mayor se mueven")
    void restitucionConAsientoNoMueveNada() {
        Aplicado ap = aporteAplicado("400.00");
        // El grupo gasta lo cobrado: el espejo lo dejaria en negativo (AP-CU14-03).
        sacarDelGrupo(ap.aporte().billeteraDelGrupo(), new BigDecimal("400.00"));
        long asientos = contar("SELECT count(*) FROM nucleo_financiero.asiento_contable");

        var salida = autorizar(
                solicitar(ap.transaccion(), "b47-restit-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        assertThat(salida.generaObligacionDeRestitucion()).isTrue();
        assertThat(salida.transaccionReversoId()).isNull();
        // Ni espejo ni contra-asiento: billetera y mayor siguen diciendo lo mismo, y la deuda va por el evento.
        assertThat(contraAsientosDe(ap.asiento())).isEmpty();
        assertThat((long) contar("SELECT count(*) FROM nucleo_financiero.asiento_contable"))
                .isEqualTo(asientos);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isZero();
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un reverso ya ejecutado · Cuando se reversa el reverso · Entonces el mayor y la billetera vuelven al efecto de la operación original")
    void reversoDeUnReverso() {
        Aplicado ap = aporteAplicado("150.00");
        var primero = autorizar(
                solicitar(ap.transaccion(), "b47-rr1-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        UUID contra1 = contraAsientosDe(ap.asiento()).get(0);

        var segundo = autorizar(
                solicitar(primero.transaccionReversoId(), "b47-rr2-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        // El reverso del reverso tiene su propio contra-asiento: el inverso del primer contra-asiento.
        List<UUID> contra2 = contraAsientosDe(contra1);
        assertThat(contra2).hasSize(1);
        assertThat(lineasDe(contra2.get(0))).containsExactlyElementsOf(lineasDe(ap.asiento()));
        assertThat((UUID) dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                segundo.transaccionReversoId())
                        .get(0))
                .isEqualTo(contra2.get(0));
        // Neto de las tres: el efecto del aporte original, en billetera y en el mayor.
        assertThat(saldoDelLibro(ap.aporte().billetera())).isEqualByComparingTo("850.00");
        assertThat(saldoDelLibro(ap.aporte().billeteraDelGrupo())).isEqualByComparingTo("150.00");
        Record c = cuadre(ap.transaccion(), primero.transaccionReversoId(), segundo.transaccionReversoId());
        assertThat(c.get("mayor_debe", BigDecimal.class))
                .isEqualByComparingTo(c.get("billetera_movida", BigDecimal.class));
    }

    /** CU-24 armado como en la aplicacion, para el camino que corrige el mayor por fuera de CU-14. */
    private static bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento mayorCU() {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento(
                new bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio(),
                new bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio(),
                new bo.aportaya.plataforma.mensajeria.Outbox("nucleo_financiero"),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
    }

    /**
     * El grupo gasta {@code monto}: una transaccion cuadrada por el LIBRO hacia la cuenta puente (sintetica, como
     * {@code FixturaDeBilletera.acreditar}). Las tres sentencias en una transaccion porque R-BIL-01 es diferido.
     */
    private void sacarDelGrupo(UUID cuentaGrupo, BigDecimal monto) {
        UUID destino = fixtura.puenteDeCustodia();
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            UUID id = UUID.randomUUID();
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                    VALUES (?, 'AJUSTE_OPERATIVO', 'APLICADA', 'BOB', ?, 'AJUSTE', gen_random_uuid(), 'API',
                            ?, repeat('a', 64), now(), now())
                    """,
                    id,
                    monto,
                    "gasto-" + id);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 1, 'DEBITO', ?, 0, 0, 'El grupo gasta lo cobrado', now())
                    """,
                    id,
                    cuentaGrupo,
                    monto);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 2, 'CREDITO', ?, 0, 0, 'Salida a custodia', now())
                    """,
                    id,
                    destino,
                    monto);
        });
    }

    @Test
    @DisplayName(
            "Dado un reverso ya ejecutado · Cuando se autoriza otra vez o se pide de nuevo · Entonces se rechaza y el mayor sigue con un solo contra-asiento")
    void reversaDuplicadaNoDuplicaElAsiento() {
        Aplicado ap = aporteAplicado("200.00");
        String clave = "b47-dup-" + UUID.randomUUID();
        ContextoSesion solicita = operador(fixtura.usuario());
        UUID solicitud = solicitar(ap.transaccion(), clave, solicita);
        UUID autoriza = fixtura.usuario();
        var primera = autorizar(solicitud, autoriza);

        // La misma clave devuelve la misma solicitud (ya ejecutada), sin efecto nuevo.
        assertThat(solicitar(ap.transaccion(), clave, solicita)).isEqualTo(solicitud);
        // Autorizar otra vez: AP-CU14-05, nada nuevo.
        assertThatThrownBy(() -> autorizar(solicitud, autoriza))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-05"));
        // Otra solicitud para la misma transaccion: AP-CU14-01 (R-BIL-15).
        assertThatThrownBy(() -> solicitar(ap.transaccion(), "b47-otra-" + UUID.randomUUID(), solicita))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU14-01"));

        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'REVERSO' AND origen_id = ?",
                        ap.transaccion()))
                .isEqualTo(1);
        assertThat(primera.transaccionReversoId()).isNotNull();
    }

    @Test
    @DisplayName(
            "Dadas dos personas que autorizan el mismo reverso a la vez · Cuando las dos autorizaciones llegan juntas · Entonces una lo ejecuta, la otra se rechaza y queda un solo contra-asiento")
    void dobleAutorizacionConcurrente() throws Exception {
        Aplicado ap = aporteAplicado("300.00");
        UUID solicitud = solicitar(ap.transaccion(), "b47-conc-" + UUID.randomUUID(), operador(fixtura.usuario()));
        UUID a = fixtura.usuario();
        UUID b = fixtura.usuario();
        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> resultados = new ArrayList<>();
            for (UUID quien : List.of(a, b)) {
                resultados.add(hilos.submit(() -> {
                    largada.await();
                    try {
                        autorizar(solicitud, quien);
                        return "OK";
                    } catch (ErrorDeNegocio e) {
                        return e.codigo().valor();
                    }
                }));
            }
            largada.countDown();
            List<String> salidas = new ArrayList<>();
            for (Future<String> f : resultados) {
                salidas.add(f.get());
            }
            assertThat(salidas).containsExactlyInAnyOrder("OK", "AP-CU14-05");
        } finally {
            hilos.shutdownNow();
        }
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-AUD-15: un segundo contra-asiento del mismo asiento lo rechaza la base, aunque no pase por CU-14")
    void rechazaRAUD15() {
        Aplicado ap = aporteAplicado("100.00");
        autorizar(
                solicitar(ap.transaccion(), "b47-raud15-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());
        // Un INSERT directo de otro inverso del mismo original: la unicidad vive en la base (regla 91.2.4), no en un
        // if.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO nucleo_financiero.asiento_contable
                            (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                        VALUES (gen_random_uuid(), now(), 'segundo inverso', 'PAGO', '%s', 'REVERSADO', '%s')
                        """
                                .formatted(ap.transaccion(), ap.asiento())))
                .contains("uq_asiento_contable_reversa_unica");
        assertThat(contraAsientosDe(ap.asiento())).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dada una transferencia entre billeteras sin asiento en el mayor · Cuando se reversa · Entonces el espejo se escribe y no se inventa ningún asiento")
    void sinAsientoOriginalNoInventaUno() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("100000.00"), null);
        UUID paga = fixtura.usuario();
        UUID origen = fixtura.billetera(paga, "ESTANDAR", new BigDecimal("500.00"));
        UUID destino = fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
        UUID original = transaccion
                .execute(x -> transferenciaCU.ejecutar(
                        new EntradaTransferencia(
                                "b47-p2p-" + UUID.randomUUID(),
                                origen,
                                destino,
                                Dinero.de("80.00", Moneda.BOB),
                                "cobro",
                                Optional.empty(),
                                Optional.empty()),
                        contextoDe(paga)))
                .transaccionId();
        long asientosAntes = contar("SELECT count(*) FROM nucleo_financiero.asiento_contable");

        var salida = autorizar(
                solicitar(original, "b47-p2p-rev-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        assertThat(salida.transaccionReversoId()).isNotNull();
        assertThat(dsl.fetchOne(
                                "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                                salida.transaccionReversoId())
                        .get(0))
                .isNull();
        assertThat((long) contar("SELECT count(*) FROM nucleo_financiero.asiento_contable"))
                .isEqualTo(asientosAntes);
        assertThat(saldoDelLibro(origen)).isEqualByComparingTo("500.00");
    }
}
