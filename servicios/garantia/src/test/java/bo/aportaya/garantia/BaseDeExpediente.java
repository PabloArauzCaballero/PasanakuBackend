package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Un expediente abierto sin que nadie confirme el aviso, y las palancas para mover cada reloj. Datos sinteticos. */
abstract class BaseDeExpediente extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected record Caso(UUID usuario, UUID expedienteId, ContextoSesion suyo, ContextoSesion gestor) {}

    protected Caso sinAviso() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var salida = transaccion.execute(t -> expedienteSinAvisoCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        return new Caso(usuario, salida.expedienteId(), contextoDe(usuario), gestor);
    }

    protected static AvisoGuardado aviso(Caso c, Tipo tipo, OffsetDateTime guardadoEn) {
        return new AvisoGuardado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                tipo,
                c.expedienteId(),
                c.usuario(),
                guardadoEn,
                Optional.empty());
    }

    protected Resultado registrar(AvisoGuardado a) {
        return registrarA(Duration.ZERO, a);
    }

    /** El mensaje se procesa {@code tarde} despues de ahora (cola parada). */
    protected Resultado registrarA(Duration tarde, AvisoGuardado a) {
        RelojAjustable reloj = new RelojAjustable();
        reloj.desplazar(tarde);
        var avisos = new RegistrarAvisoGuardado(
                new Datos(dsl), new ExpedienteRepositorio(), new ApelacionRepositorio(), reloj, SIN_FERIADOS, 5, 5);
        return transaccion.execute(t -> avisos.registrar(a));
    }

    /** CU-25 con el reloj corrido, sin nadie que confirme el aviso. */
    protected CU25DeclararIncumplimiento expedienteA(Duration despues) {
        RelojAjustable reloj = new RelojAjustable();
        reloj.desplazar(despues);
        return new CU25DeclararIncumplimiento(
                new Datos(dsl), new ExpedienteRepositorio(), new Outbox("garantia"), reloj, SIN_FERIADOS, 5, 5);
    }

    protected void restringir(Caso c) {
        transaccion.execute(t -> restriccionCU.restringir(
                new EntradaRestriccion(c.expedienteId(), "LIMITADO", "Cuota impaga", Optional.empty()),
                ComoElServicio.operador(c.gestor())));
    }

    /** Una restriccion como las de antes de R-GAR-21: la base ya no deja crearla, asi que entra sin sus triggers. */
    protected UUID restriccionDeAntes(Caso c) {
        return transaccionDelDueno.execute(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            return dslFixtura
                    .fetchOne(
                            """
                            INSERT INTO garantia.lista_restriccion_interna
                                (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
                            VALUES (?, ?, 'De antes', 'LIMITADO', 300.00, now()) RETURNING id
                            """,
                            c.usuario(),
                            c.expedienteId())
                    .get(0, UUID.class);
        });
    }

    protected Situacion situacion(Caso c, Duration desdeAhora) {
        return transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        c.gestor(),
                        d -> Datos.comoSistema(
                                d,
                                () -> firmeza.de(
                                        d,
                                        new ExpedienteRepositorio()
                                                .ver(d, c.expedienteId())
                                                .orElseThrow(),
                                        ahora().plus(desdeAhora)))));
    }

    protected static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    protected void rechazarElDescargo(Caso c) {
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "Pague por otro medio", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), false, "El comprobante no coincide"),
                ComoElServicio.operador(c.gestor())));
    }
}
