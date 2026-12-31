# Progreso y consejos locales en Gym Tracker 0.5.1

## De dónde salen las cifras

El informe usa el historial visible del teléfono. Incluye sesiones finalizadas, ejercicios propios y correcciones pendientes. Descarta los borradores. Guarda la prescripción por sesión en el registro local y recupera del plan capturado en BA la fecha, el ejercicio, la rutina, el día y los objetivos de series. Se conserva el contrato de escritura de Sheets. Las copias anteriores se leen sin migración obligatoria.

La rutina seleccionada para entrenar va primero. El resto se ordena por uso reciente. Un título antiguo solo identifica un día si la coincidencia es única. Si faltan las metas históricas, se puede comparar el trabajo observado pero se evita sugerir aumentos de carga. Las sesiones sin rutina identificada permanecen disponibles en Historial, Ejercicio y Semana.

Las barras cuentan las series marcadas como trabajo. Se muestran primero los intervalos recientes y hasta seis semanas por página, con la misma escala en todo el período. Las fechas se calculan hasta el final de la última semana con registros del filtro o hasta hoy si sigue en curso. El intervalo de un mes termina ese día y comienza el día siguiente a la misma fecha del mes anterior, ajustada al fin de mes cuando haga falta. La primera barra excluye los días anteriores al corte y se identifica como semana parcial. La opción de una semana muestra la última semana de entrenamiento.

El inicio de la semana se guarda en Ajustes. Por defecto es lunes. Si se cambia a domingo, se reorganizan las sesiones, las rachas semanales y los calendarios. Se mantienen las fechas originales y las medias móviles de siete días de peso corporal.

Cero significa que faltan series de trabajo identificadas en esa semana. En los registros antiguos, la vista general de Semana y las gráficas individuales siguen incluyendo las series sin etiqueta que no se marcaron como calentamiento. Por eso sus totales pueden diferir.

El desglose muscular usa el catálogo actual. Una contribución de 1 cuenta como directa y una fracción se suma como aporte parcial. Los valores son aproximaciones y se pueden solapar. El total físico de la rutina cuenta cada serie una sola vez.

## Qué compara el teléfono

Para cada día se contrastan las dos últimas sesiones del mismo plan. Se exige una única fila por ejercicio, igual meta conocida o ambas desconocidas, las mismas posiciones de trabajo en orden y las mismas cargas. Se excluyen calentamientos, datos incompletos y tipos desconocidos de la comparación. La variación es la diferencia de repeticiones totales. Un cambio de carga queda sin diferencia de repeticiones comparable. El informe por ejercicio permite analizarlo por separado. Las curvas de peso corporal y ejercicio se espacian por días transcurridos hasta el último dato válido. Los registros del mismo día comparten posición horizontal y pueden recorrerse de uno en uno. El selector de período afecta a la gráfica y a sus extremos. El récord sigue consultando todo el historial.

El azul identifica mediciones. El verde y el rojo indican cambios de rendimiento en sentidos opuestos, con dirección invertida para la asistencia. El peso corporal permanece neutral. El ámbar señala datos que conviene revisar o semanas incompletas. Los textos y signos conservan el significado de cada cifra.

Los consejos usan el rango, incremento y límite actuales. Se exige que las series coincidan con la programación actual, cargas uniformes, fechas distintas y un máximo de 28 días desde la última sesión y entre las dos observaciones. El aumento exige además objetivos históricos conocidos y alcanzar el máximo del rango en todas las series de ambas sesiones. La asistencia disminuye al progresar. Se muestra como máximo un consejo por selección. Una sesión sin cambios o un descenso aislado quedan sin consejo. Se prioriza una subida confirmada o una dificultad repetida en el mismo rango. Una sugerencia de añadir una repetición requiere una meta conocida y una mejora en todas las series de al menos dos repeticiones en total. No se cambia la rutina, el teclado ni la hoja de cálculo desde los consejos.

## Evidencia y límites

Revisión del 31 de diciembre de 2026. Los enlaces de PubMed se abren solo a petición del usuario. El análisis no llama a servicios remotos. La síntesis y los criterios se actualizan con versiones de la aplicación.

- La [posición del ACSM de 2026](https://pubmed.ncbi.nlm.nih.gov/41843416/) respalda el entrenamiento progresivo y la individualización. Las series anotadas por sí solas no miden el aumento de masa muscular.
- El [ensayo de Plotkin y colaboradores](https://pubmed.ncbi.nlm.nih.gov/36199287/) evaluó progresar en repeticiones o en carga durante ocho semanas de entrenamiento de tren inferior. Ambas opciones fueron viables en ese contexto.
- El [metaanálisis de Pelland y colaboradores](https://pubmed.ncbi.nlm.nih.gov/41343037/) estudió volumen semanal y trabajo directo e indirecto. La [revisión sobre volumen por sesión](https://pubmed.ncbi.nlm.nih.gov/43155272/) advierte que los coeficientes no son mediciones individuales.

La ventana de 28 días, las dos confirmaciones, el salto del equipo y el límite de un consejo son decisiones prácticas. La app no conoce la técnica, el esfuerzo percibido, las lesiones ni el descanso real. Evita diagnosticar fatiga o inferir estancamiento a partir de dos sesiones.

## Coste y comprobaciones

Se agrupa una vez el historial en segundo plano al entrar en la vista o cambiar sus datos. El filtro reutiliza las sesiones agrupadas. La selección de un intervalo semanal abre su desglose. Los filtros de fechas de las curvas reutilizan los datos ya cargados. Se aprovecha el almacenamiento local existente y el índice SQLite por ejercicio, sin otra tabla de series ni servicio en segundo plano.

Las pruebas de RoutineProgressTest e HistorySetTest cubren planes ambiguos, fechas, metas originales, ejercicios asistidos, límites, semanas vacías, cargas ausentes, series sin tipo, correcciones, copias antiguas y aportes musculares.
