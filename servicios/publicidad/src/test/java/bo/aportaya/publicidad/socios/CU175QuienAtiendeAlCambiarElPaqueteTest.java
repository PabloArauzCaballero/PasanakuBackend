package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.aplicacion.DifundirMiembros;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.DifusionDeMiembrosRepositorio;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-175 y CU-145 · si el paquete deja de incluir el chat, nadie de esos negocios lo sigue atendiendo. PostgreSQL real. */
class CU175QuienAtiendeAlCambiarElPaqueteTest extends BaseDeSocios {

    private DifundirMiembros difundir;

    @BeforeEach
    void armar() {
        difundir = new DifundirMiembros(tx, new DifusionDeMiembrosRepositorio(), new Outbox("publicidad"));
    }

    private static long sinAvisar() {
        return Long.parseLong(uno("SELECT cuantos::text FROM aportes.fn_ops_accesos_de_negocio_sin_avisar()"));
    }

    private void todos() {
        while (difundir.correr(200) > 0 || sinAvisar() > 0) {
            Thread.onSpinWait();
        }
    }

    private static String ultimoRol(UUID usuario) {
        return uno(
                """
                SELECT payload->>'rol' FROM publicidad.evento_dominio
                 WHERE tipo = 'publicidad.miembro_de_socio_actualizado' AND payload->>'usuarioId' = ?
                 ORDER BY (payload->>'version')::bigint DESC LIMIT 1
                """,
                usuario.toString());
    }

    private static PaqueteDeSocio paquete(UUID id, String codigo, boolean chat, PaqueteDeSocio deAntes) {
        return new PaqueteDeSocio(
                id,
                codigo,
                "Paquete de prueba",
                "Sintetico",
                5,
                2,
                5,
                chat,
                true,
                true,
                true,
                Set.of(),
                "ACTIVO",
                deAntes == null ? 0 : deAntes.version(),
                0);
    }

    private PaqueteDeSocio conChat() {
        return cu175.crear(
                paquete(null, "CHAT_" + SECUENCIA.incrementAndGet(), true, null),
                UUID.randomUUID().toString(),
                sesionDe(usuario()));
    }

    private void habilitar(UUID socio, UUID paquete) {
        cu175.habilitar(socio, paquete, "Prueba", UUID.randomUUID().toString(), sesionDe(usuario()));
    }

    @Test
    @DisplayName("cuadre al editar el paquete: al sacarle el chat, a quien atendia le sale un aviso sin ese acceso")
    void editarVuelveAAvisar() {
        UUID socio = socioActivoConProducto();
        UUID atiende = vinculado(socio, "ATENCION");
        PaqueteDeSocio p = conChat();
        habilitar(socio, p.id());
        todos();
        assertThat(ultimoRol(atiende)).isEqualTo("ATENCION");
        cu175.editar(paquete(p.id(), p.codigo(), false, p), sesionDe(usuario()));
        todos();
        assertThat(ultimoRol(atiende)).isEqualTo("VENTAS");
    }

    @Test
    @DisplayName(
            "concurrencia: habilitar un paquete mientras otro le saca el chat espera a que termine, y el aviso sale sin ese acceso")
    void habilitarMientrasSeEdita() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID atiende = vinculado(socio, "ATENCION");
        todos();
        PaqueteDeSocio p = conChat();
        CompletableFuture<Void> habilitacion;
        try (var otra = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion()) {
            otra.setAutoCommit(false);
            try (var s = otra.prepareStatement(
                    "UPDATE publicidad.paquete_socio SET incluye_chat = FALSE, version = version + 1 WHERE id = ?")) {
                s.setObject(1, p.id());
                assertThat(s.executeUpdate()).isEqualTo(1);
            }
            habilitacion = CompletableFuture.runAsync(() -> habilitar(socio, p.id()));
            esperarBloqueo(habilitacion);
            otra.commit();
        }
        habilitacion.get(20, TimeUnit.SECONDS);
        todos();
        assertThat(ultimoRol(atiende)).isEqualTo("VENTAS");
    }

    /** Hasta que la habilitacion este esperando a la edicion, o termine sin esperarla. */
    private static void esperarBloqueo(CompletableFuture<Void> habilitacion) {
        while (!habilitacion.isDone()
                && contar(
                                "SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query LIKE ?",
                                "%paquete_socio%")
                        == 0) {
            Thread.onSpinWait();
        }
    }

    @Test
    @DisplayName(
            "cuadre de la alarma ALR-60: un cambio sin avisar se cuenta y, avisado, deja de contarse; quien vigila no lee la tabla")
    void laAlarmaLoCuenta() {
        UUID atiende = vinculado(socioActivoConProducto(), "ATENCION");
        todos();
        fixtura.transaction(t -> {
            t.dsl()
                    .execute(
                            "UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE usuario_id = ?",
                            atiende);
            assertThat(t.dsl()
                            .fetchOne("SELECT cuantos FROM aportes.fn_ops_accesos_de_negocio_sin_avisar()")
                            .get(0, Long.class))
                    .isEqualTo(1);
        });
        todos();
        assertThat(sinAvisar()).isZero();
        assertThat(
                        contar(
                                "SELECT count(*) FROM pg_roles WHERE rolname = 'rol_alarmas' AND has_function_privilege(oid, 'aportes.fn_ops_accesos_de_negocio_sin_avisar()', 'EXECUTE') AND NOT has_table_privilege(oid, 'publicidad.representante_socio_comercial', 'SELECT')"))
                .isEqualTo(1);
    }
}
