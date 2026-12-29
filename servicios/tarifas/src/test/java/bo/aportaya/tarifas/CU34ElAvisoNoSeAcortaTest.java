package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-02 y R-TAR-08 frente a quien escribe directo en la base: con el rol del servicio y con dos transacciones. */
class CU34ElAvisoNoSeAcortaTest extends BaseDeTarifas {

    private static final String PRECIO =
            """
            UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'FIJO', valor_fijo = ?, valor_porcentual = NULL
             WHERE tarifario_id = ?
            """;

    private UUID redondeo;
    private UUID uno;
    private ContextoSesion ctx;

    /** R-TAR-30: la pone en vigencia alguien distinto de quien la publico. */
    private ContextoSesion activa;

    /** Rige la version 1 y cobra 5,00 fijos. */
    @BeforeEach
    void rigeLaUno() {
        redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        uno = fixtura.tarifarioBorrador("TAR-" + corto());
        fixtura.conceptoPorcentual(
                uno,
                fixtura.hechoGenerador("HECHO-" + corto()),
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0010",
                null,
                null,
                false,
                false);
        dslFixtura.execute(PRECIO, new BigDecimal("5.00"), uno);
        fixtura.activar(uno);
        ctx = contextoDe(fixtura.usuario());
        activa = otraPersona();
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "rechaza · con el rol del servicio, declararse siembra no deja agregar ni un concepto ni un tramo a lo que rige")
    void elServicioNoEsLaSiembra() {
        String concepto =
                """
                INSERT INTO tarifas.concepto_tarifa
                    (tarifario_id, hecho_generador_id, codigo, nombre_comercial, descripcion_usuario, metodo_calculo,
                     base_calculo, valor_fijo, sujeto_obligado, forma_cobro, momento_cobro, orden_aplicacion, activo)
                SELECT tarifario_id, hecho_generador_id, 'COM-MAS', 'Otro', 'Otro', 'FIJO', 'SIN_BASE', 25, 'ORGANIZADOR',
                       'COMPENSACION', 'AL_DEVENGAR', 0, true
                  FROM tarifas.concepto_tarifa WHERE tarifario_id = '%s'
                """
                        .formatted(uno);
        String tramo =
                """
                INSERT INTO tarifas.regla_tarifa (concepto_tarifa_id, orden, condicion, valor_fijo, vigente_desde)
                SELECT id, 1, '{}'::jsonb, 25, now() FROM tarifas.concepto_tarifa WHERE tarifario_id = '%s'
                """
                        .formatted(uno);
        for (String alta : new String[] {concepto, tramo}) {
            assertThat(comoElServicio(alta)).contains("R-TAR-02");
            assertThat(rechazaLaBase("SET LOCAL aportaya.semilla = 'si'; %s".formatted(alta)))
                    .as("la siembra, con el dueno, si")
                    .isEmpty();
        }
    }

