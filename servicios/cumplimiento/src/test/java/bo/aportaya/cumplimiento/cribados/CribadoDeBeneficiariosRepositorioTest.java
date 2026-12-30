package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPendientes;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas.ListasNoDisponibles;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 125 · el beneficiario final se criba con la misma comparacion, contra la base real. Datos SINTETICOS. */
class CribadoDeBeneficiariosRepositorioTest extends BaseDeCribados {

    private static final String LISTA = "Persona Sintetica Listada|1234567 LP";

    private static CribarPendientes conListas(boolean disponibles, String version, String registros, int porTanda) {
        return new CribarPendientes(
                new Datos(dslServicio),
                transaccion,
                new CribadosRepositorio(),
                new FuenteDeListasDoble(disponibles, version, registros, ""),
                Reloj.delSistema(),
                CriteriosSinteticos.CRIBADO,
                porTanda,
                50);
    }

    private static BeneficiarioFinal beneficiario(String nombre, String documento) {
        return new BeneficiarioFinal(nombre, documento, false, Optional.empty());
    }

    /** Declara a esos beneficiarios como la foto vigente de una persona nueva. */
    private static UUID declarar(BeneficiarioFinal... beneficiarios) {
        UUID persona = usuario();
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> new Datos(dslServicio).conContexto(sistema, dsl -> {
            new DeclaracionPepRepositorio().reemplazarBeneficiarios(dsl, persona, List.of(beneficiarios));
            return null;
        }));
        return persona;
    }

    private static List<String> cribados(UUID persona) {
        return dslFixtura
                .fetch(
                        """
                        SELECT resultado || ' ' || COALESCE(fuerza, '-') || ' ' || versiones_listas
                          FROM cumplimiento.cribado_contraparte
                         WHERE usuario_id = ? AND tipo_contraparte = 'BENEFICIARIO_FINAL' ORDER BY 1
                        """,
                        persona)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("correcto: limpio, a revisar y fuerte; repetir la corrida no agrega nada")
    void criba() {
        String version = "V-" + UUID.randomUUID();
        UUID persona = declarar(
                beneficiario("Otra Persona Distinta", "7654321 LP"),
                beneficiario("Otra Persona Distinta", "1.234.567-SC"),
                beneficiario("LISTADA, Persona Sintética", "1234567"));
        var corrida = conListas(true, version, LISTA, 200);
        corrida.beneficiarios();
        assertThat(cribados(persona))
                .containsExactly(
                        "COINCIDENCIA_POTENCIAL A_REVISAR " + version,
                        "COINCIDENCIA_POTENCIAL FUERTE " + version,
                        "SIN_COINCIDENCIA - " + version);
        assertThat(corrida.beneficiarios()).isZero();
        assertThat(cribados(persona)).hasSize(3);
    }

    @Test
    @DisplayName("limite: cambia la lista y se criba a todos otra vez, de a tandas; lo limpio pasa a coincidir")
    void listaNueva() {
        String antes = "A-" + UUID.randomUUID();
        String despues = "B-" + UUID.randomUUID();
        UUID persona = declarar(
                beneficiario("Persona Sintetica Listada", "1234567 LP"),
                beneficiario("Otra Persona Distinta", "7654321 LP"));
        conListas(true, antes, "", 200).beneficiarios();
        assertThat(cribados(persona)).containsExactly("SIN_COINCIDENCIA - " + antes, "SIN_COINCIDENCIA - " + antes);

        conListas(true, despues, LISTA, 1).beneficiarios();
        assertThat(cribados(persona))
                .hasSize(4)
                .contains("COINCIDENCIA_POTENCIAL FUERTE " + despues, "SIN_COINCIDENCIA - " + despues);
    }

    @Test
    @DisplayName("invalido: con las listas caidas no se da por limpio a nadie, y al volver se criba")
    void listasCaidas() {
        String version = "C-" + UUID.randomUUID();
        UUID persona = declarar(beneficiario("Persona Sintetica Listada", "1234567 LP"));
        assertThatThrownBy(() -> conListas(false, version, LISTA, 200).beneficiarios())
                .isInstanceOf(ListasNoDisponibles.class);
        assertThat(cribados(persona)).isEmpty();
        conListas(true, version, LISTA, 200).beneficiarios();
        assertThat(cribados(persona)).containsExactly("COINCIDENCIA_POTENCIAL FUERTE " + version);
    }

    @Test
    @DisplayName("concurrencia: dos recorridos a la vez dejan un solo cribado por beneficiario y version")
    void dosALaVez() throws Exception {
        String version = "D-" + UUID.randomUUID();
        UUID persona = declarar(
                beneficiario("Persona Sintetica Listada", "1234567 LP"),
                beneficiario("Otra Persona Distinta", "7654321 LP"));
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = java.util.stream.Stream.of(1, 2)
                    .map(i -> hilos.submit(() -> {
                        barrera.await();
                        return conListas(true, version, LISTA, 200).beneficiarios();
                    }))
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isNotNull();
            }
        }
        assertThat(cribados(persona)).hasSize(2);
    }

    @Test
    @DisplayName("quien resuelve la coincidencia de un beneficiario no genera aviso a otros servicios")
    void sinAvisoAfuera() {
        String version = "E-" + UUID.randomUUID();
        UUID persona = declarar(beneficiario("Persona Sintetica Listada", "1234567 LP"));
        conListas(true, version, LISTA, 200).beneficiarios();
        UUID cribado = dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ?", persona)
                .get(0, UUID.class);
        resolverCon(cribado, "CONFIRMADA", usuario());
        assertThat(eventosResueltos(cribado)).isZero();
    }
}
