package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.AvisarPlazosDelExpediente;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesPorAvisarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PlazoHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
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
        return casoCon(expedienteCU);
    }

    private Caso casoCon(CU25DeclararIncumplimiento cu) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        var salida = transaccion.execute(t -> cu.declarar(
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
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        return new Caso(usuario, salida.expedienteId(), contextoDe(usuario));
    }

    private void responder(Caso c) {
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(c.expediente(), "Pague por otro medio", "[]"), c.suyo()));
    }

    private void rechazar(Caso c) {
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(c.expediente(), false, "El comprobante no coincide"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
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
                Duration.ofHours(40),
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
        var carga = json.readTree((String) dslFixtura.fetchValue(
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
        assertThat(declarado.path("diasHabilesDeDescargo").asInt()).isEqualTo(5);
        assertThat(declarado.path("moneda").asText()).isEqualTo("BOB");

        responder(c);
        rechazar(c);
        assertThat(carga("descargo_resuelto", c).path("diasHabilesDeApelacion").asInt())
                .isEqualTo(5);

        RELOJ.desplazar(Duration.ZERO);
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expediente(), "Hay un error"), c.suyo()));
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expediente(), false, "Sin prueba nueva"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        assertThat(carga("apelacion_resuelta", c).path("aceptada").asText()).isEqualTo("false");

        // Quedo firme por la apelacion, y eso ya se aviso: no se repite.
        correr(Duration.ofDays(40));
        assertThat(emitidos("expediente_firme", c)).isZero();
    }

    /** Cuanto falta para el limite que consta para ese expediente. */
    private Duration hastaElLimite(Caso c) {
        var limite = (OffsetDateTime) dslFixtura.fetchValue(
                "SELECT limite FROM garantia.constancia_aviso_expediente WHERE registro_id = ? AND tipo = 'DESCARGO_HABILITADO'",
                c.expediente());
        return Duration.between(OffsetDateTime.now(ZoneOffset.UTC), limite);
    }

    @Test
    @DisplayName(
            "el plazo por vencer sale el dia anterior y la firmeza al vencer, una vez cada uno, con la fecha que consta")
    void unaVezCadaUno() throws Exception {
        Caso c = caso();
        Duration falta = hastaElLimite(c);

        correr(falta.minusHours(41));
        assertThat(emitidos("descargo_por_vencer", c)).isZero();

        correr(falta.minusHours(39));
        correr(falta.minusHours(9));
        var limite = OffsetDateTime.parse(
                carga("descargo_por_vencer", c).path("fechaLimite").asText());
        assertThat(limite.atZoneSameInstant(Reloj.ZONA).toLocalTime()).isEqualTo(LocalTime.of(23, 59, 59));
        assertThat(emitidos("expediente_firme", c)).isZero();

        correr(falta.plusHours(1));
        correr(falta.plusHours(2));
        carga("expediente_firme", c);
    }

    @Test
    @DisplayName("sin constancia del aviso no hay nada que recordar ni firmeza, y queda pendiente para cuando conste")
    void sinConstancia() {
        Caso c = casoCon(expedienteSinAvisoCU);

        correr(Duration.ofDays(60));

        assertThat(emitidos("descargo_por_vencer", c)).isZero();
        assertThat(emitidos("expediente_firme", c)).isZero();
        assertThat(contar("SELECT count(*)::int FROM garantia.evento_consumido WHERE id_evento = ?", c.expediente()))
                .isZero();
    }

    @Test
    @DisplayName(
            "la fecha que leyo la persona es la que se respeta: responde despues de cinco dias corridos y vale; vencida, no")
    void laFechaDelAvisoEsLaQueVale() {
        CalendarioHabil finDeSemana =
                d -> d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
        // Fecha fija: miercoles 11 de noviembre de 2026, 15:00 en La Paz. Con el reloj real dependia del dia en que
        // corria.
        var hora = new AtomicReference<>(Instant.parse("2026-11-11T19:00:00Z"));
        Reloj reloj = hora::get;
        var datos = new Datos(dsl);
        var cu = new CU25DeclararIncumplimiento(
                datos, new ExpedienteRepositorio(), new Outbox("garantia"), reloj, finDeSemana, 5, 5);
        var constancias = new RegistrarAvisoGuardado(
                datos,
                new ExpedienteRepositorio(),
                new ApelacionRepositorio(),
                new Outbox("garantia"),
                reloj,
                finDeSemana,
                5,
                5);
        Caso aTiempo = casoCon(cu);
        Caso tarde = casoCon(cu);
        // La cuenta que hace notificaciones al guardar el aviso y le muestra a la persona.
        var guardado = hora.get().atOffset(ZoneOffset.UTC);
        var leida = PlazoHabil.limite(guardado.toInstant(), 5, finDeSemana);
        for (Caso c : new Caso[] {aTiempo, tarde}) {
            transaccion.execute(t -> constancias.registrar(new AvisoGuardado(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    AvisoGuardado.Tipo.DESCARGO_HABILITADO,
                    c.expediente(),
                    c.usuario(),
                    guardado,
                    Optional.of(leida))));
        }

        // Cinco dias corridos ya pasaron; habiles, no.
        hora.set(guardado.plusDays(5).plusHours(1).toInstant());
        transaccion.execute(t -> cu.presentarDescargo(
                new EntradaDescargo(aTiempo.expediente(), "Pague por otro medio", "[]"), aTiempo.suyo()));

        hora.set(leida.plusMinutes(1).toInstant());
        assertThatThrownBy(() -> transaccion.execute(t -> cu.presentarDescargo(
                        new EntradaDescargo(tarde.expediente(), "Pague por otro medio", "[]"), tarde.suyo())))
                .isInstanceOf(ErrorDeNegocio.class);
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

        correr(hastaElLimite(sano).minusHours(10));

        assertThat(emitidos("descargo_por_vencer", sano)).isEqualTo(1);
    }

    @Test
    @DisplayName("limite: a quien ya respondio no se le recuerda, y sin resolver no queda firme")
    void quienYaRespondio() {
        Caso c = caso();
        responder(c);

        Duration falta = hastaElLimite(c);
        correr(falta.minusHours(10));
        correr(falta.plusDays(3));

        assertThat(emitidos("descargo_por_vencer", c)).isZero();
        assertThat(emitidos("expediente_firme", c)).isZero();
    }
}
