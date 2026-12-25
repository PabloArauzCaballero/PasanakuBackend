package bo.aportaya.nucleofinanciero.web;

import java.time.OffsetDateTime;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CerrarClaveDeRetiro;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarRetirosEnviados;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CierreDeClave;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU148ConsultarBilleteraDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149CuentaDelNegocioDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.CU149RetirarSaldoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarRetirosEnviados;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.web.ErroresDeSocios;
import bo.aportaya.nucleofinanciero.socios.web.RespuestasDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.BilleterasDeSocioApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.BilleteraDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaCuentaBancariaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRetiroDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaVerificacionDeCuentaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRetirosEnviados;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RetiroDeSocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 (CU-148 y CU-149, lote L2): las rutas de {@link BilleterasDeSocioApi}. Controlador aparte (prefijo
 * propio en {@code modelo.PREFIJOS}) para que la Ola 2 no comparta archivos con la Ola 1 (regla 70.4.9).
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y
 * la sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote
 * resuelve ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
@RestController
public class BilleterasDeSocioController implements BilleterasDeSocioApi {

    /** Los dias del filtro son dias de Bolivia: «hoy» del portal no es «hoy» en UTC. */
    private static final ZoneId BOLIVIA = ZoneId.of("America/La_Paz");

    private final SesionDeLaPeticion sesion;
    // ObjectProvider y no el bean: la sabana de seguridad (SeguridadWebTest, fuera del lote L2) arma el contexto con
    // TODOS los controladores y dobla a mano solo los casos de uso que conoce. Resolverlos al atender deja que la
    // guardia
    // responda 401/403 sin que el contexto dependa de ellos; en produccion son los mismos singletons.
    private final ObjectProvider<CU148ConsultarBilleteraDeSocio> billetera;
    private final ObjectProvider<CU149CuentaDelNegocioDeSocio> cuentaDelNegocio;
    private final ObjectProvider<CU149RetirarSaldoDelSocio> retiros;
    private final ObjectProvider<BanderaDeRetirosDeSocio> bandera;
    private final ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.EmitirQrDeNegocio> qr;
    private final ObjectProvider<ConsultarRetirosEnviados> enviados;
    private final ObjectProvider<CerrarClaveDeRetiro> cierres;

    public BilleterasDeSocioController(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU148ConsultarBilleteraDeSocio> billetera,
            ObjectProvider<CU149CuentaDelNegocioDeSocio> cuentaDelNegocio,
            ObjectProvider<CU149RetirarSaldoDelSocio> retiros,
            ObjectProvider<BanderaDeRetirosDeSocio> bandera,
            ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.EmitirQrDeNegocio> qr,
            ObjectProvider<ConsultarRetirosEnviados> enviados,
            ObjectProvider<CerrarClaveDeRetiro> cierres) {
        this.cierres = cierres;
        this.enviados = enviados;
        this.sesion = sesion;
        this.billetera = billetera;
        this.cuentaDelNegocio = cuentaDelNegocio;
        this.retiros = retiros;
        this.bandera = bandera;
        this.qr = qr;
    }

    /** El lado del pedido por el permiso que la guardia ya valido: el operador y el servicio no pasan por publicidad. */
    private QuienOpera quien() {
        var permisos = sesion.permisos();
        if (permisos.contains("PUBLICIDAD_ANUNCIANTES")) {
            return QuienOpera.OPERADOR;
        }
        if (permisos.contains("SERVICIO_PUBLICIDAD")) {
            return QuienOpera.SERVICIO;
        }
        return QuienOpera.PORTAL;
    }

    /** El token de quien pide, para que publicidad decida si esa persona ve la razon social y el NIT. Nunca se loguea. */
    private static String tokenDeQuienPide() {
        String cabecera = ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getHeader(org.springframework.http.HttpHeaders.AUTHORIZATION);
        return cabecera != null && cabecera.regionMatches(true, 0, "Bearer ", 0, 7) ? cabecera.substring(7) : "";
    }

