package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AbonoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.AsientoEspejoDeRecarga;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaAcreditacion;
import bo.aportaya.nucleofinanciero.aplicacion.CU10RecargarSaldo.SalidaSolicitud;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M3 · el asiento espejo de la recarga en el mayor (CU-24), contra PostgreSQL real.
 *
 * <p>Fija lo que la regla 91.6 pide para un cambio con dinero: asiento con debe = haber, enlace con la transaccion de
 * billetera, idempotencia, cuadre libro/mayor y contra-asiento de la reversa.
 */
class CU10AsientoEspejoTest extends BaseDeContraAsiento {

    private static final String ESTANDAR = "ESTANDAR";

    private static FixturaDeEspejo espejo() {
        return FixturaDeEspejo.actual();
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID billetera() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", ESTANDAR, "MES", new BigDecimal("10000.00"), null);
        return fixtura.billetera(fixtura.usuario(), ESTANDAR, BigDecimal.ZERO);
    }

    private SalidaSolicitud solicitar(CU10RecargarSaldo caso, UUID cuenta, String monto, ContextoSesion ctx) {
        return transaccion.execute(e -> caso.solicitar(
                new SolicitudDeRecarga(
                        "espejo-" + UUID.randomUUID(), cuenta, bob(monto), bob("0.00"), "QR", Optional.empty()),
                ctx));
    }

    private SalidaAcreditacion acreditar(CU10RecargarSaldo caso, UUID orden, ContextoSesion ctx) {
        return transaccion.execute(e -> caso.acreditar(orden, ConfirmacionesDePrueba.para(dsl, orden), ctx));
    }

    private BigDecimal suma(String columna, UUID asiento) {
        String consulta = "debe".equals(columna)
                ? "SELECT COALESCE(SUM(debe), 0) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?"
                : "SELECT COALESCE(SUM(haber), 0) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?";
        return (BigDecimal) dsl.fetchOne(consulta, asiento).get(0);
    }

    private UUID asientoDe(UUID transaccion) {
        return (UUID) dsl.fetchOne(
                        "SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera WHERE id = ?",
                        transaccion)
                .get(0);
    }

