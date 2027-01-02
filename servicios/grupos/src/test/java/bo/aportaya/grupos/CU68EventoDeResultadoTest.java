package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso.Entrada;
import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.grupos.infraestructura.CreacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · lo que grupos publica al resolver lleva los campos del pacto con notificaciones, con la persona. */
class CU68EventoDeResultadoTest extends BaseDeCU68 {

    private static final ObjectMapper JSON = new ObjectMapper();

    private UUID solicitud;
    private UUID grupo;
    private ContextoSesion administrador;

    private static ContextoSesion sesion(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private CU68AceptarIngreso preparar() {
        grupo = grupoConCupoLibre();
        dslFixtura.execute("UPDATE grupos.grupo SET estado='ABIERTO_A_INSCRIPCION' WHERE id=?", grupo);
        new CreacionRepositorio().configurar(dslFixtura, grupo);
        var participante = dslFixtura.fetchOne(
                "SELECT id, usuario_id FROM grupos.participante WHERE grupo_id=? ORDER BY id LIMIT 1", grupo);
        dslFixtura.execute(
                "UPDATE grupos.participante SET es_organizador=true WHERE id=?", participante.get("id", UUID.class));
        administrador = sesion(participante.get("usuario_id", UUID.class), "ORGANIZADOR");
        criterioVigente();
        solicitud = postular(grupo, false, true, 0, 4).solicitudId();
        return new CU68AceptarIngreso(
                new Datos(dsl), new AdmisionRepositorio(), new Outbox("grupos"), Reloj.delSistema());
    }

    private void comprobarPacto(String pacto, String tipo) throws Exception {
        var esperado = JSON.readTree(
                Files.readString(Path.of("../../contratos/pactos/grupos-notificaciones-" + pacto + ".json")));
        JsonNode carga = JSON.readTree(dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        tipo,
                        solicitud)
                .get(0, String.class));
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> esperado.path("campos")
                .fieldNames());
        assertThat(carga.path("usuarioId").asText())
                .isEqualTo(contexto().usuarioId().toString());
    }

    @Test
    @DisplayName(
            "Dado una solicitud resuelta por backoffice · Cuando se publica el resultado · Entonces resolucion de backoffice: el evento dice a quien avisar")
    void resuelta() throws Exception {
        var caso = preparar();
        var propuesta = transaccion.execute(tx -> caso.proponer(
                new Entrada(solicitud, UUID.randomUUID(), "ACEPTAR", "Revisión sintética", 0, null), administrador));
        var backoffice = sesion(fixtura.usuario(), "BACKOFFICE");
        transaccion.execute(tx -> caso.resolver(
                new Entrada(solicitud, UUID.randomUUID(), "RECHAZAR", "Motivo sintético", 1, propuesta.id()),
                backoffice));

        comprobarPacto("admision-resuelta", "grupos.admision_resuelta");
    }

    @Test
    @DisplayName(
            "Dado una solicitud resuelta sin expediente, con la admisión humana apagada · Cuando se publica el resultado · Entonces camino directo: aceptar y rechazar dicen a quien avisar")
    void directo() throws Exception {
        var primero = preparar();
        transaccion.execute(tx -> primero.decidir(solicitud, true, null, new BigDecimal("700"), administrador));
        comprobarPacto("ingreso-aceptado", "grupos.ingreso_aceptado");

        var rechazo = preparar();
        transaccion.execute(
                tx -> rechazo.decidir(solicitud, false, "Motivo sintético", BigDecimal.ZERO, administrador));
        comprobarPacto("ingreso-rechazado", "grupos.ingreso_rechazado");
    }
}
