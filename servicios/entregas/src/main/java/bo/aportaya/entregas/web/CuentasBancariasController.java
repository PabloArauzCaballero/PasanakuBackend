package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.ConsultarMiCuentaDeCobro;
import bo.aportaya.entregas.aplicacion.CuentaDestinoConfirmada;
import bo.aportaya.entregas.aplicacion.VerificacionDeCuentaDePrueba;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.dominio.puertos.TitularDeLaBilletera;
import bo.aportaya.entregas.web.generado.CuentasBancariasApi;
import bo.aportaya.entregas.web.generado.modelo.CuentaPorConfirmar;
import bo.aportaya.entregas.web.generado.modelo.DesignarCuentaPrincipal200Response;
import bo.aportaya.entregas.web.generado.modelo.Disponibilidad;
import bo.aportaya.entregas.web.generado.modelo.EntradaCuentaPrincipal;
import bo.aportaya.entregas.web.generado.modelo.EntradaRegistroCuenta;
import bo.aportaya.entregas.web.generado.modelo.EntradaVerificacionOperador;
import bo.aportaya.entregas.web.generado.modelo.LigaduraDeCuentaDestino;
import bo.aportaya.entregas.web.generado.modelo.MiCuentaDeCobro;
import bo.aportaya.entregas.web.generado.modelo.MiCuentaDeCobroCuenta;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeCuentasPorVerificar;
import bo.aportaya.entregas.web.generado.modelo.SalidaRegistroCuenta;
import bo.aportaya.entregas.web.generado.modelo.SalidaVerificacionCuenta;
import bo.aportaya.entregas.web.generado.modelo.SalidaVerificacionDePrueba;
import bo.aportaya.entregas.web.generado.modelo.SalidaVerificacionOperador;
import bo.aportaya.entregas.web.generado.modelo.VerificarCuentaDestinoRequest;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /cuentas-bancarias}.
 *
 * <p>El alta comprueba que la cuenta sea de quien la registra (AP-CU18-01, R-SEG-02).
 * El nombre y el documento del titular viven en {@code identidad}, asi que **se
 * preguntan**: este servicio no lee ese esquema (invariante 11) y no le sirve que se
 * los declare el mismo que registra la cuenta —seria compararlo consigo mismo y la
 * regla pasaria siempre—. La pregunta sale antes de abrir la transaccion (invariante 6),
 * y si {@code identidad} no contesta, la respuesta es no.
 */
@RestController
@Permiso("BILLETERA_OPERAR")
public class CuentasBancariasController implements CuentasBancariasApi {

    private final CU18RegistrarCuentaDestino cu18;
    private final CuentaDestinoConfirmada confirmadas;
    private final CU18VerificarPorOperador verificacionPorOperador;
    private final TitularDeLaBilletera titular;
    private final SesionDeLaPeticion sesion;
    private final ConsultarMiCuentaDeCobro miCuenta;
    private final VerificacionDeCuentaDePrueba verificacionDePrueba;
    private final CU18ListarCuentasPorVerificar porVerificar;

    public CuentasBancariasController(
            CU18RegistrarCuentaDestino cu18,
            CuentaDestinoConfirmada confirmadas,
            CU18VerificarPorOperador verificacionPorOperador,
            TitularDeLaBilletera titular,
            SesionDeLaPeticion sesion,
            ConsultarMiCuentaDeCobro miCuenta,
            VerificacionDeCuentaDePrueba verificacionDePrueba,
            CU18ListarCuentasPorVerificar porVerificar) {
        this.cu18 = cu18;
        this.confirmadas = confirmadas;
        this.verificacionPorOperador = verificacionPorOperador;
        this.titular = titular;
        this.sesion = sesion;
        this.miCuenta = miCuenta;
        this.verificacionDePrueba = verificacionDePrueba;
        this.porVerificar = porVerificar;
    }

    /**
     * CORR-A H2 · la cuenta de cobro de quien consulta, para el perfil. Solo el enmascarado (regla 90.1.8); «todavia no
     * tengo» es 200 con {@code cuenta} nula.
     */
    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<MiCuentaDeCobro> consultarMiCuentaDeCobro() {
        Traza.marcarCasoDeUso("CU-18", "mi-cuenta");
        var respuesta = new MiCuentaDeCobro();
        miCuenta.ver(ip(), sesion.actual()).ifPresent(x -> {
            var cuenta = new MiCuentaDeCobroCuenta();
            cuenta.setCuentaId(x.id());
            cuenta.setNumeroEnmascarado(x.numeroEnmascarado());
            cuenta.setEntidadFinanciera(x.entidadFinanciera());
            cuenta.setEstado(MiCuentaDeCobroCuenta.EstadoEnum.fromValue(x.estado()));
            cuenta.setMoneda(MiCuentaDeCobroCuenta.MonedaEnum.fromValue(x.moneda()));
            cuenta.setDisponibleDesde(x.bloqueadaHasta());
            respuesta.setCuenta(cuenta);
        });
        return ResponseEntity.ok(respuesta);
    }

