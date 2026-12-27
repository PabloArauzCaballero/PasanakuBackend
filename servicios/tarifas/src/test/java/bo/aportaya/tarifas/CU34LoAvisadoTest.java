package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-02 y R-TAR-08: lo que entra es lo que se aviso, y desde el aviso no se edita. */
class CU34LoAvisadoTest extends BaseDeTarifas {

    private static final String FIJO =
            """
            UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'FIJO', valor_fijo = ?, valor_porcentual = NULL
             WHERE tarifario_id = ?
            """;

    private String codigo;
    private UUID redondeo;
    private UUID hecho;
    private UUID uno;
    private ContextoSesion ctx;

    /** Rige la version 1 y cobra 5,00 fijos. */
    @BeforeEach
    void rigeLaUno() {
        codigo = "TAR-" + corto();
        redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        hecho = fixtura.hechoGenerador("HECHO-" + corto());
        uno = fixtura.tarifarioBorrador(codigo);
        concepto(uno, hecho, "COM-SERV");
        dslFixtura.execute(FIJO, new BigDecimal("5.00"), uno);
        fixtura.activar(uno);
        ctx = contextoDe(fixtura.usuario());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "Dado un incremento ya avisado · Cuando se cambian sus precios durante el preaviso · Entonces la base lo rechaza, y corregirlo pide un aviso nuevo con su plazo entero")
    void loAvisadoNoSeEdita() {
        UUID dos = publicada("INCREMENTO", 30);
        assertThat(rechazaLaBase(
                        "UPDATE tarifas.concepto_tarifa SET valor_fijo = 50 WHERE tarifario_id = '%s'".formatted(dos)))
                .contains("R-TAR-02");
        venceElPlazo(dos, 31);

        fixtura.corregir(dos, () -> dslFixtura.execute(FIJO, new BigDecimal("50.00"), dos));
        assertThat(alEntrar(dos)).as("el plazo arranca de nuevo").isEqualTo("AP-CU34-01");
        venceElPlazo(dos, 31);
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName("rechaza lo que cobra mas de lo que se aviso, aunque el plazo este cumplido; si cobra menos entra")
    void loQueEntraEsLoQueSeAviso() {
        UUID dos = publicada("INCREMENTO", 30);
        fixtura.corregir(dos, () -> dslFixtura.execute(FIJO, new BigDecimal("8.00"), dos));
        venceElPlazo(dos, 31);

        // Por fuera del servicio y del trigger que congela: la comparacion es la segunda barrera.
        sinCongelar(() -> dslFixtura.execute(FIJO, new BigDecimal("9.00"), dos));
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");
        assertThat(rechazaLaBase(abrir(dos))).contains("R-TAR-08").contains("lo que se avisó");

        sinCongelar(() -> dslFixtura.execute(FIJO, new BigDecimal("7.00"), dos));
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName("rechaza un incremento del que no quedo guardado que se aviso; uno que no sube entra")
    void unAvisoDeAntes() {
        UUID dos = publicada("INCREMENTO", 30);
        fixtura.corregir(dos, () -> dslFixtura.execute(FIJO, new BigDecimal("8.00"), dos));
        venceElPlazo(dos, 31);
        sinCongelar(() -> dslFixtura.execute(
                "UPDATE tarifas.cambio_tarifario SET precios_avisados = NULL WHERE tarifario_nuevo_id = ?", dos));
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");

        sinCongelar(() -> dslFixtura.execute(FIJO, new BigDecimal("5.00"), dos));
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName("rechaza agregar, editar o borrar conceptos y tramos de lo que rige, y tocar su moneda o su redondeo")
    void loQueRigeNoSeToca() {
        String tramo =
                """
                INSERT INTO tarifas.regla_tarifa (concepto_tarifa_id, orden, condicion, valor_fijo, vigente_desde)
                SELECT id, 1, '{}'::jsonb, 99, now() FROM tarifas.concepto_tarifa WHERE tarifario_id = '%s'
                """
                        .formatted(uno);
        assertThat(rechazaLaBase(tramo)).contains("R-TAR-02");
        sinCongelar(() -> dslFixtura.execute(tramo));
        UUID puesto = dslFixtura
                .fetchOne(
                        """
                        SELECT r.id FROM tarifas.regla_tarifa r JOIN tarifas.concepto_tarifa c ON c.id = r.concepto_tarifa_id
                         WHERE c.tarifario_id = ?
                        """,
                        uno)
                .get(0, UUID.class);
        assertThat(rechazaLaBase("UPDATE tarifas.regla_tarifa SET valor_fijo = 98 WHERE id = '%s'".formatted(puesto)))
                .contains("R-TAR-02");
        assertThat(rechazaLaBase("DELETE FROM tarifas.regla_tarifa WHERE id = '%s'".formatted(puesto)))
                .contains("R-TAR-02");
        assertThat(rechazaLaBase("UPDATE catalogo.tarifario SET moneda_base = 'USD' WHERE id = '%s'".formatted(uno)))
                .contains("R-TAR-02");
        assertThat(rechazaLaBase("UPDATE catalogo.tarifario SET estado = 'BORRADOR' WHERE id = '%s'".formatted(uno)))
                .contains("R-TAR-02");
        assertThat(rechazaLaBase(
                        "UPDATE tarifas.politica_redondeo SET unidad_minima = 10 WHERE id = '%s'".formatted(redondeo)))
                .contains("R-TAR-02");
    }

    @Test
    @DisplayName("rechaza que una version nazca rigiendo; la siembra puede y un servicio que se haga pasar por ella no")
    void nadieNaceRigiendo() {
        String nace =
                """
                INSERT INTO catalogo.tarifario (codigo, version, nombre, estado, moneda_base, vigente_desde, dias_preaviso,
                                                publicado_en, url_publicacion, hash_documento)
                VALUES ('NACE-%s', 1, 'Directa', 'VIGENTE', 'BOB', now(), 0, now(), 'https://x.test', repeat('d', 64));
                """
                        .formatted(corto());
        assertThat(rechazaLaBase(nace)).contains("R-TAR-08");
        assertThat(rechazaLaBase("SET LOCAL aportaya.semilla = 'si'; %s".formatted(nace)))
                .isEmpty();
        assertThat(rechazaLaBase("SET LOCAL aportaya.semilla = 'si'; SET LOCAL ROLE svc_tarifas; %s".formatted(nace)))
                .contains("R-TAR-08");
    }

    @Test
    @DisplayName("rechaza como rebaja el mismo numero en otra moneda; un concepto nuevo que no cobra no es una suba")
    void laMonedaYLoGratuito() {
        UUID dos = publicada("REDUCCION", 0);
        fixtura.corregir(
                dos, () -> dslFixtura.execute("UPDATE catalogo.tarifario SET moneda_base = 'USD' WHERE id = ?", dos));
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");

        fixtura.corregir(dos, () -> {
            dslFixtura.execute("UPDATE catalogo.tarifario SET moneda_base = 'BOB' WHERE id = ?", dos);
            UUID gratis = concepto(dos, fixtura.hechoGenerador("GRATIS-" + corto()), "COM-GRATIS");
            dslFixtura.execute(
                    "UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'GRATUITO', valor_porcentual = NULL WHERE id = ?",
                    gratis);
        });
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName(
            "rechaza una sustituida sin fecha de cierre, y compara con la ultima que rigio aunque haya otra sin fecha")
    void laUltimaQueRigio() {
        assertThat(rechazaLaBase("UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO' WHERE id = '%s'".formatted(uno)))
                .contains("ck_tarifario_sustituido_cerrado");

        // Una de antes del CHECK, cara y sin fecha: no es la ultima que rigio.
        UUID vieja = fixtura.tarifarioBorrador("OTRO-" + corto());
        dslFixtura.execute("UPDATE catalogo.tarifario SET codigo = ?, version = 0 WHERE id = ?", codigo, vieja);
        concepto(vieja, hecho, "COM-SERV");
        dslFixtura.execute(FIJO, new BigDecimal("50.00"), vieja);
        UUID dos = publicada("REDUCCION", 0);
        fixtura.corregir(dos, () -> dslFixtura.execute(FIJO, new BigDecimal("20.00"), dos));
        String sinFecha =
                """
                ALTER TABLE catalogo.tarifario DROP CONSTRAINT ck_tarifario_sustituido_cerrado;
                UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO' WHERE id = '%s';
                UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO', vigente_hasta = now() WHERE id = '%s';
                %s
                """;
        assertThat(rechazaLaBase(sinFecha.formatted(vieja, uno, abrir(dos)))).contains("R-TAR-08");
    }

    @Test
    @DisplayName("rechaza con AP-CU34-01, y no con el error de la base, lo que solo el trigger alcanza a ver")
    void elErrorDeLaBaseEsElDelNegocio() {
        UUID dos = publicada("INCREMENTO", 30);
        var error = catchThrowableOfType(
                ErrorDeNegocio.class,
                () -> transaccion.execute(
                        t -> new CambioTarifarioRepositorio().cambiarEstado(dsl, dos, "EN_PREAVISO", "VIGENTE")));
        assertThat(error.codigo().valor()).isEqualTo("AP-CU34-01");
    }

    @Test
    @DisplayName("rechaza dos conceptos activos con el mismo hecho y orden: cual cotiza dependeria del azar")
    void unSoloConceptoPorHechoYOrden() {
        UUID borrador = fixtura.tarifarioBorrador("DOS-" + corto());
        concepto(borrador, hecho, "COM-UNO");
        String otro =
                """
                INSERT INTO tarifas.concepto_tarifa
                    (tarifario_id, hecho_generador_id, codigo, nombre_comercial, descripcion_usuario, metodo_calculo,
                     base_calculo, valor_fijo, sujeto_obligado, forma_cobro, momento_cobro, orden_aplicacion, activo)
                VALUES ('%s', '%s', 'COM-DOS', 'Otro', 'Otro', 'FIJO', 'SIN_BASE', 70, 'ORGANIZADOR', 'COMPENSACION',
                        'AL_DEVENGAR', 1, %s)
                """;
        assertThat(rechazaLaBase(otro.formatted(borrador, hecho, true))).contains("uq_concepto_tarifa_hecho_orden");
        assertThat(rechazaLaBase(otro.formatted(borrador, hecho, false))).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un escalonado al que la version nueva le saca un tramo · Cuando se la pone en vigencia · Entonces AP-CU34-08 y sigue rigiendo la de antes")
    void elTramoQueFalta() {
        UUID dos = publicada("REDUCCION", 0);
        fixtura.corregir(dos, () -> {
            dslFixtura.execute(
                    """
                    UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'ESCALONADO_POR_TRAMO', valor_fijo = NULL,
                           valor_porcentual = NULL WHERE tarifario_id = ?
                    """,
                    dos);
            tramo(dos, 1, null, "100.00");
        });
        assertThat(alEntrar(dos)).as("desde 100,00 no tiene precio").isEqualTo("AP-CU34-08");
        assertThat(contar("SELECT count(*)::int FROM catalogo.tarifario WHERE id = ? AND estado = 'VIGENTE'", uno))
                .isEqualTo(1);

        fixtura.corregir(dos, () -> tramo(dos, 2, "100.00", null));
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    private void tramo(UUID tarifario, int orden, String desde, String hasta) {
        dslFixtura.execute(
                """
                INSERT INTO tarifas.regla_tarifa
                    (concepto_tarifa_id, orden, condicion, monto_base_desde, monto_base_hasta, valor_fijo, vigente_desde)
                SELECT id, ?, '{}'::jsonb, ?::numeric, ?::numeric, 5.00, now() - interval '1 day'
                  FROM tarifas.concepto_tarifa WHERE tarifario_id = ?
                """,
                orden,
                desde,
                hasta,
                tarifario);
    }

    private void sinCongelar(Runnable cambio) {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            cambio.run();
        });
    }

    private void venceElPlazo(UUID version, int dias) {
        dslFixtura.execute(
                "UPDATE tarifas.cambio_tarifario SET fecha_aviso = now() - make_interval(days => ?) WHERE tarifario_nuevo_id = ?",
                dias,
                version);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID concepto(UUID tarifario, UUID deQue, String codigoDelConcepto) {
        return fixtura.conceptoPorcentual(
                tarifario,
                deQue,
                redondeo,
                facturacion.cuentaDeIngreso(),
                codigoDelConcepto,
                "0.0010",
                null,
                null,
                false,
                false);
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
                ErrorDeNegocio.class, () -> transaccion.execute(t -> tarifarioCU.ponerVigente(version, ctx)));
        return error == null ? "entra" : error.codigo().valor();
    }

    private String abrir(UUID version) {
        return "UPDATE catalogo.tarifario SET estado = 'VIGENTE' WHERE id = '%s'".formatted(version);
    }
}
