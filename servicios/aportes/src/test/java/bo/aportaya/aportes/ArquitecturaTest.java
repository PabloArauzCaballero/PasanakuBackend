package bo.aportaya.aportes;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import bo.aportaya.plataforma.pruebas.arquitectura.TransaccionAbierta;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * La direccion de dependencia no se pide: se verifica (ADR-023).
 *
 * Lo que en una configuracion de lint se eludia con un import creativo, aca es
 * una prueba que falla — y cubre las clases que se escriban dentro de seis
 * semanas, cuando ya nadie se acuerde de esta lista.
 */
@AnalyzeClasses(packages = "bo.aportaya.aportes")
class ArquitecturaTest {

    @ArchTest
    static final ArchRule elDominioEsPuro = noClasses()
            .that()
            .resideInAPackage("..dominio..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "..infraestructura..", "..web..",
                    "org.springframework..", "org.jooq..");

    @ArchTest
    static final ArchRule laTransaccionVivEnElOrganismo = noClasses()
            .that()
            .resideOutsideOfPackage("..aplicacion..")
            .should()
            .beAnnotatedWith("org.springframework.transaction.annotation.Transactional");

    // Invariante 11: se depende del propio servicio y de plataforma/. De ningun
    // otro. El predicado va COMPUESTO y no en dos `should` encadenados: encadenados,
    // java.lang.Object alcanza para que cualquier clase viole la regla.
    @ArchTest
    static final ArchRule ningunImportCruzado = noClasses()
            .that()
            .resideInAPackage("bo.aportaya.aportes..")
            .should()
            .dependOnClassesThat(resideInAPackage("bo.aportaya..")
                    .and(resideOutsideOfPackages("bo.aportaya.aportes..", "bo.aportaya.plataforma..")));

    @ArchTest
    static final ArchRule jpaProhibido =
            noClasses().should().dependOnClassesThat().resideInAPackage("jakarta.persistence..");

    @ArchTest
    static final ArchRule laWebNoTieneReglas = noClasses()
            .that()
            .resideInAPackage("..web..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..infraestructura..");

    // Hexagonal de la pasarela: el nucleo habla con PUERTOS (dominio.PasarelaDePagos, InterpreteDeWebhook...) y jamas
    // con un adaptador. Asi enchufar la pasarela real no toca dominio, aplicacion ni web.
    @ArchTest
    static final ArchRule elNucleoNoConoceLosAdaptadoresDeLaPasarela = noClasses()
            .that()
            .resideInAnyPackage("..dominio..", "..aplicacion..", "..web..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..infraestructura.pasarela..");

    @ArchTest
    static final ArchRule elAdaptadorRealNoDependeDelDoble = noClasses()
            .that()
            .resideInAPackage("..infraestructura.pasarela.real..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..infraestructura.pasarela.simulada..");

    @ArchTest
    static final ArchRule elDobleNoDependeDelAdaptadorReal = noClasses()
            .that()
            .resideInAPackage("..infraestructura.pasarela.simulada..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..infraestructura.pasarela.real..");

    // D30: todo adaptador real consulta el interruptor de dinero real (AP-CU99-07). Hoy solo existe el marcador.
    @ArchTest
    static final ArchRule elAdaptadorRealConsultaElInterruptorDeDineroReal = classes()
            .that()
            .resideInAPackage("..infraestructura.pasarela.real..")
            .and()
            .areNotInterfaces()
            .and()
            .haveSimpleNameNotEndingWith("package-info")
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("bo.aportaya.plataforma.dominio.InterruptorDeDineroReal")
            .allowEmptyShould(true);

    // Quien llega a Datos sin transaccion falla para todos, y una prueba que abre la suya no lo ve.
    @ArchTest
    static final ArchRule todoCaminoALosDatosAbreSuTransaccion = TransaccionAbierta.EN_TODO_CAMINO_A_LOS_DATOS;
}
