import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { vacios } from '../dominio/cu102-altas'
import { crearPropuestaDeCuenta, textosDeCuentas, type TipoDeCuenta } from '../dominio/cu102-cuentas'
import { crearFormulario } from './formulario'

/** CU-102 · Proponer la cuenta bancaria de un proveedor. No vale hasta que otra persona la confirme. */
@Component({
  selector: 'ap-nueva-cuenta-de-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <ap-dialogo [titulo]="'Cuenta bancaria de ' + nombre()" textoDeConfirmar="Proponer la cuenta" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="sucio()" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>{{ t.explicacion }}</p>
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <div class="campos">
        <ap-campo etiqueta="Banco o entidad" [(valor)]="entidad" [error]="f.errores()['entidad']" />
        <ap-lista-de-opciones etiqueta="Tipo de cuenta" [opciones]="TIPOS" [(valor)]="tipo" textoVacio="Elegí uno" [error]="f.errores()['tipo']" />
        <ap-campo etiqueta="Número de cuenta" [(valor)]="numero" [error]="f.errores()['numero']" ayuda="Solo los números. Después de enviarla vas a ver únicamente los últimos cuatro." />
        <ap-area-de-texto etiqueta="Motivo" [(valor)]="motivo" [error]="f.errores()['motivo']" [maximo]="300" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); margin-top: var(--s3); }`,
})
export class NuevaCuentaDeProveedor {
  protected readonly t = textosDeCuentas
  protected readonly TIPOS = Object.entries(this.t.tipos).map(([valor, texto]) => ({ valor, texto }))
  readonly terceroId = input.required<string>()
  readonly nombre = input.required<string>()
  /** Solo tras el 2xx del servidor. */
  readonly propuesta = output<void>()
  readonly cerrado = output<void>()
  protected readonly entidad = signal('')
  protected readonly tipo = signal('')
  protected readonly numero = signal('')
  protected readonly motivo = signal('')
  protected readonly sucio = computed(() => [this.entidad(), this.tipo(), this.numero(), this.motivo()].some((v) => v.trim() !== ''))
  /** Se escribe como figura en el banco: los espacios y guiones no son parte del número. */
  private readonly digitos = computed(() => this.numero().replace(/[\s-]/g, ''))
  private readonly proponer = crearPropuestaDeCuenta()
  protected readonly f = crearFormulario(() => ({
    ...vacios({ tipo: this.tipo(), motivo: this.motivo() }, { tipo: 'Elegí el tipo de cuenta.', motivo: 'Escribí por qué se carga o se cambia.' }),
    ...(this.entidad().trim().length < 2 || this.entidad().trim().length > 60 ? { entidad: 'Escribí el nombre del banco, en hasta 60 letras.' } : {}),
    ...(!/^\d{6,20}$/.test(this.digitos()) ? { numero: 'El número de cuenta lleva entre 6 y 20 números.' } : {}),
  }))

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrado.emit()
  }

  protected enviar(): void {
    this.f.enviar(
      () => this.proponer(this.terceroId(), { entidadFinanciera: this.entidad().trim(), tipoCuenta: this.tipo() as TipoDeCuenta, numeroCuenta: this.digitos(), moneda: 'BOB', motivo: this.motivo().trim() }),
      () => this.propuesta.emit(),
    )
  }
}
