# LirouReminder para Android

APK nativo de lembretes locais de medicação. O aplicativo não possui conta, login, onboarding, telas promocionais ou serviço de rede. Os dados necessários para os lembretes ficam somente no aparelho.

## Configuração técnica

- Java 17, views nativas e `android.app.Activity`; sem AndroidX ou bibliotecas de interface externas.
- `minSdk 26`, `compileSdk 36` e `targetSdk 36`.
- Android Gradle Plugin 8.10.0 e Gradle 8.11.1.
- Namespace e application ID `com.liroureminder`.
- Versão inicial `versionCode 1` e `versionName 0.1.0`.
- Modo claro e escuro definidos por `values` e `values-night`, acompanhando a configuração do sistema.
- Sem permissão `INTERNET`, com `android:allowBackup="false"`, `dataExtractionRules` e `fullBackupContent` bloqueando cópia externa dos dados locais de medicação.

## Funcionalidades implementadas

- Cadastro e edição rápida de medicação com nome, dose/quantidade decimal e unidade (`comprimido`, `cápsula`, `ml`, `gotas`).
- Frequência configurável:
  - **Intervalo em horas** (ex.: a cada 8 h), ancorado na data e hora da primeira dose;
  - **Horários fixos diários** (ex.: `08:00, 14:00, 20:00`) a partir da data de início;
  - **Dias específicos da semana** (Dom a Sáb) combinados com horários fixos.
- Duração opcional em dias (vazio = uso contínuo) e opção de pausar/retomar ou excluir com confirmação.
- Tela principal com **Rotina de hoje** (horários previstos do dia em ordem cronológica e estado de cada dose) e lista de medicações com próxima dose (incluindo adiamentos ativos).
- **Histórico** de confirmações e adiamentos persistido localmente no SQLite (schema v3 com chaves estrangeiras e migrações v1 -> v2 -> v3).
- Notificações locais no canal `medication_reminders` com som original `res/raw/lirou_chime.wav` (PCM mono), padrão próprio de vibração e botões de ação **Tomei** e **Adiar 10 min**.
- Ações idempotentes serializadas em executor único, com controle de revisão de agenda e preservação de adiamentos após reinicialização, mudança de relógio ou fuso horário.
- Abstração `ReminderArea` com `MedicationReminderArea` já estruturada para futuras áreas independentes (com ícone, canal, cor e som próprios).

## Permissões e limitações dos alarmes

No Android 13 ou superior, a permissão `POST_NOTIFICATIONS` é solicitada em tempo de execução. Se ela for negada, se as notificações do aplicativo forem desativadas ou se o canal `medication_reminders` for bloqueado, o aplicativo exibe um aviso específico com atalho direto para as configurações.

Em Android 12 ou superior, o aplicativo verifica `canScheduleExactAlarms()`:

- Com autorização, usa `setExactAndAllowWhileIdle`.
- Sem autorização, usa `setAndAllowWhileIdle` e exibe aviso com atalho para liberar alarmes exatos.
- Ao receber `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`, `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` ou ao retornar à tela principal, os alarmes e adiamentos pendentes são reconciliados.

## Build e assinatura

Para rodar testes unitários, lint e gerar APK e AAB de debug e release:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-android.ps1 -Configuration all
```

Os artefatos assinados (`LirouReminder.apk`, `LirouReminder.aab` e `SHA256SUMS.txt`) são copiados para `dist/`.
