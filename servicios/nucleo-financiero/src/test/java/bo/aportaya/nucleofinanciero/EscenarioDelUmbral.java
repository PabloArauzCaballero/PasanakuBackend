package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Una persona con su billetera en dolares, los umbrales de la semilla y el libro con el rol {@code svc_nucleo_financiero}. */
abstract class EscenarioDelUmbral extends BaseDeBilletera {

    static DSLContext real;
    static TransactionTemplate enLibro;
    static UUID custodiaUsd;

    final LibroDeBilletera libro = new LibroDeBilletera();
    UUID persona;
    UUID suya;
    UUID otra;

    @BeforeAll
    static void conElRolDelServicio() {
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        real = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        enLibro = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        UmbralesDeLaSemilla.encender(dslFixtura);
        custodiaUsd = cuentaUsd("PUENTE_CUSTODIA", null, true);
    }

    @AfterAll
    static void apagar() {
        UmbralesDeLaSemilla.apagar(dslFixtura);
    }

    @BeforeEach
    void persona() {
        persona = fixtura.usuario();
        suya = cuentaUsd("USUARIO", persona, false);
        otra = cuentaUsd("USUARIO", fixtura.usuario(), false);
    }

    int acumuladosRegistrados() {
        return contar(
                """
                SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                 WHERE usuario_id = ? AND es_acumulada
                """,
                persona);
    }

    /** Para que haya de donde sacar: un reverso es ELECTRONICA y chico, no suma en ninguno de los tres conceptos. */
    void sembrarSaldo(String tipo) {
        if (!"RECARGA".equals(tipo)) {
            for (int i = 0; i < 8; i++) {
                mover("DEVOLUCION", custodiaUsd, suya, "1200.00", OffsetDateTime.now());
            }
        }
    }

    UUID operar(String tipo, String monto) {
        return operar(tipo, monto, OffsetDateTime.now());
    }

    UUID operar(String tipo, String monto, OffsetDateTime cuando) {
        return switch (tipo) {
            case "RECARGA" -> mover(tipo, custodiaUsd, suya, monto, cuando);
            case "RETIRO" -> mover(tipo, suya, custodiaUsd, monto, cuando);
            default -> mover(tipo, suya, otra, monto, cuando);
        };
    }

    UUID mover(String tipo, UUID desde, UUID hacia, String monto, OffsetDateTime cuando) {
        return mover(tipo, desde, hacia, monto, cuando, Moneda.USD);
    }

    UUID mover(String tipo, UUID desde, UUID hacia, String monto, OffsetDateTime cuando, Moneda moneda) {
        Dinero importe = Dinero.de(monto, moneda);
        return enLibro.execute(t -> new Datos(real)
                .conContexto(
                        contextoDe(persona),
                        d -> libro.registrar(
                                d,
                                tipo,
                                origenDe(tipo),
                                UUID.randomUUID(),
                                "APP",
                                importe,
                                UUID.randomUUID().toString(),
                                Optional.of(persona),
                                List.of(Pata.debito(desde, importe, "prueba"), Pata.credito(hacia, importe, "prueba")),
                                cuando)));
    }

    static String origenDe(String tipo) {
        return switch (tipo) {
            case "RECARGA" -> "ORDEN_RECARGA";
            case "RETIRO" -> "ORDEN_RETIRO";
            case "APORTE_A_GRUPO" -> "OBLIGACION_APORTE";
            case "DEVOLUCION" -> "AJUSTE";
            default -> "TRANSFERENCIA_P2P";
        };
    }

    BigDecimal saldo() {
        return dslFixtura
                .fetchOne("SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id = ?", suya)
                .get(0, BigDecimal.class);
    }

    /** Los de los tres conceptos en juego: el saldo sembrado puede dejar el suyo como operacion electronica. */
    int registrosDeLaPersona() {
        return contar(
                """
                SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                 WHERE usuario_id = ? AND concepto_operacion <> 'ELECTRONICA'
                """,
                persona);
    }

    static UUID cuentaUsd(String tipo, UUID usuario, boolean sobregiro) {
        return cuenta(tipo, usuario, sobregiro, "USD");
    }

    static UUID cuenta(String tipo, UUID usuario, boolean sobregiro, String moneda) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, saldo_disponible,
                     saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, ?, ?, ?, 'ACTIVA', 'ESTANDAR', 0, 0, ?, now(), 0)
                """,
                id,
                "UM-" + id.toString().substring(0, 12),
                tipo,
                usuario,
                moneda,
                sobregiro);
        return id;
    }
}
