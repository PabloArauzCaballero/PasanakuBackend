package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Un aviso de mora y lo que aportes contesta sobre esa cuota; aportes es un doble de su puerto (regla 65). */
abstract class BaseDeAvisoDeMora extends BaseDeGarantia {

    protected record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Aportes confirma lo mismo que dice el aviso. */
    static ObligacionesEnMora seDebe(CuotaEnMora c) {
        return debiendo(c, c.montoPendiente());
    }

    protected static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo) {
        return debiendo(
                c,
                saldo,
                bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy().minusDays(1));
    }

    protected static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo, java.time.LocalDate finDeGracia) {
        return id -> ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                id,
                c.grupoId(),
                c.periodoId(),
                c.cupoId(),
                c.participanteId(),
                saldo,
                c.diasMora(),
                finDeGracia,
                false));
    }

    protected Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    protected static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1,
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
    }

    protected Resultado procesar(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        var apertura = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                new bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema());
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            p -> Optional.of(c.usuario()),
                            aportes,
                            apertura,
                            bo.aportaya.plataforma.dominio.Reloj.delSistema())
                    .procesar(cuota);
        });
    }

    protected String esperaDe(CuotaEnMora cuota) {
        return (String) dslFixtura.fetchValue(
                "SELECT estado || '/' || COALESCE(espera, '') FROM garantia.aviso_de_mora WHERE obligacion_id = ?",
                cuota.obligacionId());
    }

    protected int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    protected int avisos(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?",
                usuario.toString());
    }

    protected int anulados(CuotaEnMora cuota) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.historial_estado_incumplimiento h
                  JOIN garantia.registro_incumplimiento r ON r.id = h.registro_id
                 WHERE r.obligacion_id = ? AND h.estado_nuevo = 'ANULADO_POR_ERROR'""",
                cuota.obligacionId());
    }

    protected int contarPrevios(UUID usuario) {
        return new bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes()
                .expedientesPreviosDe(dslFixtura, usuario);
    }

    /** Como en el servicio: cada paso confirma lo suyo, y un fallo de aportes no deshace lo ya abierto. */
    protected ExpedientePorCuotaEnMora servicio(Caso c, ObligacionesEnMora aportes, Reloj reloj) {
        var real = new AperturaAutomaticaDelExpediente(
                new Datos(dsl),
                expedienteCU,
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio(),
                new bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio(),
                reloj);
        var apertura = org.mockito.Mockito.mock(
                AperturaAutomaticaDelExpediente.class,
                llamada -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    try {
                        return llamada.getMethod().invoke(real, llamada.getArguments());
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }));
        return new ExpedientePorCuotaEnMora(p -> Optional.of(c.usuario()), aportes, apertura, reloj);
    }

    protected Resultado enDosTransacciones(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        return servicio(c, aportes, Reloj.delSistema()).procesar(cuota);
    }

    /** Lo que hace el trabajo cuando pasaron {@code horas}. */
    protected int retomarEn(int horas, Caso c, ObligacionesEnMora aportes) {
        var momento = java.time.Instant.now().plus(java.time.Duration.ofHours(horas));
        return servicio(c, aportes, Reloj.fijo(momento)).retomar(50);
    }

    /** Cuantos expedientes le cuenta la app mas cuantos le lista. */
    protected long loQueVeLaPersona(Caso c) {
        var mios = new bo.aportaya.garantia.infraestructura.LecturaDeMisExpedientes(
                new bo.aportaya.garantia.infraestructura.ExpedienteRepositorio());
        return transaccion.execute(t -> new Datos(dsl).conContexto(contextoDe(c.usuario()), d -> {
            d.execute("SET LOCAL ROLE svc_garantia");
            return mios.contar(d, c.usuario())
                    + mios.pagina(d, c.usuario(), 10, 0).size();
        }));
    }
}
