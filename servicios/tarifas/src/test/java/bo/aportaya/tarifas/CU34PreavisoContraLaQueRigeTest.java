package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-08: el preaviso se exige respecto de la version que rige, no de la anterior en la cadena. */
class CU34PreavisoContraLaQueRigeTest extends BaseDeTarifas {

    private String codigo;
    private UUID redondeo;
    private UUID uno;
    private ContextoSesion ctx;

    /** R-TAR-30: la pone en vigencia alguien distinto de quien la publico. */
    private ContextoSesion activa;

    @BeforeEach
    void rigeLaUno() {
        codigo = "TAR-" + corto();
        redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        uno = fixtura.tarifarioVigente(codigo);
        concepto(uno, "COM-SERV", "0.0030");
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
            "Dado un incremento con el preaviso sin cumplir y encima una rebaja que sigue mas cara que la que rige · Cuando se pone en vigencia la rebaja · Entonces AP-CU34-01 y sigue rigiendo la de antes")
    void laRebajaDeUnaQueNoRigio() {
        UUID dos = publicada(uno, "INCREMENTO", 30, "0.0060");
        UUID tres = publicada(dos, "REDUCCION", 0, "0.0050");

        assertThat(alEntrar(tres)).isEqualTo("AP-CU34-01");
        assertThat(rige()).isEqualTo(uno);
        // La base tampoco, aunque la anterior ya se haya cerrado en la misma operacion.
        assertThat(rechazaLaBase(cerrarYAbrir(tres))).contains("R-TAR-08");
        assertThat(rige()).isEqualTo(uno);
    }

    @Test
    @DisplayName(
            "Dado un incremento con su preaviso cumplido y una rebaja publicada encima · Cuando entran una despues de la otra · Entonces rige la rebaja")
    void despuesDelPreaviso() {
        UUID dos = publicada(uno, "INCREMENTO", 30, "0.0060");
        UUID tres = publicada(dos, "REDUCCION", 0, "0.0050");
        fixtura.adelantar(dos, 31);

        assertThat(alEntrar(dos)).isEqualTo("entra");
        assertThat(alEntrar(tres)).isEqualTo("entra");
        assertThat(rige()).isEqualTo(tres);
    }

    @Test
    @DisplayName(
            "Dado una rebaja respecto de la version que rige con un incremento sin entrar en el medio · Cuando se la pone en vigencia · Entonces entra sin preaviso")
    void laRebajaLegitima() {
        UUID dos = publicada(uno, "INCREMENTO", 30, "0.0060");
        UUID tres = publicada(dos, "REDUCCION", 0, "0.0020");

        assertThat(alEntrar(tres)).isEqualTo("entra");
        assertThat(rige()).isEqualTo(tres);
    }

    @Test
    @DisplayName(
            "Dado un tarifario que no reemplaza a ninguno · Cuando se lo pone en vigencia · Entonces entra sin preaviso")
    void laPrimera() {
        String nuevo = "TAR-" + corto();
        UUID primera = fixtura.tarifarioBorrador(nuevo);
        concepto(primera, "COM-SERV", "0.0030");

        assertThat(rechazaLaBase(abrir(primera))).isEmpty();
    }

