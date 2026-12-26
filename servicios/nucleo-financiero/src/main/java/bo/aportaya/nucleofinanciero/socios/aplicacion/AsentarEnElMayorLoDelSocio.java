package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.socios.infraestructura.LibroDelSocioParaElMayorRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.LibroDelSocioParaElMayorRepositorio.Pata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * MKT Ola 2 · L2, decision B de Pablo («que lo asiente billetera»): el consumidor contable de lo que le pasa al socio.
 *
 * <p>La linea de billetera publica por OUTBOX, en la misma transaccion que el libro, {@code pago_a_aliado_asentado} (CU-148)
 * y {@code retiro_pagado} (CU-149 sobre CU-11), ambos con el {@code transaccionId}. Esta clase los lleva al mayor
 * ({@code asiento_contable} + {@code movimiento_contable}) con el patron de {@link
 * bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos}:
 *
 * <ul>
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido} (por {@code event_id}) y el asiento van en la MISMA
 *       transaccion; ademas, si la transaccion ya tiene su asiento CONFIRMADO, otro evento sobre ella no escribe nada.
 *   <li><b>Cuadrado</b>: el asiento replica las patas del libro (cada una a la cuenta del plan que SU billetera declara; la del
 *       comprador, a la cuenta logica {@code SALDO_USUARIOS}): Σdebe = Σhaber porque el libro ya cuadra, y CU-24 lo exige.
 *   <li><b>Reversa = contra-asiento</b>: {@code transaccion_reversada} (CU-14) reversa con CU-24 el asiento de la
 *       transaccion original ({@code asiento_reversa_id}); nunca un {@code UPDATE} ni un {@code DELETE} sobre el mayor.
 *   <li><b>Sin cuenta no se asienta</b>: una billetera sin cuenta del plan (la de {@code SOCIO_COMERCIAL} hereda la de la
 *       obligacion con aliados, 2.3.02 del plan MINIMO por decision de Pablo, 2026-12-06) rechaza el evento SIN
 *       marcarlo, para que el reproceso lo asiente cuando la cuenta exista. No se inventa un codigo (regla 97.5.4).
 *   <li><b>Alcance</b>: solo transacciones donde interviene una cuenta {@code SOCIO_COMERCIAL}; las demas ({@code
 *       retiro_pagado} de una persona, pago a un aliado sin socio) se marcan consumidas sin asiento: el suyo nace con el movimiento.
 * </ul>
 */
@Service
public class AsentarEnElMayorLoDelSocio {

    public static final String CONSUMIDOR = "nucleo-financiero.mayor-de-socios";
    public static final String PAGO_AL_SOCIO = "nucleo_financiero.pago_a_aliado_asentado";
    public static final String RETIRO_PAGADO = "nucleo_financiero.retiro_pagado";
    public static final String REVERSA = "nucleo_financiero.transaccion_reversada";
    static final String SALDO_USUARIOS = "SALDO_USUARIOS";