    @Test
    @DisplayName(
            "Dada una recarga pendiente que el banco confirmó · Cuando se acredita · Entonces existe un asiento con debe igual a haber, enlazado a su transacción de billetera")
    void asientoDeLaRecarga() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "450.00", ctx);
        BigDecimal usuariosAntes = saldoDelMayor(espejo().codigoSaldoUsuarios());
        BigDecimal custodiaAntes = saldoDelMayor(espejo().codigoCustodia());

        SalidaAcreditacion salida = acreditar(recargaCU, pedida.ordenRecargaId(), ctx);

        UUID asiento = asientoDe(salida.transaccionId());
        assertThat(asiento).isNotNull();
        Asentado.exigir(dsl, salida.transaccionId());
        assertThat(suma("debe", asiento)).isEqualByComparingTo("450.00");
        assertThat(suma("haber", asiento)).isEqualByComparingTo("450.00");
        assertThat(lineasDe(asiento))
                .containsExactlyInAnyOrder(
                        espejo().codigoCustodia() + "|450.00|0.00|BOB",
                        espejo().codigoSaldoUsuarios() + "|0.00|450.00|BOB");
        assertThat(dsl.fetchOne(
                                """
                                SELECT origen_tipo || '|' || origen_id || '|' || estado
                                  FROM nucleo_financiero.asiento_contable WHERE id = ?
                                """,
                                asiento)
                        .get(0))
                .isEqualTo("BILLETERA|" + salida.transaccionId() + "|CONFIRMADO");
        // El evento que publica la recarga lleva la moneda y los enlaces a billetera y mayor.
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.recarga_acreditada' AND agregado_id = ?
                           AND payload->>'asientoId' = ? AND payload->>'moneda' = 'BOB'
                        """,
                        pedida.ordenRecargaId(),
                        asiento.toString()))
                .isEqualTo(1);
        // Cuadre libro/mayor: lo que la billetera debe a la persona es lo que el mayor registra como pasivo.
        assertThat(saldoDelMayor(espejo().codigoSaldoUsuarios()).subtract(usuariosAntes))
                .isEqualByComparingTo("450.00");
        // saldoDelMayor mide haber - debe: la custodia (deudora) baja 450 y el pasivo con las personas sube 450.
        assertThat(saldoDelMayor(espejo().codigoCustodia()).subtract(custodiaAntes))
                .isEqualByComparingTo("-450.00");
        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isEqualTo(450);
    }

    @Test
    @DisplayName("cuadre: el importe mínimo (0.01) cuadra sin perder un centavo")
    void importeMinimo() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "0.01", ctx);

        UUID asiento =
                asientoDe(acreditar(recargaCU, pedida.ordenRecargaId(), ctx).transaccionId());

        assertThat(suma("debe", asiento)).isEqualByComparingTo("0.01");
        assertThat(suma("haber", asiento)).isEqualByComparingTo("0.01");
    }

    @Test
    @DisplayName("reintento: acreditar dos veces la misma orden no repite asiento, transacción ni saldo")
    void duplicado() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "300.00", ctx);
        SalidaAcreditacion primera = acreditar(recargaCU, pedida.ordenRecargaId(), ctx);

        assertThatThrownBy(() -> acreditar(recargaCU, pedida.ordenRecargaId(), ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya esta ACREDITADA");

        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ? AND tipo = 'RECARGA'",
                        pedida.ordenRecargaId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.asiento_contable WHERE origen_id = ?",
                        primera.transaccionId()))
                .isEqualTo(1);
        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isEqualTo(300);
    }

    @Test
    @DisplayName("reintento: la misma clave de idempotencia choca con el índice único y no deja un segundo asiento")
    void claveRepetidaLaRechazaLaBase() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "120.00", ctx);
        SalidaAcreditacion primera = acreditar(recargaCU, pedida.ordenRecargaId(), ctx);
        int asientosAntes = contar("SELECT count(*) FROM nucleo_financiero.asiento_contable");

        // Un segundo intento de escribir la MISMA recarga (la clave es «recarga:<orden>») no pasa del indice unico.
        assertThatThrownBy(() -> transaccion.execute(e -> {
                    UUID tx = UUID.randomUUID();
                    new AsientoEspejoDeRecarga(
                                    espejo().cu24(),
                                    new CuentaBilleteraRepositorio(),
                                    new CuentaContableRepositorio(),
                                    (l, m) -> Optional.of(espejo().codigoSaldoUsuarios()))
                            .asentar(dsl, puente, pedida.ordenRecargaId(), tx, bob("120.00"), ctx);
                    return new LibroDeBilletera()
                            .registrarVinculada(
                                    dsl,
                                    tx,
                                    "RECARGA",
                                    "ORDEN_RECARGA",
                                    pedida.ordenRecargaId(),
                                    "API",
                                    bob("120.00"),
                                    "recarga:" + pedida.ordenRecargaId(),
                                    Optional.of(ctx.usuarioId()),
                                    List.of(
                                            LibroDeBilletera.Pata.debito(puente, bob("120.00"), "dup"),
                                            LibroDeBilletera.Pata.credito(cuenta, bob("120.00"), "dup")),
                                    new LibroDeBilletera.Vinculos(Optional.empty(), Optional.empty()),
                                    java.time.OffsetDateTime.now());
                }))
                .hasStackTraceContaining("uq_tx_idem");

        // La transaccion entera se revirtio: el asiento del intento tampoco quedo.
        assertThat(contar("SELECT count(*) FROM nucleo_financiero.asiento_contable"))
                .isEqualTo(asientosAntes);
        assertThat(asientoDe(primera.transaccionId())).isNotNull();
    }

    @Test
    @DisplayName("rechaza acreditar sin cuenta del plan para la custodia o para el saldo: no se acredita ni se asienta")
    void sinMapeoNoAcredita() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "200.00", ctx);
        // Una custodia que no apunta a ninguna cuenta del plan, y otra sin mapeo de SALDO_USUARIOS.
        UUID puenteSinPlan = fixtura.puenteDeCustodia();
        var sinPlan = otraRecarga(puenteSinPlan, (l, m) -> Optional.of(espejo().codigoSaldoUsuarios()));
        var sinSaldo = otraRecarga(puente, (l, m) -> Optional.empty());

        assertThatThrownBy(() -> acreditar(sinPlan, pedida.ordenRecargaId(), ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("puente de custodia no apunta a una cuenta del plan");
        assertThatThrownBy(() -> acreditar(sinSaldo, pedida.ordenRecargaId(), ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no tiene cuenta del plan");

        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.orden_recarga WHERE id = ? AND estado = 'PENDIENTE'",
                        pedida.ordenRecargaId()))
                .isEqualTo(1);
        assertThat(contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?",
                        pedida.ordenRecargaId()))
                .isZero();
    }

    @Test
    @DisplayName("compensa: reversar la recarga genera el contra-asiento inverso exacto y el mayor vuelve a cero")
    void contraAsientoDeLaReversa() {
        UUID cuenta = billetera();
        ContextoSesion ctx = contextoDe(fixtura.titular(cuenta));
        SalidaSolicitud pedida = solicitar(recargaCU, cuenta, "500.00", ctx);
        BigDecimal custodiaAntes = saldoDelMayor(espejo().codigoCustodia());
        BigDecimal usuariosAntes = saldoDelMayor(espejo().codigoSaldoUsuarios());
        SalidaAcreditacion salida = acreditar(recargaCU, pedida.ordenRecargaId(), ctx);
        UUID original = asientoDe(salida.transaccionId());

        var reverso = autorizar(
                solicitar(salida.transaccionId(), "espejo-rev-" + UUID.randomUUID(), operador(fixtura.usuario())),
                fixtura.usuario());

        List<UUID> contra = contraAsientosDe(original);
        assertThat(contra).hasSize(1);
        assertThat(dsl.fetchOne("SELECT estado FROM nucleo_financiero.asiento_contable WHERE id = ?", contra.get(0))
                        .get(0))
                .isEqualTo("REVERSADO");
        assertThat(lineasDe(contra.get(0)))
                .containsExactlyInAnyOrder(
                        espejo().codigoCustodia() + "|0.00|500.00|BOB",
                        espejo().codigoSaldoUsuarios() + "|500.00|0.00|BOB");
        assertThat(asientoDe(reverso.transaccionReversoId())).isEqualTo(contra.get(0));
        // Original + contra-asiento: las dos cuentas del mayor vuelven a donde estaban antes de la recarga.
        assertThat(saldoDelMayor(espejo().codigoCustodia())).isEqualByComparingTo(custodiaAntes);
        assertThat(saldoDelMayor(espejo().codigoSaldoUsuarios())).isEqualByComparingTo(usuariosAntes);
        System.out.println("ASIENTO " + original + " | contra-asiento " + contra.get(0) + " | lineas="
                + lineasDe(original) + " -> " + lineasDe(contra.get(0)));
    }

    private CU10RecargarSaldo otraRecarga(
            UUID cuentaPuente, bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas l) {
        return new CU10RecargarSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new OrdenRecargaRepositorio(),
                new AbonoDeRecarga(
                        new LibroDeBilletera(),
                        new AsientoEspejoDeRecarga(
                                espejo().cu24(), new CuentaBilleteraRepositorio(), new CuentaContableRepositorio(), l),
                        limitesCU,
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema(),
                        cuentaPuente),
                limitesCU,
                SaldoMaximoDePrueba.GENEROSO,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                java.time.Duration.ofMinutes(30));
    }
}
