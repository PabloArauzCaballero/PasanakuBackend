package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.RepartoDelCierreA5;
import bo.aportaya.garantia.dominio.RepartoDelCierreA5.Persona;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.garantia.infraestructura.CierreDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.DevolucionSinSaldoRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PartidasAAclarar;
import bo.aportaya.garantia.infraestructura.RecargosDelFondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ADR-056 A5 · el cierre del fondo al terminar el ciclo. Reemplaza a {@code CierreDelCicloDelFondo}, que repartia lo
 * incobrable tambien a quien no pago y exigia que el libro coincidiera con la billetera sin restar la deuda.
 *
 * <p>Las llamadas a otros servicios van FUERA de la transaccion. Dentro, con el fondo bloqueado, el libro neto (fondo
 * menos cuenta por cobrar), la billetera y lo que se devuelve tienen que coincidir: si no, no se escribe nada. La
 * devolucion llega a la billetera de cada persona por {@code garantia.fondo_devuelto}, el mismo camino de CU-29 (D24).
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CierreDelFondoDelModeloA {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f6");

    public enum Resultado {
        CERRADO,
        YA_CERRADO,
        SIN_FONDO
    }

    public record Salida(Resultado resultado, RepartoDelCierreA5.Cierre cierre) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final FondoRepositorio fondos;
    private final DeudaRepositorio deudas;
    private final CierreDelFondoRepositorio cierres;
    private final SaldoDelFondoEnElMayor mayor;
    private final CriterioDeResiduo criterio;
    private final TitularDelParticipante titulares;
    private final Outbox outbox;
    private final Reloj reloj;

    public CierreDelFondoDelModeloA(
            Datos datos,
            TransactionTemplate transaccion,
            FondoRepositorio fondos,
            DeudaRepositorio deudas,
            CierreDelFondoRepositorio cierres,
            SaldoDelFondoEnElMayor mayor,
            CriterioDeResiduo criterio,
            TitularDelParticipante titulares,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.fondos = fondos;
        this.deudas = deudas;
        this.cierres = cierres;
        this.mayor = mayor;
        this.criterio = criterio;
        this.titulares = titulares;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    private record Previo(Moneda moneda, boolean terminado, List<UUID> personas) {}

    /** Lo llama quien sabe que el grupo termino ({@code grupos.ciclo_cerrado}): nadie mas. */
    public Salida cerrar(UUID grupoId, UUID correlationId) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
        var previo = transaccion.execute(t -> datos.conContexto(ctx, dsl -> previo(dsl, grupoId)));
        if (previo == null) {
            return new Salida(Resultado.SIN_FONDO, null);
        }
        if (previo.terminado()) {
            return new Salida(Resultado.YA_CERRADO, null);
        }
        Dinero libro = mayor.saldoDelFondo(grupoId, previo.moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(31, 4), "El mayor no pudo informar el saldo del fondo: no se cierra a ciegas."));
        var criterios = criterio.de(grupoId, previo.personas())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(31, 4), "No se pudo resolver el orden del residuo: no se cierra a ojo."));
        var usuarios = new HashMap<UUID, UUID>();
        for (UUID participante : previo.personas()) {
            usuarios.put(
                    participante,
                    titulares
                            .usuarioDe(participante)
                            .orElseThrow(
                                    () -> new ErrorDeNegocio(
                                            CodigoError.de(31, 4),
                                            "No se pudo confirmar a quien le vuelve cada parte: no se devuelve nada todavia.")));
        }
        return transaccion.execute(t -> datos.conContexto(
                ctx, dsl -> cerrarBajoCandado(dsl, grupoId, libro, criterios, usuarios, correlationId)));
    }

    /** Sin fondo: null. Ya cerrado o ya devuelto: lista vacia. */
    private Previo previo(DSLContext dsl, UUID grupoId) {
        var fondo = fondos.delGrupo(dsl, grupoId).orElse(null);
        if (fondo == null) {
            return null;
        }
        if (terminado(dsl, fondo)) {
            return new Previo(fondo.moneda(), true, List.of());
        }
        var personas = new LinkedHashSet<UUID>();
        fondos.aportantes(dsl, fondo.id(), fondo.moneda()).forEach(a -> personas.add(a.participanteId()));
        personas.addAll(
                cierres.deudaPorParticipante(dsl, grupoId, fondo.moneda()).keySet());
        return new Previo(fondo.moneda(), false, List.copyOf(personas));
    }

    private boolean terminado(DSLContext dsl, FondoRepositorio.Fondo fondo) {
        return "CERRADO".equals(fondo.estado()) || cierres.yaSeDevolvio(dsl, fondo.id());
    }

    private Salida cerrarBajoCandado(
            DSLContext dsl,
            UUID grupoId,
            Dinero libro,
            Map<UUID, CriterioDeResiduo.Criterio> criterios,
            Map<UUID, UUID> usuarios,
            UUID correlationId) {
        var fondoId = fondos.delGrupo(dsl, grupoId).orElseThrow().id();
        var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
        if (terminado(dsl, fondo)) {
            return new Salida(Resultado.YA_CERRADO, null);
        }
        if (new DevolucionSinSaldoRepositorio().abiertas(dsl, fondoId) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 6),
                    "El fondo tiene devoluciones que no pudo descontar: Tesoreria las resuelve antes del cierre.");
        }
        // Los recargos se reparten con dos firmas, que este cierre automatico no tiene: se frena en vez de repartirlos.
        if (new RecargosDelFondoRepositorio().netos(dsl, fondoId).signum() != 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 6),
                    "El fondo tiene recargos por repartir, que necesitan dos firmas antes del cierre.");
        }
        Moneda moneda = fondo.moneda();
        var aportes = new HashMap<UUID, Dinero>();
        fondos.aportantes(dsl, fondoId, moneda).forEach(a -> aportes.put(a.participanteId(), a.aportado()));
        var debidas = cierres.deudaPorParticipante(dsl, grupoId, moneda);
        var todos = new LinkedHashSet<>(aportes.keySet());
        todos.addAll(debidas.keySet());
        var personas = new ArrayList<Persona>();
        for (UUID id : todos) {
            var c = criterios.get(id);
            if (c == null || !usuarios.containsKey(id)) {
                throw new ErrorDeNegocio(CodigoError.de(31, 4), "El fondo cambio mientras se cerraba: reintenta.");
            }
            personas.add(new Persona(
                    id,
                    aportes.getOrDefault(id, Dinero.cero(moneda)),
                    debidas.getOrDefault(id, Dinero.cero(moneda)),
                    c.nivel(),
                    c.ordenDeSorteo()));
        }
        // Un fondo sin aportes ni deudas cierra en cero.
        var cero = Dinero.cero(moneda);
        var cierre = personas.isEmpty()
                ? new RepartoDelCierreA5.Cierre(cero, cero, cero, List.of())
                : RepartoDelCierreA5.calcular(personas, moneda);
        Dinero devuelto = cierre.totalDevuelto();
        // Las partidas a aclarar estan en la billetera y en el libro, pero no son de ningun aportante.
        Dinero apartado = new PartidasAAclarar().enElFondo(dsl, fondo);
        if (!libro.equals(fondo.saldoDisponible().mas(apartado)) || !devuelto.equals(fondo.saldoDisponible())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 6),
                    "El fondo no cuadra: libro " + libro + ", billetera " + fondo.saldoDisponible() + ", a devolver "
                            + devuelto + ".");
        }
        asentar(dsl, grupoId, fondo, cierre, usuarios, correlationId);
        return new Salida(Resultado.CERRADO, cierre);
    }

    private void asentar(
            DSLContext dsl,
            UUID grupoId,
            FondoRepositorio.Fondo fondo,
            RepartoDelCierreA5.Cierre cierre,
            Map<UUID, UUID> usuarios,
            UUID correlationId) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        UUID fondoId = fondo.id();
        Dinero devuelto = cierre.totalDevuelto();
        Dinero castigado = cierre.compensado().mas(cierre.repartido());
        if (!castigado.esCero()) {
            // No mueve caja (la plata salio al cubrir). La deuda del moroso NO se borra (ADR-056 A6).
            fondos.registrarMovimiento(
                    dsl,
                    fondoId,
                    "CASTIGO_INCOBRABLE",
                    castigado,
                    fondo.saldoDisponible(),
                    "FONDO",
                    fondoId,
                    "Compensacion y reparto de lo incobrable al cierre",
                    null,
                    "CASTIGO_INCOBRABLE|FONDO|" + fondoId,
                    ahora);
            CompensacionDelMoroso.aplicar(dsl, deudas, outbox, grupoId, correlationId, cierre);
            deudas.castigarLasDelGrupo(dsl, grupoId);
        }
        if (!devuelto.esCero()) {
            fondos.registrarMovimiento(
                    dsl,
                    fondoId,
                    "DEVOLUCION_A_PARTICIPANTES",
                    devuelto,
                    fondo.saldoDisponible().menos(devuelto),
                    "DEVOLUCION",
                    fondoId,
                    "Devolucion del fondo al cerrar el ciclo",
                    null,
                    "DEVOLUCION_A_PARTICIPANTES|DEVOLUCION|" + fondoId,
                    ahora);
        }
        var devoluciones = new ArrayList<Map<String, Object>>();
        for (var l : cierre.lineas()) {
            fondos.registrarDevolucion(
                    dsl,
                    fondoId,
                    l.participanteId(),
                    l.aportado(),
                    l.aportado().menos(l.aDevolver()),
                    l.aDevolver(),
                    Dinero.cero(l.aDevolver().moneda()),
                    "CALCULADA",
                    ahora);
            if (!l.aDevolver().esCero()) {
                devoluciones.add(Map.of(
                        "participanteId", l.participanteId().toString(),
                        "usuarioId", usuarios.get(l.participanteId()).toString(),
                        "monto", l.aDevolver().monto().toPlainString(),
                        "moneda", l.aDevolver().moneda().name()));
            }
        }
        if (!fondos.cerrar(dsl, fondoId, devuelto, castigado, fondo.version())) {
            throw new IllegalStateException("El fondo " + fondoId + " cambio de version bajo candado.");
        }
        EventosDelCierreA5.emitir(dsl, outbox, grupoId, fondo, cierre, devoluciones, correlationId);
    }
}
