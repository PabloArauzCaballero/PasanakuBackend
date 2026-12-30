package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.CierreDelCiclo;
import bo.aportaya.garantia.dominio.DevolucionDelFondo;
import bo.aportaya.garantia.dominio.puertos.CriterioDeResiduo;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.DevolucionSinSaldoRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.RepartosPorFirmarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F3.S3.M6 · cierre del ciclo: devuelve a cada uno su aporte menos su parte del incobrable, calculado DESDE EL MAYOR, y
 * deja el fondo en cero. Cada devolucion sale como un evento {@code garantia.devolucion_calculada} con clave estable:
 * {@code entregas} la consume y la procesa como desembolso con las reglas de F3.S2 (cuenta verificada, enfriamiento,
 * idempotencia). Aca no se mueve plata: se calcula, se asienta lo que corresponde y se pide.
 *
 * <p>Orden: se pregunta al mayor y al criterio de residuo FUERA de la transaccion (llamadas remotas); dentro se
 * verifica el CUADRE con el fondo bloqueado: el saldo del mayor, la caja del fondo y el total a devolver mas el
 * incobrable tienen que coincidir. Si no cuadra, no se cierra y no se escribe nada. Un mayor que no responde tampoco
 * habilita el cierre: no se asume.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CierreDelCicloDelFondo {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f4");

    public enum Resultado {
        CERRADO,
        YA_CERRADO,
        /** R-GAR-33 · sobran recargos y faltan las dos firmas: queda anotado y no se escribe nada mas. */
        ESPERA_FIRMAS
    }

    public record Salida(Resultado resultado, CierreDelCiclo.Cierre cierre) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final FondoRepositorio fondos;
    private final DeudaRepositorio deudas;
    private final SaldoDelFondoEnElMayor mayor;
    private final CriterioDeResiduo criterio;
    private final Outbox outbox;
    private final Reloj reloj;
    private final RepartoDeRecargosSobrantes recargos;

    public CierreDelCicloDelFondo(
            Datos datos,
            TransactionTemplate transaccion,
            FondoRepositorio fondos,
            DeudaRepositorio deudas,
            SaldoDelFondoEnElMayor mayor,
            CriterioDeResiduo criterio,
            Outbox outbox,
            Reloj reloj,
            RepartoDeRecargosSobrantes recargos) {
        this.recargos = recargos;
        this.datos = datos;
        this.transaccion = transaccion;
        this.fondos = fondos;
        this.deudas = deudas;
        this.mayor = mayor;
        this.criterio = criterio;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** {@code grupoCerrado} lo afirma {@code grupos} (dueno del dato); sin el no se cierra el fondo. */
    public Salida cerrar(UUID grupoId, Moneda moneda, boolean grupoCerrado, UUID correlationId) {
        if (!grupoCerrado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(31, 3), "El grupo todavia no termino: cerrar el fondo ahora lo deja sin respaldo.");
        }
        Dinero saldoDelMayor = mayor.saldoDelFondo(grupoId, moneda)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(31, 4), "El mayor no pudo informar el saldo del fondo: no se cierra a ciegas."));
        // Quienes aportaron: se leen en la transaccion; el criterio se pide antes con la misma lista estable.
        List<UUID> aportantes = transaccion.execute(
                t -> datos.conContexto(ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString())), dsl -> {
                    var fondo = fondos.delGrupo(dsl, grupoId).orElse(null);
                    return fondo == null
                            ? List.<UUID>of()
                            : fondos.aportantes(dsl, fondo.id(), moneda).stream()
                                    .map(FondoRepositorio.Aportante::participanteId)
                                    .toList();
                }));
        Map<UUID, CriterioDeResiduo.Criterio> criterios = criterio.de(grupoId, aportantes)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(31, 4), "No se pudo resolver el orden del residuo: no se cierra a ojo."));

        return transaccion.execute(
                t -> datos.conContexto(ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString())), dsl -> {
                    var fondoId = fondos.delGrupo(dsl, grupoId)
                            .orElseThrow(() ->
                                    new ErrorDeNegocio(CodigoError.de(31, 5), "El grupo no tiene fondo de garantia."))
                            .id();
                    var fondo = fondos.bloquear(dsl, fondoId).orElseThrow();
                    if ("CERRADO".equals(fondo.estado())) {
                        return new Salida(Resultado.YA_CERRADO, null);
                    }
                    if (fondo.moneda() != moneda) {
                        throw new ErrorDeNegocio(CodigoError.de(31, 5), "La moneda pedida no es la del fondo.");
                    }
                    // R-GAR-20 · repartido el fondo, ya no queda de donde cubrir lo que no se pudo descontar.
                    if (new DevolucionSinSaldoRepositorio().abiertas(dsl, fondoId) > 0) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(31, 6),
                                "El fondo tiene devoluciones que no pudo descontar: Tesoreria las resuelve antes del cierre.");
                    }
                    var aportes = fondos.aportantes(dsl, fondoId, moneda).stream()
                            .map(a -> {
                                var c = criterios.get(a.participanteId());
                                if (c == null) {
                                    throw new ErrorDeNegocio(
                                            CodigoError.de(31, 4), "Falta el criterio de residuo de un aportante.");
                                }
                                return new CierreDelCiclo.Aporte(
                                        a.participanteId(), a.aportado(), c.nivel(), c.ordenDeSorteo());
                            })
                            .toList();
                    Dinero incobrable = deudas.incobrableDelGrupo(dsl, grupoId, moneda);
                    var cierre = CierreDelCiclo.calcular(aportes, incobrable);

                    // Los recargos por atraso que sobraron se suman segun lo pagado (apagado: quedan las mismas
                    // lineas).
                    var base = cierre.devoluciones().stream()
                            .map(d ->
                                    new DevolucionDelFondo.Devolucion(d.participanteId(), d.aportado(), d.aDevolver()))
                            .toList();
                    var lineas = recargos.sumar(dsl, fondoId, grupoId, fondo.saldoDisponible(), base);
                    Dinero devuelto = lineas.stream()
                            .map(DevolucionDelFondo.Devolucion::aDevolver)
                            .reduce(Dinero.cero(moneda), Dinero::mas);
                    // CUADRE: mayor == caja del fondo == lo que se devuelve. Si no, no se cierra y no se escribe nada.
                    if (!saldoDelMayor.equals(fondo.saldoDisponible()) || !devuelto.equals(fondo.saldoDisponible())) {
                        throw new ErrorDeNegocio(
                                CodigoError.de(31, 6),
                                "El fondo no cuadra: mayor " + saldoDelMayor + ", caja " + fondo.saldoDisponible()
                                        + ", a devolver " + devuelto + ".");
                    }

                    var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
                    Dinero porRecargos = lineas.stream()
                            .map(DevolucionDelFondo.Devolucion::porRecargos)
                            .reduce(Dinero.cero(moneda), Dinero::mas);
                    var porFirmar = new RepartosPorFirmarRepositorio();
                    if (!porRecargos.esCero() && !porFirmar.autorizado(dsl, fondoId, porRecargos.monto())) {
                        porFirmar.anotar(dsl, fondoId, grupoId, porRecargos.monto(), moneda.name(), ahora);
                        return new Salida(Resultado.ESPERA_FIRMAS, cierre);
                    }
                    if (!incobrable.esCero()) {
                        // El castigo no mueve caja (la plata ya salio al cubrir): el saldo resultante es el mismo.
                        fondos.registrarMovimiento(
                                dsl,
                                fondoId,
                                "CASTIGO_INCOBRABLE",
                                incobrable,
                                fondo.saldoDisponible(),
                                "FONDO",
                                fondoId,
                                "Incobrable al cierre del ciclo, repartido entre los aportantes",
                                null,
                                "CASTIGO_INCOBRABLE|FONDO|" + fondoId,
                                ahora);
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
                    var delIncobrable = cierre.devoluciones().stream()
                            .collect(Collectors.toMap(
                                    CierreDelCiclo.Devolucion::participanteId,
                                    CierreDelCiclo.Devolucion::parteDelIncobrable));
                    for (var d : lineas) {
                        fondos.registrarDevolucion(
                                dsl,
                                fondoId,
                                d.participanteId(),
                                d.aportado(),
                                delIncobrable.getOrDefault(d.participanteId(), Dinero.cero(moneda)),
                                d.aDevolver(),
                                d.porRecargos(),
                                "CALCULADA",
                                ahora);
                        if (d.aDevolver().esCero()) {
                            continue;
                        }
                        // Una devolucion = una solicitud de desembolso, con clave estable (regla 91.1.4).
                        outbox.emitir(
                                dsl,
                                new EventoDominio(
                                        "garantia.devolucion_calculada",
                                        "devolucion_fondo",
                                        d.participanteId(),
                                        Map.of(
                                                "fondoId", fondoId.toString(),
                                                "grupoId", grupoId.toString(),
                                                "participanteId",
                                                        d.participanteId().toString(),
                                                "monto", d.aDevolver().toString(),
                                                "moneda", moneda.name(),
                                                "idempotenciaId", "DEVOLUCION|" + fondoId + "|" + d.participanteId()),
                                        correlationId));
                    }
                    if (!fondos.cerrar(dsl, fondoId, devuelto, incobrable, fondo.version())) {
                        throw new IllegalStateException("El fondo " + fondoId + " cambio de version bajo candado.");
                    }
                    outbox.emitir(
                            dsl,
                            new EventoDominio(
                                    "garantia.fondo_cerrado",
                                    "fondo_garantia",
                                    fondoId,
                                    Map.of(
                                            "grupoId", grupoId.toString(),
                                            "totalAportado",
                                                    cierre.totalAportado().toString(),
                                            "totalDevuelto", devuelto.toString(),
                                            "incobrable", incobrable.toString(),
                                            "moneda", moneda.name(),
                                            // El mayor registra SOLO el castigo: la devolucion la asienta
                                            // `fondo_devuelto`
                                            // (CU-29, D24). Dos eventos por el mismo dinero seria asentarlo dos veces.
                                            "asiento", CierreDelCiclo.castigoComoCarga(fondoId, incobrable),
                                            "asientos",
                                                    Map.of(
                                                            "castigo", CierreDelCiclo.asientoDelCastigo(incobrable),
                                                            "devolucion",
                                                                    CierreDelCiclo.asientoDeLaDevolucion(devuelto))),
                                    correlationId));
                    return new Salida(Resultado.CERRADO, cierre);
                }));
    }
}
