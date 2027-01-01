# Gym Tracker para Android

Registra tus entrenamientos y consulta tu progreso sin conexión ni cuenta. Compatible con Android 9 y versiones posteriores.

| Elige tu rutina | Registra una serie | Consulta el historial | Revisa el progreso |
| :---: | :---: | :---: | :---: |
| <img src="docs/capturas/entrenar.png" width="240" alt="Rutina Torso A con ejercicios, series y repeticiones"> | <img src="docs/capturas/serie.png" width="240" alt="Elevaciones laterales con 8 kg y 12 repeticiones"> | <img src="docs/capturas/historial.png" width="240" alt="Historial con fechas semanales, mapa muscular y series equivalentes en dos columnas"> | <img src="docs/capturas/progreso.png" width="240" alt="Mapa muscular con tres series de deltoides laterales"> |

## Tu primera sesión

1. En **Entrenar**, toca el nombre de la rutina para elegir un plan o un entrenamiento libre. Pulsa **Empezar sesión**.
2. Abre un ejercicio, introduce el peso y las repeticiones y pulsa **Guardar serie**. Toca **kg** o **lb** para cambiar de unidad.
3. Pulsa **Finalizar** y confirma con **Guardar**. Solo se guardan los ejercicios que tengan series registradas.

En **Historial** puedes corregir sesiones y ver los músculos trabajados cada semana. El color se intensifica al acumular series equivalentes. En **Progreso** puedes comparar ejercicios y en **Peso** registrar tu peso corporal.

Para ajustar los [grupos musculares](docs/grupos-musculares.md), toca el nombre de la rutina y abre **Catálogo de ejercicios**. Cada grupo adicional puede recibir una serie completa o media serie. El cambio se aplica también al historial.

## Actualizaciones

En **Ajustes**, consulta la versión instalada o pulsa **Buscar actualizaciones**. Si hay una versión nueva en [GitHub Releases](https://github.com/lviloriabas/gimnasio-android/releases), toca **Descargar APK** y abre el archivo para instalarla.

## Copias de seguridad

En **Ajustes**, abre **Copias y archivos** para exportar o restaurar tus datos en JSON o SQLite. Guarda las copias en un lugar privado porque contienen datos sin cifrar.

## Desarrollo

Con JDK 21, Android SDK 36 y Build Tools 36.0.0, ejecuta las pruebas, lint y la compilación en PowerShell.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

[Diseño](docs/design.md) y [cálculos de progreso](docs/routine-progress.md).

Las [ilustraciones](docs/design.md#biblioteca-de-dibujos) incluyen adaptaciones de [Open Exercise Art](https://github.com/AlexMollard/Open-Exercise-Art) de Alex Mollard y cinco diseños propios, bajo [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
