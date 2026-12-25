package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.AvisarPlazosDelExpediente;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesPorAvisarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que {@code garantia} publica de un expediente, leido del outbox y comparado con sus pactos con notificaciones. */
class EventosDelExpedienteRepositorioTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, UUID expediente, ContextoSesion suyo) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var salida = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "LEVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("300.00", Moneda.BOB),
                        3,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                contextoDe(fixtura.usuario())));
        return new Caso(usuario, salida.expedienteId(), contextoDe(usuario));
    }

    private void responder(Caso c) {
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(c.expediente(), "Pague por otro medio", "[]"), c.suyo()));
    }

    private void rechazar(Caso c) {
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(c.expediente(), false, "El comprobante no coincide"),
                contextoDe(fixtura.usuario())));
    }

    /** El trabajo de cada hora, corrido {@code cuando} despues de ahora. */
    private void correr(Duration cuando) {
        RELOJ.desplazar(cuando);
        var trabajo = new AvisarPlazosDelExpediente(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new ExpedientesPorAvisarRepositorio(),
                new ExpedienteRepositorio(),
                firmeza,
                new Outbox("garantia"),
                RELOJ,
                Duration.ofHours(24),
                2);
        trabajo.correr(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    private int emitidos(String tipo, Caso c) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = ? AND payload->>'expedienteId' = ?",
                "garantia." + tipo,
                c.expediente().toString());
    }

    /** La carga publicada: exactamente los campos del pacto, con la persona del expediente. */
    private JsonNode carga(String tipo, Caso c) throws Exception {
        assertThat(emitidos(tipo, c)).as(tipo).isEqualTo(1);
        var json = new ObjectMapper();
        var carga = json.readTree((String) dsl.fetchValue(
                "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = ? AND payload->>'expedienteId' = ?",
                "garantia." + tipo,
                c.expediente().toString()));
        var pacto = json.readTree(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../contratos/pactos/garantia-notificaciones-" + tipo.replace('_', '-') + ".json")
                .normalize()));
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
        assertThat(carga.path("usuarioId").asText()).isEqualTo(c.usuario().toString());
        return carga;
    }

    @Test
    @DisplayName("abrir, responder y apelar: cada evento dice de quien es y que plazo tiene, como exigen los pactos")
    void cumplenLosPactos() throws Exception {
        Caso c = caso();
        var declarado = carga("incumplimiento_declarado", c);
        assertThat(declarado.path("diasHabilesDeDescargo").asInt()).isEqualTo((int) PLAZO_DE_DESCARGO.toDays());
        assertThat(declarado.path("moneda").asText()).isEqualTo("BOB");

        responder(c);
        rechazar(c);
        assertThat(carga("descargo_resuelto", c).path("diasHabilesDeApelacion").asInt())
                .isEqualTo((int) PLAZO_DE_APELACION.toDays());

        RELOJ.desplazar(Duration.ZERO);
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expediente(), "Hay un error"), c.suyo()));
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expediente(), false, "Sin prueba nueva"),
                contextoDe(fixtura.usuario())));
        assertThat(carga("apelacion_resuelta", c).path("aceptada").asText()).isEqualTo("false");

        // Quedo firme por la apelacion, y eso ya se aviso: no se repite.
        correr(PLAZO_DE_DESCARGO.plusDays(30));
        assertThat(emitidos("expediente_firme", c)).isZero();
    }

    @Test
    @DisplayName("el plazo por vencer y la firmeza se avisan una vez cada uno, y nunca antes")
    void unaVezCadaUno() throws Exception {
        Caso c = caso();

        correr(PLAZO_DE_DESCARGO.minusHours(30));
        assertThat(emitidos("descargo_por_vencer", c)).isZero();

        correr(PLAZO_DE_DESCARGO.minusHours(10));
        correr(PLAZO_DE_DESCARGO.minusHours(9));
        assertThat(carga("descargo_por_vencer", c).path("fechaLimite").asText()).endsWith("Z");
        assertThat(emitidos("expediente_firme", c)).isZero();

        correr(PLAZO_DE_DESCARGO.plusHours(1));
        correr(PLAZO_DE_DESCARGO.plusHours(2));
        carga("expediente_firme", c);
    }

    @Test
    @DisplayName("limite: un expediente con datos rotos no deja sin aviso a los demas")
    void unoRotoNoFrenaAlResto() {
        Caso roto = caso();
        responder(roto);
        // Rechazado sin fecha: la firmeza no puede contar el plazo de apelacion y falla.
        dslFixtura.execute(
                "UPDATE garantia.descargo_participante SET estado = 'RECHAZADO', resuelto_en = NULL WHERE registro_id = ?",
                roto.expediente());
        Caso sano = caso();

        correr(PLAZO_DE_DESCARGO.minusHours(10));

        assertThat(emitidos("descargo_por_vencer", sano)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: a quien ya respondio no se le recuerda, y sin resolver no queda firme")
    void quienYaRespondio() {
        Caso c = caso();
        responder(c);

        correr(PLAZO_DE_DESCARGO.minusHours(10));
        correr(PLAZO_DE_DESCARGO.plusDays(3));

        assertThat(emitidos("descargo_por_vencer", c)).isZero();
        assertThat(emitidos("expediente_firme", c)).isZero();
    }
}
