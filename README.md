# Gym Tracker para Android

Registra tus entrenamientos y consulta tu progreso sin conexión ni cuenta. Compatible con Android 9 y versiones posteriores.

| Elige tu rutina | Registra una serie | Consulta el historial | Revisa el progreso |
| :---: | :---: | :---: | :---: |
| <img src="docs/capturas/entrenar.png" width="240" alt="Rutina Torso A con ejercicios, series y repeticiones"> | <img src="docs/capturas/serie.png" width="240" alt="Elevaciones laterales con 9 kg, 13 repeticiones y el botón para ajustar la hora"> | <img src="docs/capturas/historial.png" width="240" alt="Historial con el intervalo de fechas alineado a la izquierda, mapa muscular y series equivalentes en dos columnas"> | <img src="docs/capturas/progreso.png" width="240" alt="Gráfica de series con los meses de diciembre y enero entre las flechas de navegación"> |

## Tu primera sesión

1. En **Entrenar**, toca el nombre de la rutina para elegir un plan o un entrenamiento libre. Pulsa **Empezar sesión**.
2. Abre un ejercicio, introduce el peso y las repeticiones y pulsa **Guardar serie**. Toca **kg** o **lb** para cambiar de unidad. Al completar las series de un ejercicio, pasa al final de la lista, en el orden en que lo terminaste. Toca [**Completados**](docs/capturas/sesion.png) para ver solo los pendientes o volver a mostrar todos los ejercicios.
3. Pulsa **Finalizar** y confirma con **Guardar**. Solo se guardan los ejercicios que tengan series registradas.

En **Historial** puedes repetir o corregir sesiones. En **Progreso**, la gráfica de **Rutina** muestra las series de un mes agrupadas por semana. Usa las flechas para cambiar de mes o toca una barra para ver las series directas e indirectas por músculo.

En **Progreso** se muestran hasta cinco consejos, uno por ejercicio. Toca un consejo para ver el motivo. **Ver series** muestra las [repeticiones de cada serie por fecha](docs/capturas/consejo.png). **Ver ejercicio** abre la gráfica y el [historial del ejercicio](docs/capturas/ejercicio.png).

En **Peso** puedes registrar tu peso corporal. La [gráfica de peso](docs/capturas/peso.png) compara tu promedio al inicio y al final del período elegido. La lista muestra los 30 pesajes más recientes. Si hay más, pulsa [**Ver pesajes anteriores**](docs/capturas/pesajes.png) para desplegar el resto.

Para ajustar los [grupos musculares](docs/grupos-musculares.md), toca el nombre de la rutina y abre **Catálogo de ejercicios**. Cada grupo adicional puede recibir una serie completa o media serie. El cambio se aplica también al historial.

En [**Ajustes**](docs/capturas/ajustes.png) puedes cambiar el descanso, el tema, el idioma y los formatos. Si eliges **Auto**, la unidad de peso y el separador decimal siguen el idioma de la app.

## Si olvidas guardar una serie

En **Ajustes**, abre [**Recordatorios de series**](docs/capturas/recordatorios.png). Por defecto recibirás avisos a los 2 y 5 minutos de abrir la serie o de terminar el descanso activo. Permite las notificaciones para ver la serie con la pantalla bloqueada. Si el peso y las repeticiones están completos, puedes guardarla desde el aviso. Android puede retrasar los avisos si no permites alarmas exactas.

- **Si terminaste antes**, toca el icono de reloj junto al cronómetro para [elegir cuánto tiempo pasó](docs/capturas/hora.png) o escribir la hora. El descanso se cuenta desde la hora elegida.
- **Si la serie lleva abierta más de lo habitual**, la app te pregunta al guardarla. Puede sugerir una hora si tiene al menos tres registros comparables. Solo la usa si la aceptas y la marca con ≈ en el historial.
- **Si cambias de ejercicio**, el [aviso de serie pendiente](docs/capturas/pendiente.png) te permite guardarla, descartarla o continuar sin guardarla. En este último caso, queda pendiente para retomarla antes de finalizar.
- **Si ya guardaste el entrenamiento**, abre la sesión en **Historial**, pulsa el lápiz y toca la hora de la serie en [Editar sesión](docs/capturas/editar-sesion.png). También puedes tocar **Duración** para ajustar el final de la última serie. Pulsa **Guardar cambios**.

## Actualizaciones

Gym Tracker busca actualizaciones al abrirse y al volver del segundo plano. También puedes pulsar **Buscar actualizaciones** en **Ajustes**. Si hay una versión nueva en [GitHub Releases](https://github.com/lviloriabas/gimnasio-android/releases), toca **Descargar APK**. Al terminar, Android te pedirá que confirmes la instalación. Si cambiaste de app, vuelve a Gym Tracker para continuar. La primera vez, Android puede pedirte que autorices a Gym Tracker para instalar aplicaciones.

## Copias de seguridad

En **Ajustes**, abre **Copias y archivos** para exportar o restaurar tus datos en JSON o SQLite. Guarda las copias en un lugar privado porque contienen datos sin cifrar.

## Desarrollo

Con JDK 21, Android SDK 36 y Build Tools 36.0.0, ejecuta las pruebas, lint y la compilación en PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

[Diseño](docs/design.md) y [guía de progresión, objetivos y récords](docs/routine-progress.md).

Las [ilustraciones](docs/design.md#biblioteca-de-dibujos) incluyen adaptaciones de [Open Exercise Art](https://github.com/AlexMollard/Open-Exercise-Art) de Alex Mollard y cinco diseños propios, bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
