package bo.aportaya.identidad;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import bo.aportaya.plataforma.pruebas.arquitectura.TransaccionAbierta;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.List;

/**
 * La direccion de dependencia no se pide: se verifica (ADR-023).
 *
 * Lo que en una configuracion de lint se eludia con un import creativo, aca es
 * una prueba que falla — y cubre las clases que se escriban dentro de seis
 * semanas, cuando ya nadie se acuerde de esta lista.
 */
@AnalyzeClasses(packages = "bo.aportaya.identidad")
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
            .resideInAPackage("bo.aportaya.identidad..")
            .should()
            .dependOnClassesThat(resideInAPackage("bo.aportaya..")
                    .and(resideOutsideOfPackages("bo.aportaya.identidad..", "bo.aportaya.plataforma..")));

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

    /**
     * El personal abre sesion con uno de dos roles: BACKOFFICE o, si su departamento no justifica ver a otras personas,
     * OPERADOR. Una ruta abierta solo al primero le responde 403 a la mitad comercial del equipo sobre SU propia sesion.
     */
    @ArchTest
    static final ArchRule loDelPersonalEsDeTodoElPersonal = methods()
            .that()
            .areAnnotatedWith(PermisoAlternativo.class)
            .should(new ArchCondition<JavaMethod>("abrirse a OPERADOR si se abren a BACKOFFICE") {
                @Override
                public void check(JavaMethod metodo, ConditionEvents eventos) {
                    var roles = List.of(
                            metodo.getAnnotationOfType(PermisoAlternativo.class).value());
                    eventos.add(new SimpleConditionEvent(
                            metodo,
                            !roles.contains("BACKOFFICE") || roles.contains("OPERADOR"),
                            metodo.getFullName() + " admite BACKOFFICE y no OPERADOR"));
                }
            });

    // Quien llega a Datos sin transaccion falla para todos, y una prueba que abre la suya no lo ve.
    @ArchTest
    static final ArchRule todoCaminoALosDatosAbreSuTransaccion = TransaccionAbierta.EN_TODO_CAMINO_A_LOS_DATOS;
}
