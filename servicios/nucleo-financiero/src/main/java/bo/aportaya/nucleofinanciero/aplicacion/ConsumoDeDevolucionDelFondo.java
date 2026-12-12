package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D24 / mayor H1.S2.M4 · {@code garantia.fondo_devuelto} devuelve a la billetera de CADA beneficiario su parte del fondo.
 *
 * <p>El asiento del mayor de esta devolucion (D reserva / H saldo de usuarios, agregado por fondo) ya lo registra
 * {@link ConsumoDeAsientos}. Esta clase hace la otra mitad: el movimiento por persona. Sin ella el mayor decia que el
 * dinero habia vuelto a los usuarios y ninguna billetera lo veia (dos fuentes de verdad que divergen, regla 91.1.5).
 *
 * <ul>
 *   <li><b>Espejo del recargo</b>: el recargo por mora entro a la billetera {@code FONDO_GRUPO} de ese grupo (D34); la
 *       devolucion la DEBITA y acredita la billetera {@code USUARIO} de cada beneficiario (transaccion {@code DEVOLUCION}).
 *   <li><b>Todo o nada, una sola vez</b>: la marca {@code evento_consumido} y todas las transacciones van en la misma
 *       transaccion de base, y cada una lleva clave {@code fondo-devuelto:<fondo>:<participante>} (indice unico
 *       {@code uq_tx_idem}). Un reintento no acredita dos veces; si falta algo, no se acredita a nadie.
 *   <li><b>Sin dinero inventado</b>: si la billetera del fondo no tiene saldo para todo, o un beneficiario no tiene
 *       billetera operativa, se rechaza el evento SIN marcarlo (AP-CU12-01 / AP-CU12-03): el reproceso lo aplica cuando
 *       haya fondos. No se deja el fondo en negativo.
 *   <li><b>Vinculo al asiento</b>: ninguno. El asiento es agregado y su origen es el fondo, no cada transaccion; el
 *       vinculo entre ambos es el {@code origen_id} (el fondo). Declarado, no oculto.
 * </ul>
 */
@Service
public class ConsumoDeDevolucionDelFondo {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "nucleo-financiero.fondo-devuelto-billeteras";

    static final String ORIGEN_TRANSACCION =
            "AJUSTE"; // mismo origen que el asiento agregado de esta devolucion (catalogo cerrado)

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e4");

    public enum Resultado {
        APLICADO,
        DUPLICADO,
        SIN_BENEFICIARIOS
    }

    public record Salida(Resultado resultado, List<UUID> transacciones) {}

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentasDeSistemaRepositorio sistema;
    private final LibroDeBilletera libro;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public ConsumoDeDevolucionDelFondo(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            CuentasDeSistemaRepositorio sistema,
            LibroDeBilletera libro,
            Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.sistema = sistema;
        this.libro = libro;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(DevolucionDelFondoEvento e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return new Salida(Resultado.DUPLICADO, List.of());
            }
            if (e.beneficiarios().isEmpty()) {
                // Un evento anterior al campo `devoluciones`: no hay a quien acreditar y no se inventa.
                return new Salida(Resultado.SIN_BENEFICIARIOS, List.of());
            }
            var moneda = e.beneficiarios().get(0).monto().moneda();
            for (var b : e.beneficiarios()) {
                if (b.monto().moneda() != moneda) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(24, 7), "La devolucion mezcla monedas: no se acredita (regla 91.1.2).");
                }
                if (b.monto().esCero() || b.monto().esNegativo()) {
                    throw new ErrorDeNegocio(
                            CodigoError.de(24, 7), "Un beneficiario de la devolucion no recibe un importe positivo.");
                }
            }

            UUID fondo = sistema.fondoDelGrupo(dsl, e.grupoId(), moneda)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(12, 3),
                            "No hay billetera activa del fondo del grupo en esa moneda: se reintenta.",
                            Map.of("fondoId", e.fondoId().toString())));
            var destinos = new ArrayList<UUID>();
            for (var b : e.beneficiarios()) {
                destinos.add(sistema.cuentaOperativaDe(dsl, b.usuarioId(), moneda)
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(12, 3),
                                "Un beneficiario no tiene billetera operativa: no se acredita a nadie todavia.",
                                Map.of("participanteId", b.participanteId().toString()))));
            }

            // Todas las billeteras, bloqueadas en orden de identificador (como CU-12: sin abrazo mortal).
            Stream.concat(Stream.of(fondo), destinos.stream())
                    .distinct()
                    .sorted()
                    .forEach(id -> cuentas.bloquear(dsl, id));
            var delFondo = cuentas.ver(dsl, fondo).orElseThrow();
            if (!delFondo.operativa()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 3),
                        "La billetera del fondo de garantia no esta operativa.",
                        Map.of("fondoId", e.fondoId().toString()));
            }
            Dinero total = e.beneficiarios().stream().map(b -> b.monto()).reduce(Dinero.cero(moneda), Dinero::mas);
            if (total.esMayorQue(delFondo.disponible()) && !delFondo.permiteNegativo()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 1),
                        "La billetera del fondo de garantia no tiene saldo para devolver todo: se reintenta.",
                        Map.of("fondoId", e.fondoId().toString()));
            }

            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var hechas = new ArrayList<UUID>();
            for (int i = 0; i < e.beneficiarios().size(); i++) {
                var b = e.beneficiarios().get(i);
                String clave = "fondo-devuelto:" + e.fondoId() + ":" + b.participanteId();
                Optional<UUID> sinTitular = Optional.empty();
                libro.bloquearIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave);
                if (libro.porClaveIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave)
                        .isPresent()) {
                    continue; // ya acreditado por otro camino: una sola vez por beneficiario
                }
                String glosa = "Devolucion del fondo de garantia " + e.fondoId();
                hechas.add(libro.registrarVinculada(
                        dsl,
                        UUID.randomUUID(),
                        "DEVOLUCION",
                        ORIGEN_TRANSACCION,
                        e.fondoId(),
                        "API",
                        b.monto(),
                        clave,
                        sinTitular,
                        List.of(Pata.debito(fondo, b.monto(), glosa), Pata.credito(destinos.get(i), b.monto(), glosa)),
                        new Vinculos(Optional.of(e.grupoId()), Optional.empty()),
                        ahora));
            }
            return new Salida(Resultado.APLICADO, List.copyOf(hechas));
        });
    }
}
