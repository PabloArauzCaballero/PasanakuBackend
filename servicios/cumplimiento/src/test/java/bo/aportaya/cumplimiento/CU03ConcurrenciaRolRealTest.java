package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 · REV-6 R6-10 y R6-11, con el ROL REAL del servicio ({@code svc_cumplimiento}) y carreras de verdad: dos hilos,
 * dos conexiones, una barrera para que arranquen juntos. Datos sinteticos.
 */
class CU03ConcurrenciaRolRealTest extends EscenarioDeConcurrenciaPep {

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-10 · con svc_cumplimiento, dos declaraciones PEP simultaneas de la misma persona (x10): ninguna falla y queda una sola vigente")
    void dosDeclaracionesSimultaneas() throws Exception {
        for (int i = 0; i < REPETICIONES; i++) {
            ContextoSesion persona = contexto();
            calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

            var fallas = aLaVez(
                    () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)),
                    () -> comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona)));

            assertThat(fallas).as("repeticion %d", i).isEmpty();
            assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/REFORZADA");
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND tipo = 'REFORZADA'",
                            persona.usuarioId()))
                    .as("repeticion %d", i)
                    .isEqualTo(1);
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                            persona.usuarioId()))
                    .as("repeticion %d", i)
                    .isEqualTo(2);
        }
    }

    @Test
    @DisplayName(
            "concurrencia: REV-6 R6-12 · con svc_cumplimiento, carrera real x20: el analista sube a CONTINUA mientras la persona se declara PEP; ninguna declaracion se pierde, nada baja y ninguna falla es de concurrencia")
    void carreraAdversariaAmbosEscriben() throws Exception {
        int ambosEscribieron = 0;
        int rechazosDeNegocio = 0;
        for (int i = 0; i < 20; i++) {
            ContextoSesion persona = contexto();
            calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");

            // REV-6 R6-14: las entradas se arman ANTES de la barrera. Armarlas adentro creaba dos usuarios en el hilo
            // de
            // CU-02 y lo atrasaba siempre: la declaracion ganaba las 20 y «ambos escriben» nunca ocurria.
            var pedido = elevacion(persona.usuarioId(), "CONTINUA", PAPELES_REFORZADA);
            var operador = analista();
            var declaracion = pepNacional(persona.usuarioId());
            var fallas = aLaVez(
                    () -> comoServicio(() -> diligenciaCU.ejecutar(pedido, operador)),
                    () -> comoServicio(() -> pepCU.ejecutar(declaracion, persona)));

            // La declaracion PEP NUNCA se pierde.
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND es_pep",
                            persona.usuarioId()))
                    .as("repeticion %d: la declaracion PEP no se pierde", i)
                    .isEqualTo(1);
            if (fallas.isEmpty()) {
                // El analista entro primero: CONTINUA queda, y la declaracion sube el nivel. Nada baja.
                assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/CONTINUA");
                ambosEscribieron++;
            } else {
                // La declaracion entro primero: la persona ya es PEP y R-UIF-10 (tg_ddd_pep) exige exactamente
                // REFORZADA, asi que elevar a CONTINUA se rechaza IGUAL que en serie. Es la unica falla admitida: ni
                // rango
                // invertido, ni EXCLUDE, ni la declaracion perdida.
                assertThat(fallas).as("repeticion %d", i).hasSize(1);
                assertThat(fallas.get(0))
                        .as("repeticion %d", i)
                        .hasStackTraceContaining("R-UIF-10: un PEP exige debida diligencia REFORZADA");
                assertThat(vigente(persona.usuarioId())).as("repeticion %d", i).isEqualTo("ALTO/REFORZADA");
                rechazosDeNegocio++;
            }
        }
        System.out.println("R6-12 carrera x20: ambos escribieron=" + ambosEscribieron
                + " rechazo de negocio (R-UIF-10)=" + rechazosDeNegocio);
        assertThat(ambosEscribieron + rechazosDeNegocio).isEqualTo(20);
        // La carrera tiene que ejercitar de verdad el orden en que los dos escriben (R6-14).
        assertThat(ambosEscribieron).as("veces en que escribieron los dos").isGreaterThan(0);
    }

    @Test
    @DisplayName(
            "rls: REV-6 R6-11 · con svc_cumplimiento, el analista eleva a REFORZADA a un PEP con una diligencia vieja COMPLETA de un revisor: sin 500, la vieja queda intacta")
    void elevarConDiligenciaViejaDeUnRevisor() {
        UUID persona = fixtura.usuario();
        var repositorio = new DiligenciaRepositorio();
        UUID vieja = repositorio.abrir(
                dslFixtura,
                persona,
                "AMPLIADA",
                "EN_PROCESO",
                "[]",
                "[]",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(30));
        repositorio.completar(
                dslFixtura,
                vieja,
                fixtura.usuario(),
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(29));
        // La persona queda PEP despues (sin pasar por CU-03, que ya abriria la REFORZADA por su cuenta).
        new DeclaracionPepRepositorio()
                .declarar(
                        dslFixtura,
                        persona,
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Director de area"),
                        Optional.of("Ministerio de Economia"),
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));

        // Antes: `elevarTipo` reetiquetaba TODAS sus diligencias; la vieja COMPLETA de un revisor violaba R-UIF-10 →
        // 500.
        var primero = analista();
        var salida = comoServicio(() -> diligenciaCU.ejecutar(
                elevacion(persona, "REFORZADA", PAPELES_REFORZADA), ComoElServicio.operador(primero)));

        // dec6: un PEP queda esperando a OTRA persona; la primera firma es la del token del analista.
        assertThat(salida.estado()).isEqualTo("PENDIENTE_2DA");
        var segundo = analista();
        var completa = comoServicio(() -> segundaRevisionCU.ejecutar(salida.diligenciaId(), segundo));
        assertThat(completa.estado()).isEqualTo("COMPLETA");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT string_agg(tipo || ':' || estado || ':dos=' || (segunda_revision_por IS NOT NULL), ',' ORDER BY iniciada_en) FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                                persona)
                        .get(0, String.class))
                .isEqualTo("AMPLIADA:COMPLETA:dos=false,REFORZADA:COMPLETA:dos=true");
    }
}
