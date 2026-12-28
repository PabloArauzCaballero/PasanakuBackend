package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.Extracto;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-15 · Emitir extracto y certificado de saldo.
 *
 * <p>**Si el extracto no cuadra, no se emite** ({@link ArmarExtracto}). Uno con una cifra
 * que no coincide es peor que no tener extracto: la persona lo usa para
 * un tramite, se lo rechazan, y descubre el error cuando ya le costo algo. La emision
 * se bloquea y el descuadre queda registrado para que alguien lo mire.
 *
 * <p>El certificado lleva folio y hash para que **un tercero pueda verificarlo sin
 * llamarnos**: un banco que recibe el papel tiene que poder confirmar que es nuestro
 * sin depender de que atendamos el telefono.
 */
@Service
public class CU15EmitirExtracto {

    private final Datos datos;
    private final ExtractoRepositorio extractos;
    private final CuentaBilleteraRepositorio cuentas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final ArmarExtracto armar;

    public CU15EmitirExtracto(
            Datos datos,
            ExtractoRepositorio extractos,
            CuentaBilleteraRepositorio cuentas,
            Outbox outbox,
            Reloj reloj,
            ArmarExtracto armar) {
        this.datos = datos;
        this.extractos = extractos;
        this.cuentas = cuentas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.armar = armar;
    }

    /**
     * El resumen que se ve en pantalla antes de bajar el archivo ({@link CU15DescargarExtracto}).
     *
     * <p>Un descuadre se DEVUELVE en vez de lanzarse: el criterio pide bloquear la emision y dejar constancia, y una
     * excepcion revierte la constancia.
     *
     * <p>El tope de tiempo va aca porque esta es la transaccion de afuera: Spring ignora el de {@link ArmarExtracto}
     * cuando se une a una que ya esta abierta.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ, timeout = ArmarExtracto.SEGUNDOS_DE_LECTURA)
    public SalidaExtracto emitir(EntradaExtracto entrada, ContextoSesion ctx) {
        // AP-CU15-03: solo el titular, o quien tenga permiso explicito sobre la cuenta.
        var armado = armar.armar(
                entrada.cuentaBilleteraId(), entrada.desde(), entrada.hasta(), entrada.tienePermisoDelegado(), ctx);
        return datos.conContexto(ctx, dsl -> {
            // D9 (regla 90.2.7): leer el extracto de OTRA persona deja rastro de lectura, en la misma transaccion: si
            // el
            // rastro no se escribe, no se devuelve el extracto. Dice quien, de quien y desde donde; nunca los importes.
            if (!armado.titularId().equals(ctx.usuarioId())) {
                extractos.registrarLecturaAjena(
                        dsl,
                        ctx.usuarioId(),
                        armado.titularId(),
                        entrada.ipOrigen(),
                        reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            var extracto = armado.extracto();
            if (armado.contradiccion().isPresent()) {
                return new SalidaExtracto(
                        armado.cuentaId(),
                        extracto,
                        armado.contradiccion().get(),
                        null,
                        false,
                        "El extracto no cuadra con el cierre del dia: ya avisamos para que lo revisen.",
                        armado.diasSinCerrar());
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "nucleo_financiero.extracto_emitido",
                            "cuenta_billetera",
                            armado.cuentaId(),
                            Map.of(
                                    "desde", entrada.desde().toString(),
                                    "hasta", entrada.hasta().toString()),
                            UUID.fromString(ctx.traza().id())));
            String hash = sellar(
                    armado.cuentaId(),
                    entrada.desde(),
                    entrada.hasta(),
                    extracto.saldoFinal(),
                    extracto.lineas().size());
            return new SalidaExtracto(
                    armado.cuentaId(), extracto, extracto.saldoFinal(), hash, true, null, armado.diasSinCerrar());
        });
    }

    /** El certificado: un papel con folio y hash que un tercero puede verificar. */
    @Transactional
    public SalidaCertificado certificar(EntradaCertificado entrada, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);

        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.ver(dsl, entrada.cuentaBilleteraId())
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(15, 3), "Esa billetera no existe."));

            var cierre = extractos
                    .cierreDelDia(dsl, cuenta.id(), entrada.fechaCorte())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(15, 1), "No hay cierre del " + entrada.fechaCorte() + "."));

            String folio = extractos.siguienteFolio(dsl, ahora.getYear());
            String hash = sellar(cuenta.id(), entrada.fechaCorte(), entrada.fechaCorte(), cierre.disponible(), 0);

            UUID certificadoId = extractos.emitirCertificado(
                    dsl,
                    cuenta.id(),
                    ctx.usuarioId(),
                    folio,
                    entrada.motivo(),
                    cierre.disponible(),
                    entrada.fechaCorte(),
                    hash,
                    entrada.urlDocumento(),
                    ahora);

            return new SalidaCertificado(certificadoId, folio, hash, cierre.disponible());
        });
    }

    /** Lo que permite a un tercero confirmar el papel sin llamarnos. */
    @Transactional
    public boolean verificar(String folio, String hash, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> extractos.coincideFolioYHash(dsl, folio, hash));
    }

    /**
     * El sello del documento.
     *
     * <p>SHA-256 sobre los datos que no pueden cambiar sin cambiar el hecho. No
     * protege un secreto: sella un contenido, y por eso tiene que poder recomputarlo
     * cualquiera que tenga los mismos datos.
     */
    private String sellar(UUID cuentaId, LocalDate desde, LocalDate hasta, Dinero saldo, int movimientos) {
        String material = String.join(
                "|",
                cuentaId.toString(),
                desde.toString(),
                hasta.toString(),
                saldo.toString(),
                Integer.toString(movimientos));
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
            StringBuilder texto = new StringBuilder(resumen.length * 2);
            for (byte b : resumen) {
                texto.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return texto.toString();
        } catch (java.security.NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }

    /**
     * @param ipOrigen desde donde se pidio: lo exige el rastro de la lectura AJENA (D9); la lectura propia no deja
     *     rastro y puede ir sin ella
     */
    public record EntradaExtracto(
            UUID cuentaBilleteraId, LocalDate desde, LocalDate hasta, boolean tienePermisoDelegado, String ipOrigen) {

        public EntradaExtracto(UUID cuentaBilleteraId, LocalDate desde, LocalDate hasta, boolean tienePermisoDelegado) {
            this(cuentaBilleteraId, desde, hasta, tienePermisoDelegado, null);
        }
    }

    /**
     * @param emitido false cuando el extracto no cuadra: la emision se bloquea pero el
     *     descuadre queda registrado, que es lo que pide el criterio de aceptacion
     * @param motivoDelBloqueo la explicacion, o null si se emitio
     * @param diasSinCerrar si Contabilidad todavia no cerro algun dia del periodo: se emite igual y la pantalla lo dice
     */
    public record SalidaExtracto(
            UUID cuentaBilleteraId,
            Extracto extracto,
            Dinero saldoFinal,
            String hashArchivo,
            boolean emitido,
            String motivoDelBloqueo,
            boolean diasSinCerrar) {

        public int cantidadMovimientos() {
            return extracto.lineas().size();
        }
    }

    public record EntradaCertificado(
            UUID cuentaBilleteraId, LocalDate fechaCorte, String motivo, String urlDocumento) {}

    public record SalidaCertificado(UUID certificadoId, String folio, String hashDocumento, Dinero saldoCertificado) {}
}
