package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B5 de la revision R0 de #636 (mutantes M4, M5 y M14 de la billetera del socio), contra PostgreSQL real: cada prueba
 * falla si se quita la condicion que protege. publicidad es el DOBLE {@link RepresentacionDoble}.
 */
class CU148MutantesDeLaBilleteraTest extends BaseDeSocios {

    CU148ConsultarBilleteraDeSocio billeteraCU;
    UUID persona;
    UUID cuenta;
    UUID socio;
    ContextoSesion admin;

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        cuentaDeSistema("OBLIGACION_ALIADOS");
        cuentaDeSistema("PLATAFORMA_INGRESOS");
        var publicidad = new RepresentacionDoble();
        publicidad.veredicto.set(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        billeteraCU = new CU148ConsultarBilleteraDeSocio(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new AccesoDeSocio(publicidad),
                new CuentaBilleteraRepositorio(),
                new BilleteraDeSocioRepositorio(),
                new bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio(),
                new BanderaDeRetirosDeSocio(true),
                new FrenoDeSocioRepositorio(),
                Reloj.delSistema());
        persona = usuario();
        cuenta = billetera(persona, "1000.00");
        socio = UUID.randomUUID();
        admin = contextoDe(usuario());
    }

    @Test
    @DisplayName("cuadre: M4: una retencion del socio en una cuenta de OTRA moneda no suma en el por liberar de BOB")
    void porLiberarSoloDeLaMoneda() {
        retenerCompra(persona, cuenta, "45.00", UUID.randomUUID(), Optional.of(socio));
        UUID usd = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, usuario_id, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'USUARIO', ?, ?, 'USD', 'ACTIVA', 'ESTANDAR', 0, 0, true, now(), 0)
                """,
                usd,
                "USD-" + usd.toString().substring(0, 12),
                usuario(),
                politica());
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo
                    (id, cuenta_billetera_id, motivo, monto, estado, expira_en, creada_en,
                     referencia_tipo, referencia_id, socio_comercial_id)
                VALUES (gen_random_uuid(), ?, 'COMPRA_A_ALIADO', 77.00, 'VIGENTE', now() + interval '1 day', now(),
                        'COMPRA_A_ALIADO', gen_random_uuid(), ?)
                """,
                usd,
                socio);

        var b = billeteraCU.consultar(socio, admin);

        assertThat(b.saldo().porLiberar().monto()).isEqualByComparingTo("45.00");
        assertThat(b.saldo().porLiberar().moneda()).isEqualTo(Moneda.BOB);
    }

    @Test
    @DisplayName(
            "cuadre: M5: la cuenta CERRADA del socio no es su billetera: sin cuenta viva se ven ceros, no el saldo viejo")
    void cuentaCerradaNoCuenta() {
        UUID cerrada = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, socio_comercial_id, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'SOCIO_COMERCIAL', ?, ?, 'BOB', 'CERRADA', 'ESTANDAR', 0, 0, false, now(), 0)
                """,
                cerrada,
                "SOC-" + cerrada.toString().substring(0, 12),
                socio,
                politica());

        var b = billeteraCU.consultar(socio, admin);

        assertThat(b.cuentaBilleteraId()).isEmpty();
        assertThat(b.saldo().disponible().monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "cuadre: M14: con movimientos del mismo instante el desempate por id da paginas sin repetidos ni huecos")
    void desempatePorId() {
        UUID cuentaSocio = UUID.randomUUID();
        UUID puente = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, socio_comercial_id, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'SOCIO_COMERCIAL', ?, ?, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0)
                """,
                cuentaSocio,
                "SOC-" + cuentaSocio.toString().substring(0, 12),
                socio,
                politica());
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'PUENTE_CUSTODIA', ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, true, now(), 0)
                """,
                puente,
                "PUE-" + puente.toString().substring(0, 12),
                politica());
        // cinco acreditaciones al socio en UNA transaccion de base, todas con el mismo registrado_en; son
        // COMPRA_A_ALIADO para que el cuadre global de CU148PagoAlSocioTest las cuente como acreditado a aliados
        dslFixtura.transaction(config -> {
            var tx = org.jooq.impl.DSL.using(config);
            for (int i = 1; i <= 5; i++) {
                UUID t = UUID.randomUUID();
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.transaccion_billetera
                            (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                             clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                        VALUES (?, 'COMPRA_A_ALIADO', 'APLICADA', 'BOB', 10.00, 'COMPRA_A_ALIADO', gen_random_uuid(), 'API',
                                ?, repeat('a', 64), now(), now())
                        """,
                        t,
                        "m14-" + t);
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_billetera
                            (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                             saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                        VALUES (gen_random_uuid(), ?, ?, 1, 'DEBITO', 10.00, 0, 0, 'Ingreso desde custodia', '2026-01-01T00:00:00Z')
                        """,
                        t,
                        puente);
                tx.execute(
                        """
                        INSERT INTO nucleo_financiero.movimiento_billetera
                            (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                             saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                        VALUES (gen_random_uuid(), ?, ?, 2, 'CREDITO', 10.00, ?, 0, 'Saldo de prueba', '2026-01-01T00:00:00Z')
                        """,
                        t,
                        cuentaSocio,
                        new java.math.BigDecimal(i * 10 + ".00"));
            }
        });
        assertThat(contar(
                        """
                        SELECT COUNT(DISTINCT m.registrado_en)
                          FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE c.socio_comercial_id = ?
                        """,
                        socio))
                .as("precondicion: los 5 movimientos comparten registrado_en")
                .isEqualTo(1);

        var vistos = new ArrayList<UUID>();
        Optional<String> cursor = Optional.empty();
        do {
            var p = billeteraCU.movimientos(socio, Optional.empty(), Optional.empty(), 2, cursor, admin);
            p.items().forEach(m -> vistos.add(m.id()));
            cursor = p.proximoCursor();
        } while (cursor.isPresent());

        assertThat(vistos).hasSize(5).doesNotHaveDuplicates();
        assertThat(vistos)
                .isSortedAccordingTo(
                        java.util.Comparator.comparing((UUID u) -> u.toString()).reversed());
    }
}
