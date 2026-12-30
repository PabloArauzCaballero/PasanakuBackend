package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientoDeDevolucionDelFondo;
import bo.aportaya.garantia.dominio.DevolucionDelFondo;
import bo.aportaya.garantia.dominio.puertos.TitularDelParticipante;
import bo.aportaya.garantia.infraestructura.DevolucionSinSaldoRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.RepartosPorFirmarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-29 · Devolver los aportes del fondo de garantia.
 *
 * <p>Cuando el grupo termina, lo que quedo del fondo vuelve a quienes lo pusieron. **No
 * se devuelve mas de lo aportado ni un importe negativo** (R-GAR-06), y lo que el fondo
 * gasto en cubrir lo pierden **todos en proporcion**: esa es la idea de un fondo mutual.
 * Descontarselo solo a quien incumplio seria una deuda, no una garantia — y para eso ya
 * esta la subrogacion.
 *
 * <p>El remanente se ajusta en la ultima devolucion para que la suma cierre exacta
 * contra el saldo. Sin eso, repartir entre tres deja centavos flotando que nadie sabe
 * de quien son.
 */
@Service
public class CU29DevolverFondo {

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final TitularDelParticipante titulares;
    private final RepartoDeRecargosSobrantes recargos;

    public CU29DevolverFondo(
            Datos datos,
            FondoRepositorio fondos,
            Outbox outbox,
            Reloj reloj,
            TitularDelParticipante titulares,
            RepartoDeRecargosSobrantes recargos) {
        this.recargos = recargos;
        this.datos = datos;
        this.fondos = fondos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.titulares = titulares;
    }

