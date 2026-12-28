package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Dos personas que se transfieren a la vez en los dos sentidos: ninguna falla, ninguna se bloquea y cada una se avisa. */
class TransferenciasCruzadasRepositorioTest extends BaseDeBilletera {

    private static final int A_LA_VEZ = 8;
    private static final int CADA_UNO = 200;

    private final javax.sql.DataSource fuenteReal = ComoElServicio.conRol("svc_nucleo_financiero");
    private final DSLContext dslReal = DSL.using(new TransactionAwareDataSourceProxy(fuenteReal), SQLDialect.POSTGRES);
    private final TransactionTemplate real = new TransactionTemplate(new DataSourceTransactionManager(fuenteReal));
    private final LibroDeBilletera libro = new LibroDeBilletera();

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    @Test
    @DisplayName(
            "concurrencia: 1.600 cruzadas entre dos personas, los saldos vuelven a donde estaban y hay un aviso por cada una")
    void cruzadas() throws Exception {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID deAna = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("5000.00"));
        UUID deBeto = fixtura.billetera(beto, "ESTANDAR", new BigDecimal("5000.00"));
        int antes = AvisosDelLibro.total(dslFixtura);
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(A_LA_VEZ)) {
            var tareas = java.util.stream.IntStream.range(0, A_LA_VEZ)
                    .mapToObj(i -> hilos.submit(() -> {
                        for (int n = 0; n < CADA_UNO; n++) {
                            boolean ida = i % 2 == 0;
                            mover(
                                    "TRANSFERENCIA_P2P",
                                    "TRANSFERENCIA_P2P",
                                    ida ? deAna : deBeto,
                                    ida ? deBeto : deAna,
                                    "1.00",
                                    ida ? ana : beto);
                        }
                        return true;
                    }))
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isTrue();
            }
        }
        assertThat(AvisosDelLibro.total(dslFixtura)).isEqualTo(antes + A_LA_VEZ * CADA_UNO);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM nucleo_financiero.cuenta_billetera
                         WHERE id IN (?, ?) AND saldo_disponible = 5000
                        """,
                        deAna,
                        deBeto))
                .isEqualTo(2);
    }

    private UUID mover(String tipo, String origen, UUID desde, UUID hacia, String monto, UUID quien) {
        Dinero importe = Dinero.de(monto, Moneda.BOB);
        UUID id = UUID.randomUUID();
        return real.execute(t -> new Datos(dslReal)
                .conContexto(
                        contextoDe(quien),
                        d -> libro.registrarVinculada(
                                d,
                                id,
                                tipo,
                                origen,
                                UUID.randomUUID(),
                                "APP",
                                importe,
                                UUID.randomUUID().toString(),
                                Optional.of(quien),
                                List.of(Pata.debito(desde, importe, "prueba"), Pata.credito(hacia, importe, "prueba")),
                                new LibroDeBilletera.Vinculos(
                                        Optional.empty(), asientoDe(d, tipo, id, importe, contextoDe(quien))),
                                OffsetDateTime.now())));
    }

    /** R-CTB-19: una transferencia no entra sin su asiento. */
    private static Optional<UUID> asientoDe(DSLContext d, String tipo, UUID id, Dinero importe, ContextoSesion quien) {
        return "TRANSFERENCIA_P2P".equals(tipo)
                ? Optional.of(Datos.comoSistema(d, () -> FixturaDeEspejo.actual()
                        .transferencia()
                        .asentar(d, id, importe, UUID.randomUUID(), UUID.randomUUID(), quien)))
                : Optional.empty();
    }
}