    @Test
    @DisplayName("rechaza una suba o un concepto nuevo publicados como rebaja; lo mismo que rige entra")
    void loQueCuentaEsElPrecio() {
        UUID dos = publicada(uno, "REDUCCION", 0, "0.0031");
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");

        precio(dos, "0.0030");
        fixtura.corregir(dos, () -> concepto(dos, "COM-NUEVA", "0.0010"));
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");
        assertThat(rechazaLaBase(cerrarYAbrir(dos))).contains("R-TAR-08");

        editar(dos, "DELETE FROM tarifas.concepto_tarifa WHERE codigo = 'COM-NUEVA' AND tarifario_id = ?", dos);
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName("rechaza si algun importe paga mas: cuentan el piso, el techo y cada tramo")
    void elPisoElTechoYLosTramos() {
        UUID dos = publicada(uno, "REDUCCION", 0, "0.0020");
        editar(dos, "UPDATE tarifas.concepto_tarifa SET monto_minimo = 1.00 WHERE tarifario_id = ?", dos);
        assertThat(alEntrar(dos)).as("un importe chico paga el piso").isEqualTo("AP-CU34-01");

        editar(
                dos,
                "UPDATE tarifas.concepto_tarifa SET monto_minimo = NULL, monto_maximo = 5.00 WHERE tarifario_id = ?",
                dos);
        UUID tramo = UUID.randomUUID();
        editar(
                dos,
                """
                INSERT INTO tarifas.regla_tarifa
                    (id, concepto_tarifa_id, orden, condicion, monto_base_desde, monto_base_hasta, valor_porcentual,
                     monto_maximo, vigente_desde)
                SELECT ?, id, 1, '{}'::jsonb, 100.00, 200.00, 0.0040, 50.00, now() - interval '1 day'
                  FROM tarifas.concepto_tarifa WHERE tarifario_id = ?
                """,
                tramo,
                dos);
        assertThat(alEntrar(dos)).as("un tramo del medio paga mas").isEqualTo("AP-CU34-01");

        editar(dos, "UPDATE tarifas.regla_tarifa SET valor_porcentual = 0.0030 WHERE id = ?", tramo);
        assertThat(alEntrar(dos)).isEqualTo("entra");
    }

    @Test
    @DisplayName("rechaza un preaviso de cero dias, y uno ya guardado no habilita una suba")
    void ceroDiasNoAvisa() {
        var error = catchThrowableOfType(ErrorDeNegocio.class, () -> publicada(uno, "INCREMENTO", 0, "0.0060"));
        assertThat(error.codigo().valor()).isEqualTo("AP-CU34-01");

        UUID dos = publicada(uno, "INCREMENTO", 1, "0.0060");
        fixtura.sinReglas("UPDATE tarifas.cambio_tarifario SET dias_preaviso = 0 WHERE tarifario_nuevo_id = ?", dos);
        assertThat(alEntrar(dos)).isEqualTo("AP-CU34-01");
        assertThat(rechazaLaBase(cerrarYAbrir(dos))).contains("R-TAR-08");
    }

    @Test
    @DisplayName("rechaza sin aviso un impuesto que hoy no se paga, aunque empiece despues")
    void elImpuestoQueEmpiezaDespues() {
        UUID dos = publicada(uno, "REDUCCION", 0, "0.0030");
        editar(
                dos,
                """
                UPDATE tarifas.concepto_tarifa SET sujeto_obligado = 'ORGANIZADOR' WHERE tarifario_id = ?
                """,
                dos);
        assertThat(alEntrar(dos)).as("cambia quien paga").isEqualTo("AP-CU34-01");

        UUID otra = fixtura.tarifarioBorrador("TAR-" + corto());
        UUID hecho = fixtura.hechoGenerador("HECHO-" + corto());
        UUID gravada = fixtura.tarifarioBorrador("TAR-" + corto());
        delOrganizador(otra, hecho, false);
        delOrganizador(gravada, hecho, true);
        // Fecha propia y todo se deshace: el catalogo de impuestos lo comparten las demas pruebas.
        assertThat(subeConElIvaDesdeDentroDeDiezDias(otra, gravada)).isTrue();
        assertThat(subeConElIvaDesdeDentroDeDiezDias(gravada, otra)).isFalse();
    }

    private boolean subeConElIvaDesdeDentroDeDiezDias(UUID deHoy, UUID nueva) {
        return transaccionDelDueno.execute(estado -> {
            dslFixtura.execute("ALTER TABLE catalogo.impuesto DISABLE TRIGGER ALL");
            dslFixtura.execute("DELETE FROM catalogo.impuesto WHERE codigo IN ('IVA', 'IT')");
            dslFixtura.execute(
                    """
                    INSERT INTO catalogo.impuesto (codigo, nombre, alicuota, tipo_calculo, base_legal, vigente_desde)
                    VALUES ('IT', 'IT', 0.03, 'SOBRE_PRECIO', 'Prueba', current_date + 10)
                    """);
            boolean sube = dslFixtura
                    .fetchOne(
                            "SELECT tarifas.fn_tar_sube_precio(tarifas.fn_tar_foto(?), tarifas.fn_tar_foto(?), now())",
                            deHoy,
                            nueva)
                    .get(0, Boolean.class);
            estado.setRollbackOnly();
            return sube;
        });
    }

    private void delOrganizador(UUID tarifario, UUID hecho, boolean gravado) {
        fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-ORG",
                "0.0030",
                null,
                null,
                false,
                false,
                "ORGANIZADOR");
        // Con IVA no existe el precio «aparte»: el impuesto que puede empezar sumandose es el IT.
        dslFixtura.execute(
                "UPDATE tarifas.concepto_tarifa SET gravado_it = ? WHERE tarifario_id = ?", gravado, tarifario);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private UUID concepto(UUID tarifario, String codigoDelConcepto, String porcentaje) {
        return fixtura.conceptoPorcentual(
                tarifario,
                fixtura.hechoGenerador("HECHO-" + corto()),
                redondeo,
                facturacion.cuentaDeIngreso(),
                codigoDelConcepto,
                porcentaje,
                null,
                null,
                false,
                false);
    }

    private UUID publicada(UUID base, String tipoCambio, int dias, String porcentaje) {
        var entrada = new EntradaPublicacion(
                base,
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
        UUID nueva =
                transaccion.execute(t -> tarifarioCU.publicar(entrada, ctx)).tarifarioNuevoId();
        precio(nueva, porcentaje);
        return nueva;
    }

    private void precio(UUID tarifario, String porcentaje) {
        editar(
                tarifario,
                "UPDATE tarifas.concepto_tarifa SET valor_porcentual = ? WHERE tarifario_id = ?",
                new BigDecimal(porcentaje),
                tarifario);
    }

    private void editar(UUID tarifario, String sql, Object... valores) {
        fixtura.corregir(tarifario, () -> dslFixtura.execute(sql, valores));
    }

    private String alEntrar(UUID version) {
        var error = catchThrowableOfType(
                ErrorDeNegocio.class, () -> transaccion.execute(t -> tarifarioCU.ponerVigente(version, activa)));
        return error == null ? "entra" : error.codigo().valor();
    }

    private UUID rige() {
        return dslFixtura
                .fetchOne("SELECT id FROM catalogo.tarifario WHERE codigo = ? AND estado = 'VIGENTE'", codigo)
                .get(0, UUID.class);
    }

    private String abrir(UUID version) {
        return """
                UPDATE catalogo.tarifario
                   SET estado = 'VIGENTE', publicado_en = now(), url_publicacion = 'https://aportaya.test/v',
                       hash_documento = repeat('a', 64), aprobado_por = COALESCE(aprobado_por, '%s'),
                       puesto_vigente_por = '%s'
                 WHERE id = '%s'
                """
                .formatted(fixtura.usuario(), fixtura.usuario(), version);
    }

    private String cerrarYAbrir(UUID version) {
        return "UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO', vigente_hasta = now() WHERE id = '%s';%s"
                .formatted(uno, abrir(version));
    }
}
