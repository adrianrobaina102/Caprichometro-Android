# Caprichómetro para Android

Aplicación móvil nativa para compartir dudas de compra o planes con amigos o personas cercanas. Cada publicación (*capricho*) abre una votación en tiempo real de cinco minutos y muestra después el veredicto junto con la decisión final del autor.

## Autoría

Adrian Robaina y Daniel Luzardo

## Funcionalidades

- Registro e inicio de sesión con correo electrónico o Google y reserva única de `@username`.
- Publicación de caprichos en 7 categorías con foto opcional comprimida en WebP, precio orientativo y ubicación aproximada.
- Audiencia de **Amigos** (o selección específica) y **General** (descubrimiento cercano con carga progresiva).
- Votación en vivo durante 5 minutos con cambio de voto, porcentajes en tiempo real, comentarios, edición (con 0 votos), borrado y denuncia.
- Red de amistades, enlaces de invitación VIP, bloqueos mutuos, perfil con Recuerdos, estadísticas, modo bilingüe (ES/EN) y avisos locales.

## Capturas

| Inicio — General | Tu gente | Recuerdos del perfil |
| --- | --- | --- |
| <img src="https://raw.githubusercontent.com/DanielLuzardo/caprichometro_docs/main/captures/android/01_feed_general.jpg" alt="Feed General en Android" width="210"> | <img src="https://raw.githubusercontent.com/DanielLuzardo/caprichometro_docs/main/captures/android/02_friends.jpg" alt="Tu gente en Android" width="210"> | <img src="https://raw.githubusercontent.com/DanielLuzardo/caprichometro_docs/main/captures/android/03_profile_memories.jpg" alt="Recuerdos del perfil en Android" width="210"> |

## Tecnologías y arquitectura

- **Plataforma:** Android 8.0+ (`minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`).
- **Herramientas:** Android Studio, Kotlin `2.2.10`, Android Gradle Plugin `9.4.1`, Jetpack Compose BOM `2026.02.01` (Material 3) y Java 11.
- **Servicios y dependencias:** Firebase Authentication `22.3.1`, Cloud Firestore `27.1.0`, Credential Manager `1.6.0` / Google ID `1.1.1`, Coil Compose `2.6.0`, WorkManager y Jetpack Macrobenchmark `1.4.1` (versiones completas en [`gradle/libs.versions.toml`](gradle/libs.versions.toml)).
- **Arquitectura Hexagonal:** `domain/` contiene modelos, reglas y puertos sin dependencias externas; `application/usecase/` agrupa los casos de uso; `infrastructure/` implementa Firebase, ubicación, avisos locales, la factoría de dependencias y las pantallas Compose con sus ViewModels.

## Configuración, compilación y pruebas

### Requisitos

Android Studio actualizado con JDK 21 y SDK de Android 37, más un dispositivo físico o emulador con Android 8.0 o superior.

### Configuración local

1. Clona el repositorio junto con el submódulo de documentación compartida:
   ```sh
   git clone --recurse-submodules https://github.com/adrianrobaina102/Caprichometro-Android.git
   cd Caprichometro-Android
   ```
   *(Si ya lo habías clonado: `git submodule update --init --recursive`.)*

2. Configura un proyecto en Firebase para el paquete `com.example.caprichometro` con **Authentication** (Correo/Contraseña y Google) y **Cloud Firestore** (reglas en [`firestore.rules`](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/firebase/firestore.rules)).
3. Coloca tu `app/google-services.json` local (ignorado por Git) y, si activas Google Sign-In, añade en `local.properties`:
   ```properties
   WEB_CLIENT_ID=<tu_web_client_id>
   ```

### Compilar y probar

Abre el proyecto en Android Studio y ejecuta la configuración `app` en un dispositivo o emulador, o lanza desde terminal la misma batería que ejecuta **GitHub Actions** ([`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)):

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin :benchmark:compileBenchmarkKotlin
```

*(En Windows PowerShell usa `.\gradlew.bat`. La suite unitaria incluye **229 pruebas** JUnit 5.)*

## Documentación completa y licencias

Toda la documentación compartida con iOS (memoria final, contrato de Firestore, reglas, decisiones técnicas y roadmap de calidad) está centralizada en [`caprichometro_docs`](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/README.md) (incluido como submódulo en `shared-docs/`):

- [Memoria final del proyecto (PAMN)](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/memoria-pamn-inicial.md)
- [Contrato de datos de Firebase](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/architecture/firebase-data-contract.md) y [Reglas de Firestore](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/firebase/firestore.rules)
- [Servicios, librerías y licencias](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/architecture/services-and-libraries.md)
- [Roadmap de calidad, tests y SonarQube](https://github.com/DanielLuzardo/caprichometro_docs/blob/main/roadmaps/ROADMAP.md)

Las dependencias de terceros (AndroidX, Jetpack Compose, Kotlin, Firebase Android SDK, Coil y librerías de pruebas) se emplean bajo licencia Apache 2.0 / MIT según su distribución oficial.