    /** Identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e3");

    public enum Resultado {
        ASENTADO,
        REVERSADO,
        DUPLICADO,
        YA_ASENTADO,
        YA_REVERSADO,
        SIN_SOCIO
    }

    public record EventoRecibido(UUID eventoId, String tipo, UUID correlationId, JsonNode carga) {}

    public record Salida(Resultado resultado, Optional<UUID> asientoId) {
        static Salida de(Resultado r) {
            return new Salida(r, Optional.empty());
        }
    }

    private final Datos datos;
    private final CU24RegistrarAsiento cu24;
    private final LibroDelSocioParaElMayorRepositorio libro;
    private final CuentasLogicas logicas;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public AsentarEnElMayorLoDelSocio(
            Datos datos, CU24RegistrarAsiento cu24, LibroDelSocioParaElMayorRepositorio libro, CuentasLogicas logicas) {
        this.datos = datos;
        this.cu24 = cu24;
        this.libro = libro;
        this.logicas = logicas;
    }

    @Transactional
    public Salida procesar(EventoRecibido evento) {
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(evento.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, evento.eventoId(), CONSUMIDOR)) {
                return Salida.de(Resultado.DUPLICADO);
            }
            return switch (evento.tipo()) {
                case PAGO_AL_SOCIO, RETIRO_PAGADO ->
                    asentar(dsl, uuidDe(evento.carga(), "transaccionId"), evento.tipo(), ctx);
                case REVERSA -> reversar(dsl, uuidDe(evento.carga(), "transaccionOriginalId"), evento.tipo(), ctx);
                default ->
                    throw new ErrorDeNegocio(
                            CodigoError.de(24, 7),
                            "El evento " + evento.tipo() + " no es de los que asienta el socio.");
            };
        });
    }

    private Salida asentar(org.jooq.DSLContext dsl, UUID transaccionId, String tipo, ContextoSesion ctx) {
        List<Pata> patas = libro.patasDe(dsl, transaccionId);
        if (patas.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(24, 7),
                    "La transaccion del evento no existe en el libro.",
                    Map.of("transaccionId", transaccionId.toString()));
        }
        if (patas.stream().noneMatch(p -> "SOCIO_COMERCIAL".equals(p.tipoDeCuenta()))) {
            return Salida.de(Resultado.SIN_SOCIO);
        }
        if (libro.asientoDe(dsl, transaccionId).isPresent()) {
            return Salida.de(Resultado.YA_ASENTADO);
        }
        List<Partida> partidas = new ArrayList<>();
        for (Pata p : patas) {
            Moneda moneda = Moneda.valueOf(p.moneda());
            String codigo = p.cuentaContableCodigo() != null
                    ? p.cuentaContableCodigo()
                    : "USUARIO".equals(p.tipoDeCuenta())
                            ? logicas.codigoDe(SALDO_USUARIOS, moneda).orElse(null)
                            : null;
            if (codigo == null) {
                throw new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "La billetera " + p.tipoDeCuenta() + " en " + moneda
                                + " no tiene cuenta del plan: no se asienta (DECISION_REQUIRED de contabilidad).",
                        Map.of("tipoDeCuenta", p.tipoDeCuenta(), "moneda", moneda.name()));
            }
            partidas.add(new Partida(
                    codigo,
                    p.esDebito() ? p.monto() : BigDecimal.ZERO,
                    p.esDebito() ? BigDecimal.ZERO : p.monto(),
                    moneda));
        }
        String glosa = (PAGO_AL_SOCIO.equals(tipo) ? "Pago al socio, transaccion " : "Retiro del socio, transaccion ")
                + transaccionId;
        var asiento = cu24.ejecutar(
                dsl,
                new EntradaAsiento(OrigenAsiento.BILLETERA, transaccionId, partidas, glosa, Optional.empty()),
                ctx);
        return new Salida(Resultado.ASENTADO, Optional.of(asiento.asientoId()));
    }

    private Salida reversar(org.jooq.DSLContext dsl, UUID originalId, String tipo, ContextoSesion ctx) {
        List<Pata> patas = libro.patasDe(dsl, originalId);
        if (patas.stream().noneMatch(p -> "SOCIO_COMERCIAL".equals(p.tipoDeCuenta()))) {
            return Salida.de(Resultado.SIN_SOCIO);
        }
        var asiento = libro.asientoDe(dsl, originalId)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 6),
                        "El asiento que esta reversa corrige todavia no esta registrado: se reintenta.",
                        Map.of("transaccionId", originalId.toString())));
        if (asiento.contraAsientoId().isPresent()) {
            return new Salida(Resultado.YA_REVERSADO, asiento.contraAsientoId());
        }
        var contra = cu24.reversar(dsl, asiento.asientoId(), "evento " + tipo, ctx);
        return new Salida(Resultado.REVERSADO, Optional.of(contra.asientoId()));
    }

    private static UUID uuidDe(JsonNode carga, String campo) {
        try {
            return UUID.fromString(carga.path(campo).asText());
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no trae un " + campo + " valido.");
        }
    }
}
