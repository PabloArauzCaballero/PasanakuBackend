package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CierreDelCicloDelFondo;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.RepartoDeRecargosSobrantes;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo.Criterio;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/**
 * Un ciclo listo para cerrar, contra PostgreSQL real. El mayor y el criterio del residuo (reputacion/grupos) son DOBLES
 * declarados (regla 65); el desembolso de cada devolucion lo hace {@code entregas}: aca se verifica el evento que lo pide.
 */
abstract class EscenarioDeCierreDelCiclo extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected record Caso(
            UUID grupo,
            UUID fondo,
            UUID registro,
            UUID participante,
            List<UUID> aportantes,
            UUID usuario,
            UUID periodo,
            UUID obligacion) {}

    protected static Dinero bob(String m) {
        return Dinero.de(m, Moneda.BOB);
    }

    /** Tres aportantes de 100.00; el fondo queda con 300.00 menos lo que se cubra. */
    protected Caso caso(String cubierto) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID fondo = fixtura.fondo(e.grupoId(), "300.00");
        UUID b = fixtura.otroParticipante(e.grupoId());
        UUID c = fixtura.otroParticipante(e.grupoId());
        for (UUID p : List.of(e.participanteId(), b, c)) {
            fixtura.aportarAlFondo(fondo, p, "100.00", "300.00");
        }
        var registro = transaccion.execute(t -> expedienteCU.declarar(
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
                        bob("500.00"),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        var caso = new Caso(
                e.grupoId(),
                fondo,
                registro.expedienteId(),
                e.participanteId(),
                List.of(e.participanteId(), b, c),
                usuario,
                e.periodoId(),
                e.obligacionId());
        if (cubierto != null) {
            var cobertura = new CoberturaAutomatica(
                    new Datos(dsl),
                    new FondoRepositorio(),
                    new CoberturaRepositorio(),
                    new ExpedienteRepositorio(),
                    firmeza,
                    new Outbox("garantia"),
                    Reloj.delSistema(),
                    30,
                    5);
            transaccion.execute(t -> cobertura.cubrir(new CuotaImpaga(
                    caso.grupo(),
                    caso.registro(),
                    caso.obligacion(),
                    caso.periodo(),
                    caso.participante(),
                    caso.usuario(),
                    bob(cubierto),
                    Reloj.delSistema().hoy().minusDays(1),
                    UUID.randomUUID())));
        }
        return caso;
    }

    protected BigDecimal saldoDelFondo(Caso c) {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo())
                .get(0);
    }

    protected CierreDelCicloDelFondo servicio(Caso c, SaldoDelFondoEnElMayor mayor, CriterioDeResiduo criterio) {
        return new CierreDelCicloDelFondo(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                new DeudaRepositorio(),
                mayor,
                criterio,
                new Outbox("garantia"),
                Reloj.delSistema(),
                new RepartoDeRecargosSobrantes(false, (g, m) -> Optional.empty()));
    }

    /** DOBLE del mayor: devuelve lo que se le configura. */
    protected static SaldoDelFondoEnElMayor mayor(String saldo) {
        return (g, m) -> Optional.of(Dinero.de(saldo, m));
    }

    /** DOBLE del criterio: el primero de la lista es el de mayor nivel; el orden de sorteo es el de la lista. */
    protected static CriterioDeResiduo criterio() {
        return (g, ps) -> {
            Map<UUID, Criterio> m = new HashMap<>();
            int i = 0;
            for (UUID p : ps) {
                m.put(p, new Criterio(10 - i, i));
                i++;
            }
            return Optional.of(m);
        };
    }
}
