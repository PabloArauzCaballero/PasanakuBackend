package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.AvisoDeAcceso;
import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** E13 H2.S1.M3 · la descarga del padron, con el rol real {@code svc_identidad}: enmascarada y con rastro por persona. */
class CU134DescargaDelPadronTest extends EscenarioDeCU134 {

    private static final String MOTIVO = "Descarga de control de prueba";

    @Test
    @DisplayName(
            "Dado un padrón · Cuando se descarga · Entonces el archivo no trae contacto y hay una fila de rastro por persona")
    void enmascaradaYConRastro() {
        UUID participante = persona();
        String telefono = telefonoDe(participante);
        String correo = "padron-" + participante + "@ejemplo.test";
        siembra.execute(
                "UPDATE identidad.usuario SET correo = ?, apellidos = 'Apellidolargo' WHERE id = ?",
                correo,
                participante);
        UUID operador = persona();

        String csv = descargar(padron(120), operador, Optional.empty());

        long filas = csv.lines().count() - 1;
        assertThat(filas).isPositive();
        assertThat(csv)
                .startsWith("codigoPublico,nombreAbreviado,estado,")
                .doesNotContain(telefono.substring(4), correo, "Apellidolargo", participante.toString());
        assertThat(rastros(operador, 1)).isEqualTo((int) filas);
        assertThat(siembra.fetchSingle(
                                """
                                SELECT count(*)::int FROM comun.registro_acceso_datos
                                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND operacion = 'EXPORTACION'
                                """,
                                operador,
                                participante)
                        .get(0, Integer.class))
                .isEqualTo(1);
        assertThat(Arrays.stream(csv.split("\n")).filter(l -> l.contains("Apellidolargo")))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un estado sin nadie · Cuando se descarga · Entonces sale solo el encabezado y queda el rastro en cero")
    void vaciaDejaRastro() {
        UUID operador = persona();
        siembra.execute("UPDATE identidad.usuario SET estado = 'ACTIVO' WHERE estado = 'BAJA_VOLUNTARIA'");

        String csv = descargar(padron(120), operador, Optional.of("BAJA_VOLUNTARIA"));

        assertThat(csv.lines()).hasSize(1);
        assertThat(rastros(operador, 0)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el tope alcanzado o un motivo corto · Cuando se descarga · Entonces se rechaza y no sale archivo")
    void topeYMotivo() {
        UUID operador = persona();
        var padron = padron(1);
        descargar(padron, operador, Optional.empty());

        assertThatThrownBy(() -> descargar(padron, operador, Optional.empty())).isInstanceOf(LimiteDeUsoExcedido.class);
        assertThatThrownBy(() -> comoServicio(() -> padron.exportar(
                        CU134ExportarPadron.pedido(Optional.empty(), "corto", null), "10.0.0.1", como(persona()))))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("Dado un padrón mayor que el tope · Cuando se descarga · Entonces el archivo dice que está cortado")
    void elCorteSeDice() {
        persona();
        persona();
        UUID operador = persona();
        long todas = descargar(padron(120), operador, Optional.empty()).lines().count() - 1;

        String justo = descargar(padron(120, (int) todas), operador, Optional.empty());
        String cortado = descargar(padron(120, (int) todas - 1), operador, Optional.empty());

        assertThat(justo).doesNotContain("AVISO");
        assertThat(justo.lines()).hasSize((int) todas + 1);
        assertThat(cortado.lines()).hasSize((int) todas + 1);
        assertThat(cortado)
                .endsWith("filtra por estado.\n")
                .contains("\nAVISO: archivo recortado a " + (todas - 1) + " filas.");
    }

    @Test
    @DisplayName(
            "Dado una descarga que falla a mitad · Cuando se deshace · Entonces igual consta quién, cuántas filas y el filtro")
    void elPedidoQuedaAunqueFalle() {
        persona();
        UUID operador = persona();
        var padron = padron(120);
        var pedido = CU134ExportarPadron.pedido(Optional.of("ACTIVO"), MOTIVO, "TICKET-1");
        int activos = siembra.fetchSingle(
                        "SELECT count(*)::int FROM identidad.usuario WHERE estado = 'ACTIVO' AND eliminado_en IS NULL")
                .get(0, Integer.class);

        comoServicio(() -> {
            padron.anotarDescarga(pedido, "10.0.0.1", como(operador));
            return null;
        });
        assertThatThrownBy(() -> comoServicio(() -> {
                    padron.exportar(pedido, "10.0.0.1", como(operador));
                    throw new IllegalStateException("se corta a mitad");
                }))
                .isInstanceOf(IllegalStateException.class);

        var filas = siembra.fetch(
                """
                SELECT usuario_afectado_id, justificacion, ticket_soporte_id, cantidad_registros, fecha_hora
                  FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
                """,
                operador);
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("usuario_afectado_id", UUID.class)).isEqualTo(operador);
        assertThat(filas.get(0).get("justificacion", String.class))
                .isEqualTo("Descarga del padron pedida. Filtro: estado=ACTIVO");
        assertThat(filas.get(0).get("ticket_soporte_id")).isNull();
        assertThat(filas.get(0).get("cantidad_registros", Integer.class)).isEqualTo(activos);
        assertThatThrownBy(() -> comoServicio(() -> {
                    padron.anotarDescarga(
                            CU134ExportarPadron.pedido(Optional.empty(), "corto", null), "10.0.0.1", como(operador));
                    return null;
                }))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    private static String descargar(CU134ExportarPadron padron, UUID operador, Optional<String> estado) {
        return comoServicio(
                () -> padron.exportar(CU134ExportarPadron.pedido(estado, MOTIVO, null), "10.0.0.1", como(operador)));
    }

    private static CU134ExportarPadron padron(int porHora) {
        return padron(porHora, 5000);
    }

    private static CU134ExportarPadron padron(int porHora, int filasMaximas) {
        var repositorio = new ParticipantesRepositorio();
        var consulta = new CU134ConsultarParticipante(
                new Datos(dsl),
                repositorio,
                new MedidasDeCuentaRepositorio(),
                (actor, evidencia, acto, recurso) -> false,
                Reloj.delSistema(),
                new AvisoDeAcceso(new Outbox("identidad"), new SimpleMeterRegistry()),
                porHora,
                porHora);
        return new CU134ExportarPadron(new Datos(dsl), repositorio, consulta, Reloj.delSistema(), filasMaximas);
    }

    private static int rastros(UUID operador, int cantidad) {
        return siembra.fetchSingle(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_consultor_id = ? AND operacion = 'EXPORTACION' AND cantidad_registros = ?
                        """,
                        operador,
                        cantidad)
                .get(0, Integer.class);
    }

    private static <T> T comoServicio(java.util.function.Supplier<T> acto) {
        return transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }
}
