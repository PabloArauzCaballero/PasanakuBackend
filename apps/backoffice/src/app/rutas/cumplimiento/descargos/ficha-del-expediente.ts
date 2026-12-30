import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { montoComoSeVe } from '../../operacion/comun/como-se-ve'
import { referenciasDelDescargo, type VistaDeExpediente } from './dominio/descargos'
import { textosDescargos } from './textos'

const T = textosDescargos.detalle
const nombre = (mapa: Readonly<Record<string, string>>, codigo: string) => mapa[codigo] ?? codigo
const dia = (iso: string | null | undefined) => (iso ? formatearFecha(iso) : null)

/**
 * P-12 · lo que Cumplimiento lee antes de resolver (regla 91.4): el expediente, el argumento del participante y la
 * evidencia POR REFERENCIA (tipo, descripción, hash; el archivo no viaja). Presentacional: no sabe de HTTP. No trae a la
 * persona imputada: el contrato no la expone.
 */
@Component({
  selector: 'ap-ficha-del-expediente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, RouterLink, SeccionClaveValor],
  styleUrl: './descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-expediente">
      <h2 id="t-expediente">{{ t.expediente }}</h2>
      <ap-seccion-clave-valor [titulo]="expediente().codigoExpediente" [items]="datos()" />
      @if (expediente().reemplazaA; as anterior) {
        <p><a [routerLink]="['/cumplimiento/descargos', anterior]">{{ t.reemplazaA }}</a></p>
      }
    </section>
    @if (expediente().descargo; as d) {
      <section class="tarjeta" aria-labelledby="t-argumento">
        <h2 id="t-argumento">{{ t.argumento }}</h2>
        <p><ap-chip-estado [tono]="d.estado === 'ACEPTADO' ? 'ok' : d.estado === 'RECHAZADO' ? 'error' : 'aviso'">{{ estado(d.estado) }}</ap-chip-estado></p>
        <p class="texto">{{ d.argumento }}</p>
        <h3>{{ t.evidenciaDelDescargo }}</h3>
        @if (referencias().length === 0) {
          <p class="aviso">{{ t.sinEvidencia }}</p>
        } @else {
          <ul class="referencias">
            @for (r of referencias(); track $index) { <li class="mono">{{ r }}</li> }
          </ul>
        }
      </section>
    }
    <section class="tarjeta" aria-labelledby="t-evidencia">
      <h2 id="t-evidencia">{{ t.evidenciaDelExpediente }}</h2>
      @if (expediente().evidencias.length === 0) {
        <p class="aviso">{{ t.sinEvidencia }}</p>
      } @else {
        <ul class="referencias">
          @for (e of expediente().evidencias; track e.evidenciaId) {
            <li>
              {{ t.referencia(tipoDeEvidencia(e.tipo), e.descripcion) }}
              @if (e.hashArchivo) { <span class="mono"> · {{ e.hashArchivo }}</span> }
            </li>
          }
        </ul>
      }
    </section>
  `,
})
export class FichaDelExpediente {
  readonly expediente = input.required<VistaDeExpediente>()
  protected readonly t = T
  protected readonly estado = (codigo: string) => nombre(textosDescargos.estadosDelDescargo, codigo)
  protected readonly tipoDeEvidencia = (codigo: string) => nombre(textosDescargos.tiposDeEvidencia, codigo)
  protected readonly referencias = computed(() => referenciasDelDescargo(this.expediente().descargo?.evidenciasJson ?? '[]'))
  protected readonly datos = computed<ClaveValor[]>(() => {
    const e = this.expediente()
    const c = T.campos
    return [
      { etiqueta: c.tipo, valor: nombre(textosDescargos.tipos, e.tipo) },
      { etiqueta: c.severidad, valor: nombre(textosDescargos.severidades, e.severidad) },
      { etiqueta: c.estado, valor: nombre(textosDescargos.estadosDelExpediente, e.estado) },
      { etiqueta: c.monto, valor: montoComoSeVe(e.montoInvolucrado) },
      { etiqueta: c.diasMora, valor: e.diasMoraAlDetectar },
      { etiqueta: c.reincidencia, valor: e.numeroReincidencia },
      { etiqueta: c.notificado, valor: dia(e.notificadoEn) },
      { etiqueta: c.plazo, valor: dia(e.fechaLimiteSubsanacion) },
      { etiqueta: c.presentado, valor: dia(e.descargo?.presentadoEn) },
      { etiqueta: c.resuelto, valor: dia(e.descargo?.resueltoEn) },
      { etiqueta: c.resolucion, valor: e.descargo?.resolucion ?? null, texto: true },
    ]
  })
}
