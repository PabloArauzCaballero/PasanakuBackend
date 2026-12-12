package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.ParametrosSinteticos;
import bo.aportaya.garantia.dominio.puertos.RegistroDeParametros.ParametroSinCargar;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S8.M2 · los parametros del modelo A salen del REGISTRO central (aqui un DOBLE declarado, regla 65), en tres
 * niveles: correcto (decimal exacto, unidades del catalogo), limite (el nivel unico, cero dias de gracia) e invalido
 * (parametro sin cargar o con valor que no sirve: la operacion falla nombrando el codigo, nunca un valor por defecto).
 */
class ParametrosDelModeloATest {

    @Test
    @DisplayName("correcto · lee del registro en decimal exacto, con las unidades del catalogo")
    void correcto() {
        var p = ParametrosSinteticos.parametros();
        assertThat(p.porcentajeDelFondoPorNivel()).containsEntry("NIVEL-INICIAL", new BigDecimal("2.00"));
        assertThat(p.diasDeGracia()).isEqualTo(3);
        assertThat(p.tasaDeRecargo()).isEqualByComparingTo("1.25");
        assertThat(p.topeDelRecargo().unidad()).isEqualTo("PORCENTAJE_DE_LA_CUOTA");
        assertThat(p.umbralDeSolvencia().moneda()).isEqualTo("BOB");
        assertThat(p.umbralDeDisolucionAutomatica().unidad()).isEqualTo("CUOTAS_IMPAGAS");
    }

    @Test
    @DisplayName("limite · cero dias de gracia es un valor valido; un cambio en el registro rige en el uso siguiente")
    void limite() {
        var registro = ParametrosSinteticos.registro().reemplazar("DIAS_DE_GRACIA", null, "0", null);
        var p = ParametrosSinteticos.parametros(registro);
        assertThat(p.diasDeGracia()).isZero();
        registro.reemplazar("DIAS_DE_GRACIA", null, "7", null);
        assertThat(p.diasDeGracia()).isEqualTo(7);
    }

    @Test
    @DisplayName("invalido · un parametro sin cargar falla nombrando el codigo, sin valor por defecto")
    void sinCargar() {
        var p = ParametrosSinteticos.parametros(ParametrosSinteticos.registro().sin("TASA_DE_RECARGO"));
        assertThatThrownBy(p::tasaDeRecargo)
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("TASA_DE_RECARGO");
    }

    @Test
    @DisplayName("invalido · dias de gracia con decimales, y un fondo sin ningun nivel, se rechazan")
    void valoresQueNoSirven() {
        var conDecimales = ParametrosSinteticos.parametros(
                ParametrosSinteticos.registro().reemplazar("DIAS_DE_GRACIA", null, "2.5", null));
        assertThatThrownBy(conDecimales::diasDeGracia)
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("DIAS_DE_GRACIA");
        var sinNiveles = ParametrosSinteticos.parametros(
                ParametrosSinteticos.registro().reemplazar("APORTE_FONDO_GRUPO", null, "2.00", null));
        assertThatThrownBy(sinNiveles::porcentajeDelFondoPorNivel)
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("APORTE_FONDO_GRUPO");
    }
}
