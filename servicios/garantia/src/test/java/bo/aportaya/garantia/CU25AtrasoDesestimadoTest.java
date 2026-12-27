package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.AvisarAtrasosDesestimados;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.ResueltoAFavor;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.infraestructura.AtrasosDesestimadosRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 · darle la razon a la persona se publica para que {@code aportes} deje de cobrarle el recargo. La mitad PRODUCTORA del
 * pacto {@code contratos/pactos/garantia-aportes-atraso-desestimado.json}. PostgreSQL real, rol {@code svc_garantia}.
 */
class CU25AtrasoDesestimadoTest extends BaseDeExpediente {

    private void descargo(Caso c, boolean aceptado) {
        transaccion.execute(t ->
                expedienteSinAvisoCU.presentarDescargo(new EntradaDescargo(c.expedienteId(), "Pague", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), aceptado, "Revisado"), ComoElServicio.operador(c.gestor())));
    }

    private void apelacion(Caso c, boolean aceptada) {
        registrar(aviso(c, Tipo.DESCARGO_RESUELTO, ahora()));
        RELOJ.desplazar(Duration.ZERO);
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Reviso mal"), c.suyo()));
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), aceptada, "Revisado de nuevo"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
    }

    private List<String> publicados(Caso c) {
        return dslFixtura
                .fetch(
                        """
                        SELECT payload::text FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.atraso_desestimado' AND agregado_id = ?
                        """,
                        c.expedienteId())
                .getValues(0, String.class);
    }

    private int vuelta() {
        return new AvisarAtrasosDesestimados(
                        new Datos(dsl),
                        transaccion,
                        new AtrasosDesestimadosRepositorio(),
                        new ExpedienteRepositorio(),
                        new Outbox("garantia"))
                .correr(ContextoSesion.deSistema(
                        UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    private static JsonNode pacto() throws java.io.IOException {
        Path p = Path.of("").toAbsolutePath();
        String cual = "contratos/pactos/garantia-aportes-atraso-desestimado.json";
        while (p != null && !Files.isRegularFile(p.resolve(cual))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(cual), StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName(
            "compensa: aceptar el descargo lo publica con la cuota, la persona y todo lo del pacto; la vuelta no lo repite")
    void descargoAceptado() throws Exception {
        Caso c = sinAviso();
        descargo(c, true);

        assertThat(publicados(c)).hasSize(1);
        JsonNode cuerpo = new ObjectMapper().readTree(publicados(c).get(0));
        pacto().get("campos").fieldNames().forEachRemaining(campo -> assertThat(cuerpo.has(campo))
                .as(campo)
                .isTrue());
        assertThat(cuerpo.get("usuarioId").asText()).isEqualTo(c.usuario().toString());
        assertThat(cuerpo.get("origen").asText()).isEqualTo("DESCARGO");
        assertThat(cuerpo.get("obligacionId").asText())
                .isEqualTo(dslFixtura
                        .fetchOne(
                                "SELECT obligacion_id::text FROM garantia.registro_incumplimiento WHERE id = ?",
                                c.expedienteId())
                        .get(0, String.class));
        vuelta();
        assertThat(publicados(c)).hasSize(1);
    }

    @Test
    @DisplayName(
            "fuera de orden: un descargo rechazado no publica nada; si despues le aceptan la apelacion, si, una vez")
    void apelacionAceptada() {
        Caso c = sinAviso();
        descargo(c, false);
        vuelta();
        assertThat(publicados(c)).isEmpty();

        apelacion(c, true);

        assertThat(publicados(c)).singleElement().asString().contains("APELACION");
        vuelta();
        assertThat(publicados(c)).hasSize(1);
    }

    @Test
    @DisplayName("rechaza: descargo y apelacion rechazados no publican nada, tampoco la vuelta")
    void todoRechazado() {
        Caso c = sinAviso();
        descargo(c, false);
        apelacion(c, false);
        vuelta();
        assertThat(publicados(c)).isEmpty();
    }

    @Test
    @DisplayName("reintento: los que se aceptaron antes de existir el aviso se publican en una vuelta, una sola vez")
    void losDeAntes() {
        Caso c = sinAviso();
        descargo(c, true);
        // Como lo dejaba la version anterior: aceptado, sin publicar y sin marca.
        dslFixtura.execute(
                "DELETE FROM garantia.evento_dominio WHERE tipo = 'garantia.atraso_desestimado' AND agregado_id = ?",
                c.expedienteId());
        dslFixtura.execute(
                "DELETE FROM garantia.evento_consumido WHERE id_evento = ? AND consumidor = ?",
                c.expedienteId(),
                ResueltoAFavor.MARCA);

        assertThat(vuelta()).isPositive();
        assertThat(vuelta()).isZero();
        assertThat(publicados(c)).hasSize(1);
    }
}