    /**
     * CORR-A H2 · la validacion SIMULADA de una cuenta propia, solo en ambientes de prueba. Sin el doble la operacion no
     * existe y se ve igual que cualquier ruta inexistente (mismo patron que {@code RecargasDePruebaController}).
     */
    @Override
    @Permiso("BILLETERA_OPERAR")
    @SuppressWarnings({"unchecked", "rawtypes"})
    public ResponseEntity<SalidaVerificacionDePrueba> verificarCuentaDePrueba(UUID cuentaId) {
        if (!verificacionDePrueba.disponible()) {
            return (ResponseEntity) ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ErrorApi.de("AP-VAL-05", "Esa ruta no existe.", Traza.actual()));
        }
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());
        var salida = verificacionDePrueba.verificar(cuentaId, sesion.actual());
        var respuesta = new SalidaVerificacionDePrueba();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setNumeroEnmascarado(salida.numeroEnmascarado());
        respuesta.setEstado(SalidaVerificacionDePrueba.EstadoEnum.fromValue(salida.estado()));
        respuesta.setDisponibleDesde(salida.disponibleDesde());
        respuesta.setEsNueva(salida.esNueva());
        return ResponseEntity.ok(respuesta);
    }

    /** Desde donde se lee: va al rastro de lectura (regla 90.2.7), nunca al log. */
    private static String ip() {
        return ((org.springframework.web.context.request.ServletRequestAttributes)
                        org.springframework.web.context.request.RequestContextHolder.currentRequestAttributes())
                .getRequest()
                .getRemoteAddr();
    }

    /** Condicion 78 · la cola del operador. El motivo solo ayuda a la pantalla: al decidir, la regla se aplica de nuevo. */
    @Override
    @Permiso("VERIFICACION_RESOLVER")
    public ResponseEntity<PaginaDeCuentasPorVerificar> listarCuentasPorVerificar(
            Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-18", "por-verificar");
        // Un cursor a medias es entrada mal formada (400 AP-VAL-02), no una regla del caso de uso.
        if (despuesDeFecha != null && despuesDeId == null) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
        return ResponseEntity.ok(ColaDeCuentas.respuesta(
                porVerificar.pagina(limite, despuesDeFecha, despuesDeId, ip(), sesion.actual())));
    }

    /**
     * P-25 · un OPERADOR de backoffice decide la titularidad de una cuenta destino. El permiso lo exige la pagina; que la
     * sesion sea de operador, que no sea el titular, el segundo factor, la idempotencia y el enfriamiento, el caso de
     * uso (regla 95.6.1: la pantalla no es la barrera).
     */
    @Override
    @Permiso("VERIFICACION_RESOLVER")
    public ResponseEntity<SalidaVerificacionOperador> verificarCuentaPorOperador(
            UUID cuentaId, UUID idempotencyKey, EntradaVerificacionOperador cuerpo) {
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());
        var salida = verificacionPorOperador.decidir(
                cuentaId,
                new CU18VerificarPorOperador.Entrada(
                        cuerpo.getDecision() == null
                                ? null
                                : cuerpo.getDecision().getValue(),
                        cuerpo.getMotivo(),
                        cuerpo.getEvidenciaMfa()),
                idempotencyKey.toString(),
                sesion.actual());
        var respuesta = new SalidaVerificacionOperador();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setVerificacionId(salida.verificacionId());
        respuesta.setEstado(SalidaVerificacionOperador.EstadoEnum.fromValue(salida.estado()));
        respuesta.setDisponibleDesde(salida.disponibleDesde());
        respuesta.setEsNueva(salida.esNueva());
        return ResponseEntity.status(salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(respuesta);
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaRegistroCuenta> registrarCuentaDestino(EntradaRegistroCuenta cuerpo) {
        var ctx = sesion.actual();
        // B-33 (regla 90.2.1): el MDC termina en cada linea de log; solo identificadores, nunca la entidad ni el
        // numero.
        Traza.marcarCasoDeUso("CU-18", "registro");

        var salida = confirmadas.registrar(propia(cuerpo, ctx), Optional.ofNullable(cuerpo.getEvidenciaMfa()), ctx);

        var respuesta = new SalidaRegistroCuenta();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setNumeroEnmascarado(salida.numeroEnmascarado());
        respuesta.setEntidadFinanciera(salida.entidad());
        respuesta.setEstado(SalidaRegistroCuenta.EstadoEnum.fromValue(salida.estado()));
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /** AP-CU18-01 · R-SEG-02. Se pregunta ANTES de la transaccion: es una llamada de red (invariante 6). */
    private CU18RegistrarCuentaDestino.EntradaRegistro propia(EntradaRegistroCuenta cuerpo, ContextoSesion ctx) {
        if (!titular.esElMismo(ctx.usuarioId(), cuerpo.getTitularNombre(), cuerpo.getTitularDocumento())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 1), "El titular de la cuenta no coincide con quien la registra.");
        }
        return new CU18RegistrarCuentaDestino.EntradaRegistro(
                cuerpo.getTipoCuenta().getValue(),
                cuerpo.getEntidadFinanciera(),
                cuerpo.getNumeroCuenta(),
                cuerpo.getTitularNombre(),
                cuerpo.getTitularDocumento(),
                // Ya comprobados contra identidad: se pasan iguales para que el atomo del dominio siga siendo el unico
                // que decide.
                cuerpo.getTitularNombre(),
                cuerpo.getTitularDocumento(),
                cuerpo.getMoneda().getValue());
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<CuentaPorConfirmar> prepararCuentaDestino(EntradaRegistroCuenta cuerpo) {
        var ctx = sesion.actual();
        Traza.marcarCasoDeUso("CU-18", "preparar-registro");
        return ResponseEntity.ok(porConfirmar(confirmadas.prepararRegistro(propia(cuerpo, ctx), ctx)));
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<CuentaPorConfirmar> prepararCuentaPrincipal(UUID cuentaId) {
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());
        return ResponseEntity.ok(porConfirmar(confirmadas.prepararPrincipal(cuentaId, sesion.actual())));
    }

    private static CuentaPorConfirmar porConfirmar(CuentaDestinoConfirmada.PorConfirmar acto) {
        var ligadura = new LigaduraDeCuentaDestino();
        ligadura.setCuentaBilleteraId(acto.ligadura().usuarioId());
        ligadura.setInstrumentoDestinoId(acto.ligadura().destinoId());
        ligadura.setMonto(LigaduraDeCuenta.MONTO);
        ligadura.setMoneda(acto.ligadura().moneda());
        ligadura.setClaveIdempotencia(acto.ligadura().clave());
        var respuesta = new CuentaPorConfirmar();
        respuesta.setNumeroEnmascarado(acto.numeroEnmascarado());
        respuesta.setEntidadFinanciera(acto.entidad());
        respuesta.setHayQueConfirmar(acto.hayQueConfirmar());
        respuesta.setProposito(LigaduraDeCuenta.PROPOSITO);
        respuesta.setLigadura(ligadura);
        return respuesta;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaVerificacionCuenta> verificarCuentaDestino(
            UUID cuentaId, VerificarCuentaDestinoRequest cuerpo) {
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());

        var salida = cu18.verificar(cuentaId, cuerpo.getMetodo().getValue(), sesion.actual());

        var respuesta = new SalidaVerificacionCuenta();
        respuesta.setCuentaId(salida.cuentaId());
        respuesta.setEstado(salida.estado());
        respuesta.setDisponibleDesde(salida.disponibleDesde());
        respuesta.setEsNueva(salida.esNueva());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<Disponibilidad> consultarDisponibilidad(UUID cuentaId) {
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());

        var salida = cu18.disponibilidad(cuentaId, sesion.actual());

        var respuesta = new Disponibilidad();
        respuesta.setDisponible(salida.disponible());
        respuesta.setRestanteSegundos(Math.toIntExact(salida.restante().toSeconds()));
        respuesta.setMotivo(salida.motivo());
        return ResponseEntity.ok(respuesta);
    }

    /** El cuerpo es optativo tambien ACA: sin repetirlo, un cliente anterior, que no manda cuerpo, recibe 415 y no el motivo. */
    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<DesignarCuentaPrincipal200Response> designarCuentaPrincipal(
            UUID cuentaId, @RequestBody(required = false) EntradaCuentaPrincipal cuerpo) {
        Traza.marcarCasoDeUso("CU-18", cuentaId.toString());

        var evidencia = Optional.ofNullable(cuerpo).map(EntradaCuentaPrincipal::getEvidenciaMfa);
        boolean designada = confirmadas.designarPrincipal(cuentaId, evidencia, sesion.actual());

        var respuesta = new DesignarCuentaPrincipal200Response();
        respuesta.setDesignada(designada);
        return ResponseEntity.ok(respuesta);
    }
}
