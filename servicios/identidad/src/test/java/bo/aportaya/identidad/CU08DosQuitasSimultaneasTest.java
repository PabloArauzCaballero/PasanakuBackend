package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 268 · dos personas distintas aprueban a la vez quitar a los dos ultimos superusuarios. Transacciones reales y
 * confirmadas, con el rol {@code svc_identidad}.
 */
class CU08DosQuitasSimultaneasTest extends BaseDeSuperusuarios {

    private List<UUID> ajenas = List.of();
    private final List<UUID> propias = new ArrayList<>();
    private final List<UUID> pedidos = new ArrayList<>();

    /** La base es compartida: los superusuarios de otras pruebas se apartan y se devuelven al terminar. */
    @BeforeEach
    void apartar() {
        ajenas = semilla.fetch(
                        """
                        UPDATE identidad.asignacion_rol a SET revocada_en = now(), motivo_revocacion = 'apartada por CU08DosQuitas'
                          FROM identidad.rol r
                         WHERE r.id = a.rol_id AND r.codigo = 'SUPER_ADMIN' AND a.revocada_en IS NULL
                        RETURNING a.id
                        """)
                .getValues(0, UUID.class);
    }

    @AfterEach
    void devolver() {
        // Las demas pruebas cuentan las solicitudes de la base compartida.
        pedidos.forEach(p -> semilla.execute("DELETE FROM identidad.solicitud_cambio_rol WHERE id = ?", p));
        propias.forEach(p -> semilla.execute("UPDATE identidad.usuario SET estado = 'ELIMINADO' WHERE id = ?", p));
        ajenas.forEach(a -> semilla.execute(
                "UPDATE identidad.asignacion_rol SET revocada_en = NULL, motivo_revocacion = NULL WHERE id = ?", a));
    }

    @RepeatedTest(5)
    @DisplayName("concurrencia: dos quitas aprobadas a la vez a los dos ultimos superusuarios dejan siempre a uno")
    void quedaUno() throws Exception {
        UUID uno = mia(superusuario());
        UUID otro = mia(superusuario());
        UUID quitaUno = pedirQuitar(uno);
        UUID quitaOtro = pedirQuitar(otro);
        UUID aprueba = mia(operador());
        UUID apruebaOtro = mia(operador());

        var fuente = ComoElServicio.conRol("svc_identidad");
        var transaccionReal = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var reales = new CU135GobernarRoles(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new RolesPersonalizadosRepositorio(),
                accesos,
                DOBLE_DE_STEP_UP,
                Avisos.deIdentidad(),
                Reloj.delSistema());
        var largada = new CyclicBarrier(2);
        List<String> salidas = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(2)) {
            List<Future<String>> actos = List.of(
                    hilos.submit(() -> aprobar(reales, transaccionReal, largada, quitaUno, aprueba)),
                    hilos.submit(() -> aprobar(reales, transaccionReal, largada, quitaOtro, apruebaOtro)));
            for (var acto : actos) {
                salidas.add(acto.get(30, TimeUnit.SECONDS));
            }
        }

        assertThat(salidas).containsExactlyInAnyOrder("APLICADO", "AP-CU08-21");
        assertThat(asignaciones(uno) + asignaciones(otro)).isEqualTo(1);
    }

    private static String aprobar(
            CU135GobernarRoles reales, TransactionTemplate tx, CyclicBarrier largada, UUID solicitud, UUID quien)
            throws Exception {
        largada.await(20, TimeUnit.SECONDS);
        try {
            return tx.execute(e -> reales.aprobar(solicitud, MOTIVO, EVIDENCIA, como(quien)))
                    .estado();
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
    }

    private UUID pedirQuitar(UUID persona) {
        UUID quien = mia(operador());
        UUID pedido =
                transaccion.execute(e -> quitar(quien, persona)).solicitudId().orElseThrow();
        pedidos.add(pedido);
        return pedido;
    }

    private UUID mia(UUID persona) {
        propias.add(persona);
        return persona;
    }
}