    /** 2.2.0 · el QR para cobrar en el local, a nombre del negocio. */
    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaQrEmitido> emitirQrDeSocio(
            UUID socioId, bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaQrDeSocio cuerpo) {
        return QrDeLaBilletera.emitido(qr.getObject()
                .emitir(
                        socioId,
                        cuerpo.getModalidad().getValue(),
                        MapeoDeBilletera.dineroOpcional(cuerpo.getMonto()),
                        Optional.ofNullable(cuerpo.getConcepto()),
                        sesion.actual()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<BilleteraDeSocio> consultarBilleteraDeSocio(UUID socioId) {
        return ResponseEntity.ok(
                RespuestasDeSocio.billetera(billetera.getObject().consultar(socioId, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "SERVICIO_PUBLICIDAD"})
    public ResponseEntity<CuentaBancariaDeSocio> consultarCuentaBancariaDeSocio(UUID socioId) {
        return ResponseEntity.ok(
                RespuestasDeSocio.cuenta(cuentaDelNegocio.getObject().consultar(socioId, quien(), sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeMovimientosDeSocio> listarMovimientosDeSocio(
            UUID socioId, LocalDate desde, LocalDate hasta, Integer limite, String cursor) {
        var pagina = billetera
                .getObject()
                .movimientos(
                        socioId,
                        Optional.ofNullable(desde)
                                .map(d -> d.atStartOfDay(BOLIVIA).toOffsetDateTime()),
                        Optional.ofNullable(hasta)
                                .map(d -> d.plusDays(1).atStartOfDay(BOLIVIA).toOffsetDateTime()),
                        limite == null ? 50 : limite,
                        Optional.ofNullable(cursor),
                        sesion.actual());
        return ResponseEntity.ok(RespuestasDeSocio.movimientos(pagina, bo.aportaya.plataforma.dominio.Moneda.BOB));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeRetirosDeSocio> listarRetirosDeSocio(UUID socioId, Integer limite, String cursor) {
        var pagina = retiros.getObject()
                .listar(socioId, limite == null ? 20 : limite, Optional.ofNullable(cursor), sesion.actual());
        return ResponseEntity.ok(RespuestasDeSocio.retiros(pagina));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<CierreDeClave> cerrarClaveDeRetiroDeSocio(UUID socioId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-149", "cierre-de-clave");
        return ResponseEntity.ok(RutasDeRetirosPropios.cierre(
                cierres.getObject().cerrar(socioId, idempotencyKey.toString(), sesion.actual())));
    }

    @Override
    @Permiso("CUMPLIMIENTO_CASOS_DECIDIR")
    public ResponseEntity<PaginaDeRetirosEnviados> consultarRetirosEnviadosDesde(
            UUID socioId, OffsetDateTime desde, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-149", "enviados");
        return ResponseEntity.ok(RespuestasDeSocio.enviados(enviados.getObject()
                .desde(socioId, desde, limite == null ? 50 : limite, Optional.ofNullable(cursor), sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<CuentaBancariaDeSocio> registrarCuentaBancariaDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaCuentaBancariaDeSocio entradaCuentaBancariaDeSocio) {
        var e = entradaCuentaBancariaDeSocio;
        var cuenta = cuentaDelNegocio
                .getObject()
                .registrar(
                        socioId,
                        new CU149CuentaDelNegocioDeSocio.EntradaCuenta(
                                e.getEntidadFinanciera(),
                                e.getNumeroCuenta(),
                                e.getTitularNombre(),
                                e.getTitularDocumento(),
                                e.getEvidenciaMfa()),
                        idempotencyKey.toString(),
                        quien(),
                        tokenDeQuienPide(),
                        sesion.actual());
        return ResponseEntity.ok(RespuestasDeSocio.cuenta(cuenta));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<RetiroDeSocio> solicitarRetiroDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaRetiroDeSocio entradaRetiroDeSocio) {
        // D4: apagada, 409 AP-CU149-01 antes de llamar a nadie (el caso de uso lo vuelve a exigir: defensa en capas).
        bandera.getObject().exigir();
        var monto = MapeoDeBilletera.dinero(entradaRetiroDeSocio.getMonto());
        if (monto.monto().signum() <= 0) {
            throw new ErroresDeSocios.MontoNoPositivo();
        }
        var solicitado = retiros.getObject()
                .solicitar(
                        socioId,
                        monto,
                        entradaRetiroDeSocio.getEvidenciaMfa(),
                        idempotencyKey.toString(),
                        Boolean.TRUE.equals(entradaRetiroDeSocio.getEsOtro()),
                        sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(RespuestasDeSocio.retiro(solicitado, solicitado.solicitadoEn()));
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<CuentaBancariaDeSocio> verificarCuentaBancariaDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaVerificacionDeCuentaDeSocio entradaVerificacionDeCuentaDeSocio) {
        boolean verificar = entradaVerificacionDeCuentaDeSocio.getDecision()
                == EntradaVerificacionDeCuentaDeSocio.DecisionEnum.VERIFICAR;
        return ResponseEntity.ok(RespuestasDeSocio.cuenta(cuentaDelNegocio
                .getObject()
                .verificar(socioId, verificar, idempotencyKey.toString(), sesion.actual())));
    }
}
