package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CanalesDeReembolso;
import bo.aportaya.aportes.aplicacion.DevolverRecargoPorDescargo;
import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo;
import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo.AtrasoDesestimado;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.RecargoPorDescargoRepositorio;
import bo.aportaya.aportes.trabajos.RecargosDeMoraDiarios;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Una cuota vencida con su recargo creado por la corrida diaria real. PostgreSQL real; datos sinteticos. */
abstract class BaseDeRecargoPorDescargo extends BaseDeAportes {

    private static final RecargosDeMoraDiarios DIARIO = new RecargosDeMoraDiarios(cobroCU);

    record Caso(UUID usuario, FixturaDeAportes.Obligacion cuota) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    Caso vencida() {
        UUID usuario = fixtura.usuario();
        var cuota = fixtura.obligacion(usuario, "500.00", -10);
        fixtura.politicaDeMora(cuota.grupoId(), 0, "PORCENTUAL", "2.00", "100.00");
        return new Caso(usuario, cuota);
    }

    void corridaDiaria() {
        transaccion.executeWithoutResult(t -> DIARIO.correr());
    }

    UUID recargoDe(Caso c) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ? AND tipo = 'RECARGO_MORA'",
                        c.cuota().id())
                .get(0, UUID.class);
    }

    int recargos(Caso c) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ?",
                c.cuota().id());
    }

    String estado(UUID obligacionId) {
        return dslFixtura
                .fetchOne("SELECT estado FROM aportes.obligacion_aporte WHERE id = ?", obligacionId)
                .get(0, String.class);
    }

    List<String> avisos(UUID recargoId) {
        return dslFixtura
                .fetch(
                        """
                        SELECT tipo || ' ' || (payload->>'monto') FROM aportes.evento_dominio
                         WHERE agregado_id = ? AND tipo LIKE 'aportes.recargo_%' AND tipo <> 'aportes.recargo_generado' ORDER BY 1
                        """,
                        recargoId)
                .getValues(0, String.class);
    }

    static QuitarRecargoPorDescargo quitarCU() {
        return new QuitarRecargoPorDescargo(
                new Datos(dsl),
                new ObligacionRepositorio(),
                new RecargoPorDescargoRepositorio(),
                new AuditoriaRepositorio(),
                new Outbox("aportes"),
                new Consumidos("aportes"),
                Reloj.delSistema());
    }

    static AtrasoDesestimado desestimado(Caso c) {
        return new AtrasoDesestimado(
                UUID.randomUUID(), UUID.randomUUID(), c.cuota().id(), c.usuario());
    }

    /** Con el rol de produccion, como el consumidor. */
    QuitarRecargoPorDescargo.Salida llega(AtrasoDesestimado e) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return quitarCU().procesar(e);
        });
    }

    int retomar() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return quitarCU().retomar(200, new Traza(UUID.randomUUID().toString()));
        });
    }

    static DevolverRecargoPorDescargo devolverCU() {
        return new DevolverRecargoPorDescargo(
                new Datos(dsl), new RecargoPorDescargoRepositorio(), reembolsoCU, new CanalesDeReembolso(false));
    }
}
