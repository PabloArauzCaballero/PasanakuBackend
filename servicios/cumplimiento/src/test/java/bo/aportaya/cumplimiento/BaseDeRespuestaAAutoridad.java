package bo.aportaya.cumplimiento;

import bo.aportaya.cumplimiento.aplicacion.CU45AtenderRequerimiento.EntradaRequerimiento;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas de R-UIF-15: un oficio registrado y el rol real del servicio. */
abstract class BaseDeRespuestaAAutoridad extends EscenarioDeAcciones {

    protected static final String URL = "https://oficios.example/r/1";
    protected static final String HUELLA = "b".repeat(64);
    protected static final String OTRA_HUELLA = "c".repeat(64);

    protected ContextoSesion prepara;
    protected ContextoSesion aprueba;
    protected UUID oficio;

    @BeforeEach
    void unOficioRegistrado() {
        prepara = operador(fixtura.usuario());
        aprueba = operador(fixtura.usuario());
        oficio = registrar(prepara, OffsetDateTime.now(ZoneOffset.UTC).plusDays(5));
    }

    protected UUID registrar(ContextoSesion quien, OffsetDateTime plazo) {
        UUID id = comoServicio(() -> acciones()
                        .registrarRequerimiento(
                                new EntradaRequerimiento(
                                        "FISCALIA",
                                        "DOS-" + UUID.randomUUID().toString().substring(0, 10),
                                        plazo,
                                        null,
                                        "Movimientos de enero a junio de 2026, sinteticos",
                                        "https://oficios.example/1",
                                        "a".repeat(64),
                                        false),
                                quien))
                .salida();
        return borrarAlTerminar("requerimiento_autoridad", id);
    }

    protected String estado() {
        return dslFixtura
                .fetchSingle("SELECT estado FROM cumplimiento.requerimiento_autoridad WHERE id = ?", oficio)
                .get(0, String.class);
    }

    protected int eventos(String tipo) {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                tipo,
                oficio);
    }

    protected static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return acto.get();
        });
    }

    protected static void rechazaLaBase(ContextoSesion quien, String sql, Object... valores) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> comoServicio(() -> {
                    dsl.execute(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'BACKOFFICE', true)",
                            quien.usuarioId().toString());
                    return dsl.execute(sql, valores);
                }))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("R-UIF-15");
    }
}
