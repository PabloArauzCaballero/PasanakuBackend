package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaResolucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJ1-N1 (barrido) · CU-25 {@code resolverDescargo} con el ROL REAL del servicio. {@code registro_incumplimiento} es
 * append-only y {@code svc_garantia} no tiene UPDATE sobre ella: el {@code SELECT ... FOR UPDATE} del expediente era
 * {@code 42501} en produccion, y la suite no lo veia porque conecta como dueno de la base.
 */
class CU25RolRealTest extends BaseDeGarantia {

    private static final int HILOS = 4;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Expediente(UUID id, ContextoSesion gestor) {}

    /** Un expediente declarado con su descargo presentado, listo para resolver (como en {@code CU25Test}). */
    private Expediente conDescargo() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion suyo = contextoDe(usuario);
        // Con el rol real rige RLS: pol_registro_incumplimiento_titular solo deja ver el expediente a un rol
        // privilegiado (BACKOFFICE, CUMPLIMIENTO, AUDITOR) o al sistema. El resto de la suite conecta como dueno y RLS
        // no le aplica. Quien resuelve aca es BACKOFFICE (ver EJ1-N2 en el REPORTE: el endpoint pide
        // GRUPO_ADMINISTRAR).
        ContextoSesion gestor = ContextoSesion.de(
                fixtura.usuario(),
                "BACKOFFICE",
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
        SalidaDeclaracion declarado = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + corto(),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                gestor));
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(declarado.expedienteId(), "Ya pague, adjunto comprobante", "[]"), suyo));
        return new Expediente(declarado.expedienteId(), gestor);
    }

    /** La resolucion con el rol de produccion: SET LOCAL ROLE dura lo que la transaccion. */
    private SalidaResolucion resolverComoServicio(Expediente e) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.resolverDescargo(
                    new EntradaResolucion(e.id(), true, "Pago verificado dentro del plazo"), e.gestor());
        });
    }

    private int subsanados(UUID expediente) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                 WHERE registro_id = ? AND estado_nuevo = 'SUBSANADO'
                """,
                expediente);
    }

    @Test
    @DisplayName("rls: con el rol real svc_garantia el descargo se resuelve, sin 42501 por un candado de fila sobre una"
            + " tabla append-only (EJ1-N1)")
    void resolverConElRolReal() {
        Expediente e = conDescargo();

        var salida = resolverComoServicio(e);

        assertThat(salida.estadoDelExpediente()).isEqualTo("SUBSANADO");
        assertThat(subsanados(e.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: cuatro resoluciones simultaneas del mismo descargo con el rol real dejan una sola"
            + " transicion (EJ1-N1)")
    void resolucionesSimultaneas() throws Exception {
        Expediente e = conDescargo();
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(HILOS);
        List<String> rechazos = new ArrayList<>();
        int exitos = 0;
        try {
            var futuros = new ArrayList<java.util.concurrent.Future<SalidaResolucion>>();
            for (int i = 0; i < HILOS; i++) {
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    return resolverComoServicio(e);
                }));
            }
            largada.countDown();
            for (var f : futuros) {
                try {
                    f.get();
                    exitos++;
                } catch (ExecutionException x) {
                    rechazos.add(raizDe(x.getCause()));
                }
            }
        } finally {
            hilos.shutdown();
        }

        System.out.printf(
                "EJ1-N1 CU-25 resoluciones simultaneas: exitos=%d subsanados=%d rechazos=%s%n",
                exitos, subsanados(e.id()), rechazos.stream().distinct().toList());
        assertThat(exitos).isEqualTo(1);
        assertThat(subsanados(e.id())).isEqualTo(1);
        assertThat(rechazos).hasSize(HILOS - 1).allSatisfy(r -> assertThat(r).contains("ya fue resuelto"));
    }

    @Test
    @DisplayName("concurrencia: cuatro presentaciones simultaneas del descargo del mismo expediente dejan UN descargo"
            + " (REV1-R2-04)")
    void presentacionesSimultaneas() throws Exception {
        // Sin SET ROLE: la presenta el imputado (PARTICIPANTE) y con el rol real la RLS de registro_incumplimiento no
        // le deja ver su propio expediente (EJ1-N2, registrado). Lo que se prueba aca es la carrera del INSERT.
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion suyo = contextoDe(usuario);
        SalidaDeclaracion declarado = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + corto(),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                contextoDe(fixtura.usuario())));
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(HILOS);
        try {
            var futuros = new ArrayList<java.util.concurrent.Future<Object>>();
            for (int i = 0; i < HILOS; i++) {
                futuros.add(hilos.submit(() -> {
                    largada.await();
                    return transaccion.execute(t -> expedienteCU.presentarDescargo(
                            new EntradaDescargo(declarado.expedienteId(), "Ya pague", "[]"), suyo));
                }));
            }
            largada.countDown();
            for (var f : futuros) {
                f.get();
            }
        } finally {
            hilos.shutdown();
        }

        int descargos = contar(
                "SELECT count(*)::int FROM garantia.descargo_participante WHERE registro_id = ?",
                declarado.expedienteId());
        System.out.printf("REV1-R2-04 presentaciones simultaneas: descargos=%d%n", descargos);
        assertThat(descargos).isEqualTo(1);
    }

    /** Un expediente declarado (sin descargo), con su imputado. */
    private record Imputacion(UUID expedienteId, UUID imputado) {}

    private Imputacion declarado() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        SalidaDeclaracion declarado = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + corto(),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                contextoDe(fixtura.usuario())));
        return new Imputacion(declarado.expedienteId(), usuario);
    }

    private Object presentarComoServicio(UUID expediente, ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.presentarDescargo(
                    new EntradaDescargo(expediente, "Ya pague, adjunto comprobante", "[]"), quien);
        });
    }

    private int descargos(UUID expediente) {
        return contar("SELECT count(*)::int FROM garantia.descargo_participante WHERE registro_id = ?", expediente);
    }

    @Test
    @DisplayName(
            "rls: con el rol real svc_garantia el imputado ve SU expediente y presenta su descargo dentro del plazo"
                    + " (EJ1-N2, regla 91.4)")
    void elImputadoPresentaSuDescargo() {
        Imputacion i = declarado();

        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        assertThat(descargos(i.expedienteId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: con el rol real otro participante no ve el expediente ajeno: ni lo lee ni le presenta descargo"
            + " (EJ1-N2)")
    void otroParticipanteNoLoVe() {
        Imputacion i = declarado();
        ContextoSesion otro = contextoDe(fixtura.usuario());

        int visibles = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            dsl.execute(
                    "SELECT set_config('app.usuario_id', ?, true)",
                    otro.usuarioId().toString());
            return ((Number) dsl.fetchOne(
                                    "SELECT count(*) FROM garantia.registro_incumplimiento WHERE id = ?",
                                    i.expedienteId())
                            .get(0))
                    .intValue();
        });
        assertThat(visibles).isZero();
        assertThatThrownBy(() -> presentarComoServicio(i.expedienteId(), otro))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .hasMessageContaining("no existe");
        assertThat(descargos(i.expedienteId())).isZero();
    }

    @Test
    @DisplayName("rechaza que el imputado resuelva su propio descargo con el rol real (AP-CU25-05): verlo no es"
            + " decidirlo (EJ1-N2)")
    void elImputadoNoSeResuelveASiMismo() {
        Imputacion i = declarado();
        ContextoSesion suyo = contextoDe(i.imputado());
        presentarComoServicio(i.expedienteId(), suyo);

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    return expedienteCU.resolverDescargo(
                            new EntradaResolucion(i.expedienteId(), true, "Me absuelvo"), suyo);
                }))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .satisfies(e -> assertThat(((bo.aportaya.plataforma.dominio.ErrorDeNegocio) e)
                                .codigo()
                                .valor())
                        .isEqualTo("AP-CU25-05"));
        // Y escribir en registro_incumplimiento tampoco puede: la politica de lectura por titular no le da escritura
        // (WITH CHECK solo para privilegiados o sistema). Se intenta clonar su propia fila con otro id y otro codigo.
        String escritura;
        try {
            transaccion.execute(t -> {
                dsl.execute("SET LOCAL ROLE svc_garantia");
                dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
                dsl.execute(
                        "SELECT set_config('app.usuario_id', ?, true)",
                        i.imputado().toString());
                dsl.execute(
                        """
                        INSERT INTO garantia.registro_incumplimiento
                        SELECT (jsonb_populate_record(r, jsonb_build_object(
                                    'id', gen_random_uuid(),
                                    'codigo_expediente', 'EXP-YO-' || substr(md5(random()::text), 1, 6)))).*
                          FROM garantia.registro_incumplimiento r
                         WHERE r.id = ?
                        """,
                        i.expedienteId());
                t.setRollbackOnly();
                return null;
            });
            escritura = "";
        } catch (RuntimeException e) {
            escritura = raizDe(e);
        }
        assertThat(escritura).contains("row-level security");
    }

    /** Ejecuta {@code sql} con svc_garantia y el contexto dado; devuelve las filas afectadas o leidas (count). */
    private int comoServicio(
            String rol, UUID usuario, java.util.function.Function<org.jooq.DSLContext, Integer> trabajo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            dsl.execute("SELECT set_config('app.rol', ?, true)", rol);
            dsl.execute("SELECT set_config('app.usuario_id', ?, true)", usuario.toString());
            int r = trabajo.apply(dsl);
            t.setRollbackOnly();
            return r;
        });
    }

    private String estadoDelDescargo(UUID expediente) {
        return dsl.fetchOne("SELECT estado FROM garantia.descargo_participante WHERE registro_id = ?", expediente)
                .get(0, String.class);
    }

    @Test
    @DisplayName("rls: con svc_garantia el imputado no puede aceptar su propio descargo en la base: 0 filas, sigue"
            + " PRESENTADO (REV1-R3-03, regla 91.4)")
    void elImputadoNoSeAutoAcepta() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        int filas = comoServicio(
                "PARTICIPANTE",
                i.imputado(),
                d -> d.execute(
                        """
                UPDATE garantia.descargo_participante
                   SET estado = 'ACEPTADO', resuelto_por = ?, resuelto_en = now()
                 WHERE registro_id = ?
                """,
                        i.imputado(),
                        i.expedienteId()));

        assertThat(filas).isZero();
        assertThat(estadoDelDescargo(i.expedienteId())).isEqualTo("PRESENTADO");
    }

    @Test
    @DisplayName("rls: con svc_garantia otro participante no lee el descargo ni el historial de un expediente ajeno; el"
            + " titular si lee los suyos (REV1-R3-03)")
    void nadieLeeLoAjeno() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));
        UUID otro = fixtura.usuario();
        java.util.function.Function<org.jooq.DSLContext, Integer> cuenta = d -> ((Number) d.fetchOne(
                                """
                        SELECT (SELECT count(*) FROM garantia.descargo_participante WHERE registro_id = ?)
                             + (SELECT count(*) FROM garantia.historial_estado_incumplimiento WHERE registro_id = ?)
                        """,
                                i.expedienteId(),
                                i.expedienteId())
                        .get(0))
                .intValue();

        assertThat(comoServicio("PARTICIPANTE", otro, cuenta)).isZero();
        assertThat(comoServicio("PARTICIPANTE", i.imputado(), cuenta)).isPositive();
    }

    @Test
    @DisplayName("rechaza por R-GAR-16: ni siquiera un rol privilegiado puede registrar al imputado como quien resuelve"
            + " su descargo (REV1-R3-03)")
    void rechazaRGAR16() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        assertThatThrownBy(() -> comoServicio(
                        "BACKOFFICE",
                        fixtura.usuario(),
                        d -> d.execute(
                                """
                        UPDATE garantia.descargo_participante
                           SET estado = 'ACEPTADO', resuelto_por = ?, resuelto_en = now()
                         WHERE registro_id = ?
                        """,
                                i.imputado(),
                                i.expedienteId())))
                .hasStackTraceContaining("R-GAR-16");
        assertThat(estadoDelDescargo(i.expedienteId())).isEqualTo("PRESENTADO");
    }
}
