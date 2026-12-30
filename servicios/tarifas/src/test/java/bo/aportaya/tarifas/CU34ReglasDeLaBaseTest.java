package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · lo que la base no admite de una version, venga de donde venga (R-TAR-03 y R-TAR-08). */
class CU34ReglasDeLaBaseTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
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
        // A un servicio lo frena antes la regla de las dos personas (R-TAR-30), con o sin la marca de la siembra.
        assertThat(rechazaLaBase("SET LOCAL aportaya.semilla = 'si'; SET LOCAL ROLE svc_tarifas; %s".formatted(nace)))
                .contains("R-TAR-30");
    }

    @Test
    @DisplayName("rechaza dos conceptos activos con el mismo hecho y orden: cual cotiza dependeria del azar")
    void unSoloConceptoPorHechoYOrden() {
        UUID borrador = fixtura.tarifarioBorrador("DOS-" + corto());
        UUID hecho = fixtura.hechoGenerador("HECHO-" + corto());
        fixtura.conceptoPorcentual(
                borrador, hecho, null, facturacion.cuentaDeIngreso(), "COM-UNO", "0.0010", null, null, false, false);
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
    @DisplayName("rechaza un redondeo por debajo del centavo o que no cae en centavos justos")
    void elRedondeoEsDeCentavos() {
        for (String unidad : new String[] {"0.0050", "0.0150", "0"}) {
            assertThat(rechazaLaBase(
                            """
                            INSERT INTO tarifas.politica_redondeo (codigo, moneda, unidad_minima, modo, aplica_a)
                            VALUES ('MAL', 'BOB', %s, 'ARRIBA', 'COMISION')
                            """
                                    .formatted(unidad)))
                    .as(unidad)
                    .contains("ck_politica_redondeo_centavo");
        }
    }

    @Test
    @DisplayName(
            "rechaza cambiar el codigo o la version de lo publicado, sustituir lo que nunca rigio y mover la fecha de cierre")
    void loQueDiceContraCualSeCompara() {
        UUID rige = fixtura.tarifarioBorrador("COD-" + corto());
        String cambio = "UPDATE catalogo.tarifario SET %s WHERE id = '%s'";
        assertThat(rechazaLaBase(cambio.formatted("codigo = 'OTRO-1'", rige))).isEmpty();
        assertThat(rechazaLaBase(cambio.formatted("estado = 'SUSTITUIDO', vigente_hasta = now()", rige)))
                .contains("R-TAR-02")
                .contains("nunca rigió");
        assertThat(rechazaLaBase(cambio.formatted("estado = 'ARCHIVADO', vigente_hasta = now()", rige)))
                .contains("nunca rigió");
        fixtura.activar(rige);
        assertThat(rechazaLaBase(cambio.formatted("codigo = 'OTRO-1'", rige))).contains("R-TAR-02");
        assertThat(rechazaLaBase(cambio.formatted("version = 9", rige))).contains("R-TAR-02");

        dslFixtura.execute(cambio.formatted("estado = 'SUSTITUIDO', vigente_hasta = now()", rige));
        assertThat(rechazaLaBase(cambio.formatted("vigente_hasta = now() - interval '9 days'", rige)))
                .contains("R-TAR-02");
    }

    @Test
    @DisplayName("rechaza cerrar la que rige con una fecha anterior a la de otra que ya se cerro")
    void elCierreNoVaParaAtras() {
        String codigo = "CIE-" + corto();
        String cierra =
                "UPDATE catalogo.tarifario SET estado = '%s', vigente_hasta = now() - interval '%s' WHERE id = '%s'";
        UUID primera = fixtura.tarifarioBorrador(codigo);
        fixtura.activar(primera);
        dslFixtura.execute(cierra.formatted("SUSTITUIDO", "2 days", primera));
        UUID segunda = fixtura.tarifarioBorrador("X" + codigo);
        dslFixtura.execute("UPDATE catalogo.tarifario SET codigo = ?, version = 2 WHERE id = ?", codigo, segunda);
        fixtura.activar(segunda);
        for (String estado : new String[] {"SUSTITUIDO", "ARCHIVADO"}) {
            assertThat(rechazaLaBase(cierra.formatted(estado, "3 days", segunda)))
                    .as(estado)
                    .contains("R-TAR-02");
            assertThat(rechazaLaBase(cierra.formatted(estado, "1 day", segunda)))
                    .as(estado)
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("rechaza un cierre en el futuro; hasta un minuto es diferencia de reloj, y queda despues del ultimo")
    void elCierreEsAhora() {
        String codigo = "FUT-" + corto();
        String cierra =
                "UPDATE catalogo.tarifario SET estado = 'SUSTITUIDO', vigente_hasta = now() + interval '%s' WHERE id = '%s'";
        UUID primera = fixtura.tarifarioBorrador(codigo);
        fixtura.activar(primera);
        assertThat(rechazaLaBase(cierra.formatted("2 hours", primera)))
                .contains("R-TAR-02")
                .contains("futura");
        dslFixtura.execute(cierra.formatted("30 seconds", primera));

        UUID segunda = fixtura.tarifarioBorrador("X" + codigo);
        dslFixtura.execute("UPDATE catalogo.tarifario SET codigo = ?, version = 2 WHERE id = ?", codigo, segunda);
        fixtura.activar(segunda);
        dslFixtura.execute(cierra.formatted("0 seconds", segunda));
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM catalogo.tarifario a JOIN catalogo.tarifario b ON b.codigo = a.codigo
                         WHERE a.id = ? AND b.id = ? AND b.vigente_hasta > a.vigente_hasta
                           AND b.vigente_hasta < a.vigente_hasta + interval '1 second'
                        """,
                        primera,
                        segunda))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza cambiar el codigo de un hecho que usa un tarifario publicado; el de un borrador si")
    void elHechoPublicadoNoCambiaDeNombre() {
        UUID version = fixtura.tarifarioBorrador("HEC-" + corto());
        UUID hecho = fixtura.hechoGenerador("HECHO-" + corto());
        fixtura.conceptoPorcentual(
                version, hecho, null, facturacion.cuentaDeIngreso(), "COM-UNO", "0.0010", null, null, false, false);
        String cambio = "UPDATE tarifas.catalogo_hecho_generador SET %s WHERE id = '%s'";
        String codigo = cambio.formatted("codigo = 'OTRO-" + corto() + "'", hecho);
        assertThat(rechazaLaBase(codigo)).isEmpty();
        fixtura.activar(version);
        assertThat(rechazaLaBase("SET LOCAL ROLE svc_tarifas; " + codigo)).contains("R-TAR-02");
        assertThat(rechazaLaBase(cambio.formatted("descripcion = 'Otra'", hecho)))
                .isEmpty();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