    @Test
    @DisplayName(
            "rechaza mover la fecha, el tipo o los dias de un aviso dado, y uno nuevo empieza ahora aunque se le escriba otra fecha")
    void elPlazoNoSeAcorta() {
        UUID dos = publicada("INCREMENTO", 30);
        String cambio = "UPDATE tarifas.cambio_tarifario SET %s WHERE tarifario_nuevo_id = '%s'";
        for (String atajo : new String[] {
            "fecha_aviso = now() - interval '31 days'",
            "dias_preaviso = 1",
            "requiere_preaviso = false",
            "tipo_cambio = 'REDUCCION'",
            "fecha_aviso = NULL"
        }) {
            assertThat(rechazaLaBase(cambio.formatted(atajo, dos))).as(atajo).contains("R-TAR-08");
        }

        dslFixtura.execute("UPDATE catalogo.tarifario SET estado = 'BORRADOR' WHERE id = ?", dos);
        dslFixtura.execute(PRECIO, new BigDecimal("8.00"), dos);
        dslFixtura.execute(cambio.formatted("dias_preaviso = 10", dos));
        dslFixtura.execute(cambio.formatted("fecha_aviso = now() - interval '31 days'", dos));
        dslFixtura.execute("UPDATE catalogo.tarifario SET estado = 'EN_PREAVISO' WHERE id = ?", dos);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM tarifas.cambio_tarifario
                         WHERE tarifario_nuevo_id = ? AND fecha_aviso > now() - interval '1 minute' AND dias_preaviso = 10
                        """,
                        dos))
                .isEqualTo(1);
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");
    }

    @Test
    @DisplayName("rechaza una suba aunque se escriban a mano los precios avisados: la base conserva los del aviso")
    void losPreciosAvisadosNoSeEscriben() {
        UUID dos = publicada("INCREMENTO", 30);
        fixtura.adelantar(dos, 31);
        fixtura.sinReglas(PRECIO, new BigDecimal("9.00"), dos);
        transaccion.executeWithoutResult(t -> dsl.execute(
                "UPDATE tarifas.cambio_tarifario SET precios_avisados = tarifas.fn_tar_foto(?) WHERE tarifario_nuevo_id = ?",
                dos,
                dos));
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");
    }

    @Test
    @DisplayName(
            "concurrencia: quien pone en vigencia espera a quien esta editando el precio, y decide con el precio editado")
    void editarYDespuesActivar() {
        UUID dos = enBorrador("REDUCCION");
        assertThat(mientras(() -> dslFixtura.execute(PRECIO, new BigDecimal("50.00"), dos), () -> alEntrar(dos)))
                .isEqualTo("AP-CU34-01");
        assertThat(estado(uno)).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName("concurrencia: quien edita el precio espera a quien esta poniendo en vigencia, y ya no puede")
    void activarYDespuesEditar() {
        UUID dos = enBorrador("REDUCCION");
        assertThat(mientras(
                        () -> {
                            dslFixtura.execute(
                                    "UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO', vigente_hasta = now() WHERE id = ?",
                                    uno);
                            dslFixtura.execute(
                                    "UPDATE catalogo.tarifario SET estado = 'VIGENTE', puesto_vigente_por = ? WHERE id = ?",
                                    activa.usuarioId(),
                                    dos);
                        },
                        () -> comoElServicio(
                                """
                                UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'FIJO', valor_fijo = 50 WHERE tarifario_id = '%s'
                                """
                                        .formatted(dos))))
                .contains("R-TAR-02");
        assertThat(estado(dos)).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName("concurrencia: el aviso espera a quien esta cambiando el redondeo, y guarda el que queda")
    void elRedondeoSeTomaAlAvisar() {
        UUID propio = fixtura.politicaDeRedondeo("PROP-" + corto(), "0.01", "BANCARIO");
        UUID dos = enBorrador("REDUCCION");
        dslFixtura.execute(
                "UPDATE tarifas.concepto_tarifa SET politica_redondeo_id = ? WHERE tarifario_id = ?", propio, dos);
        mientras(
                () -> dslFixtura.execute(
                        "UPDATE tarifas.politica_redondeo SET unidad_minima = 1.00 WHERE id = ?", propio),
                () -> comoElServicio(
                        "UPDATE tarifas.cambio_tarifario SET fecha_aviso = now() WHERE tarifario_nuevo_id = '%s'"
                                .formatted(dos)));
        assertThat(contar(
                        """
                        SELECT (precios_avisados #>> '{conceptos,0,unidad}')::numeric::int
                          FROM tarifas.cambio_tarifario WHERE tarifario_nuevo_id = ?
                        """,
                        dos))
                .isEqualTo(1);
    }

    /** Deja {@code primero} sin confirmar, lanza {@code segundo}, comprueba que espera un candado y recien ahi confirma. */
    private String mientras(Runnable primero, Supplier<String> segundo) {
        CompletableFuture<String> otro = transaccionDelDueno.execute(t -> {
            primero.run();
            var enCurso = CompletableFuture.supplyAsync(segundo);
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (contar("SELECT count(*)::int FROM pg_locks WHERE NOT granted") == 0) {
                assertThat(System.nanoTime())
                        .as("la segunda espera a la primera")
                        .isLessThan(limite);
                assertThat(enCurso)
                        .as("la segunda no termina antes que la primera")
                        .isNotDone();
                java.util.concurrent.locks.LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(50));
            }
            return enCurso;
        });
        return otro.orTimeout(30, TimeUnit.SECONDS).join();
    }

    /** Con la conexion del servicio y la marca de la siembra puesta. Devuelve el error, o vacio si entro. */
    private String comoElServicio(String sql) {
        try {
            transaccion.executeWithoutResult(t -> {
                dsl.execute("SET LOCAL aportaya.semilla = 'si'");
                dsl.execute(sql);
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    private String estado(UUID version) {
        return dslFixtura
                .fetchOne("SELECT estado FROM catalogo.tarifario WHERE id = ?", version)
                .get(0, String.class);
    }

    private UUID enBorrador(String tipoCambio) {
        UUID version = publicada(tipoCambio, 0);
        dslFixtura.execute("UPDATE catalogo.tarifario SET estado = 'BORRADOR' WHERE id = ?", version);
        return version;
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID publicada(String tipoCambio, int dias) {
        var entrada = new EntradaPublicacion(
                uno,
                "Version nueva",
                tipoCambio,
                dias,
                ctx.usuarioId(),
                "ACTA-1",
                "https://aportaya.test/v",
                "b".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                BigDecimal.ZERO,
                0);
        return transaccion.execute(t -> tarifarioCU.publicar(entrada, ctx)).tarifarioNuevoId();
    }

    private String alEntrar(UUID version) {
        var error = catchThrowableOfType(
                ErrorDeNegocio.class, () -> transaccion.execute(t -> tarifarioCU.ponerVigente(version, activa)));
        return error == null ? "entra" : error.codigo().valor();
    }
}
