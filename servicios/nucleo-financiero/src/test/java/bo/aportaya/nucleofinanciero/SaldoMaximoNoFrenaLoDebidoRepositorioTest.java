package bo.aportaya.nucleofinanciero;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.QuienPuedeRecibir;
import bo.aportaya.nucleofinanciero.aplicacion.SaldoMaximoDeBilletera;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.math.BigDecimal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 92 · lo que devuelve un cierre es plata de la persona: entra aunque pase el maximo. El turno se paga hoy a su cuenta
 * del banco, no a la billetera (BilleterasDelHecho); el dia que entre a la billetera, la segunda prueba lo cuida.
 */
class SaldoMaximoNoFrenaLoDebidoRepositorioTest extends BaseDeReparto {

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private void maximoDeUnBoliviano() {
        fixtura.limite("SALDO_MAXIMO", "ESTANDAR", "OPERACION", BigDecimal.ONE, null);
    }

    @Test
    @DisplayName("lo que devuelve el cierre del grupo se acredita por encima del maximo")
    void cierre() {
        maximoDeUnBoliviano();
        var c = cicloConRetiro();
        BigDecimal antes = saldoDelLibro(c.c().billetera());
        repartir(aviso(c, "100.00"));
        assertThat(saldoDelLibro(c.c().billetera())).isEqualByComparingTo(antes.add(new BigDecimal("100.00")));
    }

    @Test
    @DisplayName("el maximo lo miran solo la carga y la transferencia: ninguna otra entrada de plata depende de el")
    void nadieMasLoMira() {
        var clases = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("bo.aportaya.nucleofinanciero");
        noClasses()
                .that()
                .doNotHaveSimpleName("CU10RecargarSaldo")
                .and()
                .doNotHaveSimpleName("CU12TransferirSaldo")
                .and()
                .doNotHaveSimpleName("QuienPuedeRecibir")
                .should()
                .dependOnClassesThat()
                .belongToAnyOf(SaldoMaximoDeBilletera.class, QuienPuedeRecibir.class)
                .check(clases);
    }

    @Test
    @DisplayName("solo hacen transferencias los dos caminos que anotan el rechazo")
    void nadieSaltaElConteo() {
        noClasses()
                .that()
                .doNotHaveSimpleName("TransferenciaConfirmada")
                .and()
                .doNotHaveSimpleName("PagarAPersonaPorQr")
                .should()
                .callMethod(
                        CU12TransferirSaldo.class,
                        "ejecutar",
                        CU12TransferirSaldo.EntradaTransferencia.class,
                        ContextoSesion.class)
                .check(new ClassFileImporter()
                        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                        .importPackages("bo.aportaya.nucleofinanciero"));
    }
}
