# Pagos a futuro (análisis, 2026-12-04)

> Estado: **ARCHIVADO (2026-12-04)** — el usuario lo dejó de lado por ahora. Análisis sin implementar.

## 1. El pedido

Poder cargar un pago que impacta más adelante: más tarde en este mes o en otro mes. La duda original
era si hay que "pre-crear la planilla del futuro" y si eso pisa o rompe el saldo inicial.

## 2. Qué pasa HOY si se carga un movimiento con fecha futura

No hay ningún bloqueo: el selector de fecha (`mostrarSelectorDeFecha`) acepta cualquier fecha y el
`PUT` del script escribe en la hoja de la fecha (`hojaDeFecha`), **creándola si no existe**
(`hojaDeMovimientos`). O sea, pre-crear la hoja ya pasa sola. Los problemas están en otro lado:

**a) Fecha futura dentro del mes actual.** Cuenta en el saldo **desde el momento en que se carga**:
`AhorroViewModel` filtra por `mes == mesSeleccionado` sin mirar el día. Si la idea es "se descuenta
el día 20", hoy no funciona así: se descuenta ya.

**b) Fecha en un mes futuro.** El movimiento no toca el saldo de hoy (bien), pero:

1. **Aperturas escritas antes de tiempo.** `calcularAperturasPorMes` (trigger diario
   `actualizarAperturas` y `recalcularAperturasPosteriores`) encadena *todos* los meses que tienen
   movimientos, así que le escribe apertura al mes futuro con el cierre **parcial** del mes actual.
   Cada gasto nuevo de este mes la deja vieja.
2. **Puede quedar congelada mal.** El trigger diario la corrige cada madrugada, pero si el trigger no
   está instalado (pendiente operativo) o falla, la apertura vieja se queda: cuando llega el mes,
   `BackgroundSyncWorker.materializarCorteDelMes` ve que "ya tiene apertura" y no la reescribe, y la
   app (`AccountingEngine.openingFor`) la usa tal cual sin mirar meses anteriores. Resultado: saldo
   del mes nuevo mal, en silencio. Es exactamente el riesgo que se intuía.
3. **El mes futuro aparece en el selector de meses** (`availableMonths`) con un saldo que todavía no
   significa nada.
4. **Métricas y "Inicio"** del mes futuro muestran ese gasto como si ya hubiera pasado.

## 3. Opciones

### A. Movimiento con fecha futura "real" (arreglar lo de arriba)

- Script y app: **nunca escribir apertura para un mes posterior al calendario actual**
  (`escribirAperturas`, `recalcularAperturasPosteriores`, worker). Cuando el mes llega, el trigger o
  el worker la escriben con el cierre real.
- Saldo: excluir lo que tenga `fecha > hoy` del saldo "actual" y mostrarlo aparte ("Programado:
  −$X"), dentro del mes actual también.
- UI: badge "Programado" en el historial; el mes futuro en el selector, marcado como proyección.

Pro: es "un movimiento más", sin entidad nueva. Contra: el saldo pasa a depender de la fecha del día
(no solo del mes), y eso toca el motor, Inicio, Métricas, el corte de mes y el mensaje del día. Si
el pago al final no se hace o cambia de monto, hay que acordarse de editarlo: si no, el saldo miente.

### B. Pago programado como proyección (mismo modelo que las cuotas) — **recomendada**

Es el mismo problema que ya resolvió el módulo de cuotas: un compromiso que **no toca el saldo**
hasta que se paga, y que al pagarse crea un `Movement` normal con la fecha de ese día.

- Entidad liviana `PagoProgramado` (fecha, monto, categoría, método, descripción, dueño o común), o
  reusar la hoja `Planes` con un tipo nuevo.
- Se ve en Inicio ("Próximos pagos") y en el mes futuro como proyección, sin filas en hojas futuras.
- El día que vence: notificación (ya existe `CuotasReminderWorker`) y un toque en "Pagar" crea el
  movimiento real, como `confirmarCuota`. Opcional: que se cargue solo en la fecha.
- Nada de esto escribe en meses futuros, así que **aperturas, corte de mes y motor no cambian**.

Pro: cero riesgo sobre el saldo inicial; reusa casi todo (motor de proyección, recordatorios, ids
determinísticos para no duplicar). Contra: el pago no "existe" hasta que se confirma (que es justo
lo correcto si todavía no pasó).

### C. Si el caso es una compra con tarjeta que se paga el mes que viene

Ya está resuelto: es un plan de cuotas de **1 cuota** con primera cuota el mes siguiente. Se paga
desde "Pagar la tarjeta" junto con las demás cuotas. Habría que verificar que el alta acepte
`cantidadCuotas = 1` y quizás rotularlo "1 pago" en la UI.

## 4. Pregunta abierta para el usuario

¿Cuál es el caso real? Ejemplos que cambian la respuesta:

- "Pago el alquiler/servicio el 10 y quiero verlo venir" → **B**.
- "Compré con tarjeta y se debita el mes que viene" → **C** (o B).
- "Ya sé que voy a gastar X el mes que viene y quiero que el saldo de ese mes lo refleje" → **A** o
  **B** con proyección en el saldo del mes futuro.
- ¿Recurrentes (todos los meses)? Con B es un campo más; con A habría que crear N filas futuras.

Sea cual sea, el arreglo de **A.1 (no escribir aperturas de meses futuros)** conviene hacerlo
igual: hoy alcanza con cargar por error una fecha del mes que viene para exponer el problema.
