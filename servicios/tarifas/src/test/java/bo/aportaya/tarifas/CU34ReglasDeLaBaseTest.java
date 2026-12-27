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
        assertThat(rechazaLaBase("SET LOCAL aportaya.semilla = 'si'; SET LOCAL ROLE svc_tarifas; %s".formatted(nace)))
                .contains("R-TAR-08");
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

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