    /** Cuanto esperar antes de reintentar cuando `grupos` no contesta quien es el titular (98.2.4). */
    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    @Transactional
    public SalidaDevolucion devolver(EntradaDevolucion entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var fondo = fondos.delGrupo(dsl, entrada.grupoId())
                    .orElseThrow(
                            () -> new ErrorDeNegocio(CodigoError.de(29, 1), "Ese grupo no tiene fondo de garantia."));

            // AP-CU29-01: no se devuelve con el grupo en curso. El fondo esta ahi para
            // cubrir lo que falta, y devolverlo antes lo deja sin respaldo.
            if (!entrada.grupoCerrado()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(29, 1),
                        "El grupo todavia no termino: devolver el fondo ahora lo deja sin respaldo.");
            }
            // AP-CU29-02: con deudas vivas tampoco. Devolver mientras alguien debe es
            // repartir plata que todavia tiene dueno.
            if (entrada.deudasVivas() > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(29, 2),
                        "Quedan " + entrada.deudasVivas() + " deuda(s) sin resolver: el fondo no se reparte todavia.");
            }

            // R-GAR-20 · tampoco con una devolucion que el fondo no pudo descontar: repartido, ya no queda de donde
            // cubrirla.
            // Bloquea el fondo primero: un aviso que llega a la vez espera, o ya dejo su pendiente.
            fondos.bloquear(dsl, fondo.id());
            if (new DevolucionSinSaldoRepositorio().abiertas(dsl, fondo.id()) > 0) {
                throw new ErrorDeNegocio(
                        CodigoError.de(29, 2),
                        "Hay devoluciones que el fondo no pudo descontar: Tesoreria tiene que resolverlas antes de repartirlo.");
            }

            // Una devolucion por participante y fondo: la BASE lo sostiene
            // (uq_devolucion_fondo_participante). Si el fondo ya quedo en cero, el
            // reparto ya se hizo — repetirlo escribiria filas de cero que no
            // significan nada y romperia ese unico.
            if (fondo.saldoDisponible().monto().signum() == 0) {
                return new SalidaDevolucion(
                        fondo.id(),
                        fondo.totalAportado(),
                        Dinero.cero(fondo.moneda()),
                        fondo.totalAportado(),
                        List.of(),
                        false);
            }

            var aportantes = fondos.aportantes(dsl, fondo.id(), fondo.moneda()).stream()
                    .map(a -> new DevolucionDelFondo.Aportante(a.participanteId(), a.aportado()))
                    .toList();
            // Con el reparto de recargos encendido, un fondo que solo tiene recargos tambien se puede devolver.
            var reparto = aportantes.isEmpty() && recargos.habilitado()
                    ? new DevolucionDelFondo.Reparto(fondo.saldoDisponible(), Dinero.cero(fondo.moneda()), List.of())
                    : DevolucionDelFondo.repartir(fondo.saldoDisponible(), aportantes);
            var lineas =
                    recargos.sumar(dsl, fondo.id(), entrada.grupoId(), fondo.saldoDisponible(), reparto.devoluciones());
            if (lineas.isEmpty()) {
                throw new ErrorDeNegocio(CodigoError.de(29, 3), "No hay aportantes a quienes devolver.");
            }

            // R-GAR-33 · con recargos para repartir y sin las dos firmas no se devuelve nada: queda anotado
            // esperandolas.
            var porRecargos = lineas.stream()
                    .map(DevolucionDelFondo.Devolucion::porRecargos)
                    .reduce(Dinero.cero(fondo.moneda()), Dinero::mas);
            var porFirmar = new RepartosPorFirmarRepositorio();
            if (!porRecargos.esCero() && !porFirmar.autorizado(dsl, fondo.id(), porRecargos.monto())) {
                porFirmar.anotar(
                        dsl,
                        fondo.id(),
                        entrada.grupoId(),
                        porRecargos.monto(),
                        fondo.moneda().name(),
                        ahora);
                return new SalidaDevolucion(
                        fondo.id(),
                        fondo.totalAportado(),
                        Dinero.cero(fondo.moneda()),
                        Dinero.cero(fondo.moneda()),
                        List.of(),
                        true);
            }

            // D24 · cada beneficiario necesita su usuario para que el mayor acredite SU billetera. Se resuelve ANTES de
            // escribir nada: si `grupos` no contesta por alguno, la devolucion entera falla cerrada y se reintenta;
            // nunca
            // se acredita a medias ni se completa un usuario supuesto (regla 98.1, supuesto A1 del plan dec6).
            var usuarios = usuariosDe(lineas);

            // Lo consumido es de lo aportado al fondo: los recargos repartidos no cuentan.
            Dinero consumidoTotal =
                    recargos.habilitado() && reparto.saldoARepartir().esMayorQue(reparto.totalAportado())
                            ? Dinero.cero(fondo.moneda())
                            : reparto.totalAportado().menos(reparto.saldoARepartir());
            Dinero devuelto = Dinero.cero(fondo.moneda());
            for (var devolucion : lineas) {
                // Lo consumido se le imputa a cada uno en proporcion a lo que puso.
                Dinero consumidoSuyo =
                        devolucion.aportado().menos(devolucion.aDevolver().menos(devolucion.porRecargos()));
                fondos.registrarDevolucion(
                        dsl,
                        fondo.id(),
                        devolucion.participanteId(),
                        devolucion.aportado(),
                        consumidoSuyo,
                        devolucion.aDevolver(),
                        devolucion.porRecargos(),
                        "CALCULADA",
                        ahora);
                devuelto = devuelto.mas(devolucion.aDevolver());
            }

            Dinero saldoDespues = fondo.saldoDisponible().menos(devuelto);
            if (!fondos.moverSaldo(
                    dsl,
                    fondo.id(),
                    Dinero.cero(fondo.moneda()).menos(devuelto),
                    Dinero.cero(fondo.moneda()),
                    fondo.version())) {
                throw new ErrorDeNegocio(CodigoError.de(29, 1), "Otro proceso movio el fondo primero: reintenta.");
            }
            // B-02 · R-GAR-14: un solo movimiento de devolucion por fondo (clave DEVOLUCION_A_PARTICIPANTES|DEVOLUCION|
            // fondoId). Antes de llegar aca ya lo impiden el saldo en cero y uq_devolucion_fondo_participante; si aun
            // asi la clave estuviera, se aborta todo: el saldo de arriba ya se movio y no puede quedar sin movimiento.
            if (fondos.registrarMovimiento(
                            dsl,
                            fondo.id(),
                            "DEVOLUCION_A_PARTICIPANTES",
                            devuelto,
                            saldoDespues,
                            "DEVOLUCION",
                            fondo.id(),
                            "Devolucion del fondo al cerrar el grupo",
                            // H3.S7.M3: un proceso de sistema (consumidor) no es un usuario: la FK exige uno real y la
                            // columna admite NULL; el motivo y la traza dicen que fue el sistema.
                            ctx.esSistema() ? null : ctx.usuarioId(),
                            // Un fondo se devuelve una sola vez: el hecho es el fondo.
                            "DEVOLUCION_A_PARTICIPANTES|DEVOLUCION|" + fondo.id(),
                            ahora)
                    .isEmpty()) {
                // R1-08: el codigo AP-CU29-01 tambien significa "reintenta"; el motivo estable dice que esto es
                // definitivo.
                throw new ErrorDeNegocio(
                        CodigoError.de(29, 1),
                        "El fondo ya se devolvio: no se reparte dos veces.",
                        Map.of("motivo", "FONDO_YA_DEVUELTO"));
            }

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "garantia.fondo_devuelto",
                            "fondo_garantia",
                            fondo.id(),
                            Map.of(
                                    "grupoId", entrada.grupoId().toString(),
                                    "totalAportado", reparto.totalAportado().toString(),
                                    "totalDevuelto", devuelto.toString(),
                                    "consumidoPorCoberturas", consumidoTotal.toString(),
                                    "beneficiarios", Integer.toString(lineas.size()),
                                    // D24: el movimiento del fondo va al mayor (propuesta; la registra
                                    // nucleo-financiero).
                                    "asiento", new AsientoDeDevolucionDelFondo(fondo.id(), devuelto).comoCarga(),
                                    // D24 · a quien le vuelve cuanto: el mayor acredita cada billetera una vez.
                                    "devoluciones", cargaDeDevoluciones(lineas, usuarios)),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaDevolucion(fondo.id(), reparto.totalAportado(), devuelto, consumidoTotal, lineas, false);
        });
    }

    private List<UUID> usuariosDe(List<DevolucionDelFondo.Devolucion> devoluciones) {
        var usuarios = new ArrayList<UUID>(devoluciones.size());
        for (var devolucion : devoluciones) {
            UUID usuario;
            try {
                usuario = titulares.usuarioDe(devolucion.participanteId()).orElse(null);
            } catch (RuntimeException caido) {
                // Un fallo de `grupos` es «no se sabe»: se trata igual que la ausencia.
                usuario = null;
            }
            if (usuario == null) {
                throw new ServicioNoDisponible(
                        CodigoError.de(29, 7),
                        "No pudimos confirmar a quien le vuelve cada parte del fondo: no se devuelve nada todavia."
                                + " Reintenta en unos segundos.",
                        REINTENTAR_EN_SEGUNDOS);
            }
            usuarios.add(usuario);
        }
        return usuarios;
    }

    /** Cadenas decimales y ids como texto: el contrato del evento no lleva numeros (regla 91.1.1). */
    private static List<Map<String, Object>> cargaDeDevoluciones(
            List<DevolucionDelFondo.Devolucion> devoluciones, List<UUID> usuarios) {
        var carga = new ArrayList<Map<String, Object>>(devoluciones.size());
        for (int i = 0; i < devoluciones.size(); i++) {
            var d = devoluciones.get(i);
            if (d.aDevolver().esCero()) {
                continue; // nada que acreditar: no hay movimiento de billetera que explicar
            }
            carga.add(Map.of(
                    "participanteId", d.participanteId().toString(),
                    "usuarioId", usuarios.get(i).toString(),
                    "monto", d.aDevolver().monto().toPlainString(),
                    "moneda", d.aDevolver().moneda().name()));
        }
        return List.copyOf(carga);
    }

    public record EntradaDevolucion(UUID grupoId, boolean grupoCerrado, int deudasVivas) {}

    public record SalidaDevolucion(
            UUID fondoId,
            Dinero totalAportado,
            Dinero totalDevuelto,
            Dinero consumidoPorCoberturas,
            List<DevolucionDelFondo.Devolucion> devoluciones,
            boolean enEsperaDeFirmas) {}
}
