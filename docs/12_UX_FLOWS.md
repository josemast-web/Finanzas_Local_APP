# UX flows

## F25 - Preferences and spending warnings

Ajustes → Personalización provides system, light and dark palettes, initial
balance visibility, the initial movement view, the SMS import default, monthly
spending settings, service and payroll dates, times, optional amount estimates
and the Nu planning margin. Saving applies the validated set. Resetting defaults
edits a draft until saved. Manage category budgets, recurring items and tags
in Ajustes. Edit Nu goals and allocations on their original account screen.

The Resumen card follows the active cycle whenever figures are visible. Start
on day 1 by default and alert only after strictly crossing an enabled threshold.
The sound link opens Android settings for the spending channel.

## F23 - Destinations

Movimientos → Destinos shows approved sender SMS expenses over six months.
Expand a label to view the underlying movements, then open a row for review.
Suffixes and abbreviated names can coincide. Never infer a person from them.
Ajustes → Captura → Completar destinatarios fills missing labels by event alias.

## F24 - Permissions

Ajustes → Guía de permisos shows the four independent access states. Request
missing permissions on tap. If Android stops offering a prompt, open app
settings. Check listener connectivity separately under Captura. Show battery
exemption and HyperOS autostart as separate background settings.
Revision 1.5 | 2026-11-09 | Status: F01-F06 and F08-F13 have local code;
synthetic F04/F05/F08 phone smoke passed, full device acceptance remains open.
F07 candidate pairing has v6 local code; phone validation remains open.
Each flow lists steps and the expected loading, empty, success and failure behavior.
Visual rules are in docs/11_DESIGN_SYSTEM.md. Test IDs refer to docs/05.
Flows are listed in roadmap order. A flow is done only when its tests pass on the device.

## F01 - First launch and app lock (Phase 0/3)
1. User opens the app. No financial data exists yet.
2. App explains local-only storage, then requires at least one savings account or
   Nequi/Nu wallet and an explicit current balance (zero is valid). Bancolombia
   accounts require the account's last four digits for SMS matching; an optional
   debit-card suffix list links `Compraste` SMS to that account. More accounts can be added.
3. App requests the supported lock method (biometric or device credential).
4. After an account is saved, Continue opens Resumen. Earlier SMS expenses remain
   visible in Movimientos and reports without changing the entered current balance.
- Failure: no biometric enrolled -> offer device credential. No secure lock on the
  device -> explain the risk and allow continuing only after explicit acknowledgement (CONFIRMED, D17).
  Diagnostics then shows "Sin bloqueo seguro" and the warning repeats on each launch until a lock is set (PROPOSED).
- Empty: Resumen shows "Sin movimientos" plus buttons "Agregar movimiento" and "Configurar captura".
- Tests: UI-02, UI-03.

## F02 - Capture setup and permissions (Phase 0)
1. Ajustes > Captura shows each route (SMS, notifications) with its current state.
2. User selects a route; the app explains what is read and what is never stored.
3. App opens the system permission dialog or the notification-access settings screen.
4. On return, the app re-reads the actual permission/listener state.
- RECEIVE_SMS and READ_SMS are shown separately. Import is unavailable until
  READ_SMS is granted. A disconnected listener shows the last known disconnect
  time or says the time is unavailable, plus a rebind action. Captura links to the
  permission guide, the only place with Xiaomi autostart and battery settings.
- Success: route state "Activa, sin capturas probadas" until a real capture is observed.
  Do not show "Funcionando" before a device observation (docs/03 diagnostics).
- Denied: route state "Sin permiso"; a banner explains that manual entry still works.
- Revoked later: banner on Resumen and Pendientes; no crash and no false success.
- Restricted (installer allowlisting): explain the platform limit; no workaround.
- Tests: CAP-01, CAP-02, CAP-03.

## F03 - Source enrollment (Phase 0)
1. Ajustes > Fuentes lists enrolled SMS sender codes and app packages. First launch
   enrolls four sender codes observed on the owner's phone and exact Bancolombia,
   Nequi and Nu packages only when installed. The owner can remove them later.
2. User can add another source from an observed message or installed app list.
3. App stores the source key and a user label.
   The owner selects a bank template and format. An enrolled row can be edited in
   place to correct its label/template; route and package/sender key stay fixed.
   Nequi and Nu templates are offered only for notification packages, with CO format.
   Screenshot-matching outgoing events appear in Pendientes for account and transfer
   review; the app cannot infer the owned account from these two notifications.
4. "Buscar remitentes en la bandeja SMS" reads addresses and counts, shows only
   short/alphanumeric candidates and lets the owner enroll a sender before import.
- Empty: "Ninguna fuente registrada. Los mensajes quedaran en Pendientes."
- Unknown sender message: goes to Pendientes as UNKNOWN_SOURCE; totals unchanged.
- Tests: CAP-05.

## F04 - Account setup (Phase 2)
1. Ajustes > Cuentas > Agregar.
2. User enters label, type, optional last4, opening balance and date.
3. App validates the amount with the strict normalizer and saves.
- Error: invalid amount or date -> field error; nothing saved.
- Duplicate last4 across accounts: allowed, with a warning that matching will go to Pending.
- Tests: LED-01 (opening balance excluded from income/expense).

## F05 - Manual entry (Phase 2/3)
1. Resumen or Movimientos > add button beside the bottom bar.
2. User selects type (gasto, ingreso, transferencia, reembolso), account, amount,
   date/time, category and optional note.
3. User confirms; the record is CONFIRMED with no evidence message.
- Loading: save button shows progress; double tap does not create two records.
- Error: overflow, zero or invalid amount -> field error; nothing saved.
- Success: returns to the list with the new row visible and totals updated.
- Tests: UI-01, PAR-03, LED-02.

## F06 - Review a Pending item (Phase 3)
1. Pendientes lists candidates grouped by reason: unknown source, parse failure,
   unresolved account, possible duplicate, income awaiting confirmation, possible
   transfer, redacted content, imported history awaiting review.
2. User opens an item: sanitized evidence (if stored), derived values and the reason.
3. Actions: Confirmar, Editar y confirmar, Ignorar. Ignore asks for confirmation.
   An unpaired transfer cannot use direct Confirmar. Editar y confirmar requires the
   owner to classify it as a payment/income or select a distinct owned COP account
   to create a manual counter-leg. Both transfer legs are saved atomically.
4. After the action the item leaves the queue and the badge count updates.
- Eligible Pending movements can also be confirmed by a right swipe. Unresolved
  accounts, duplicate candidates and transfer classification still open in detail.
  A left swipe asks for confirmation before ignoring a captured movement or SMS.
- Confirm, ignore and delete show "Deshacer". Ajustes, Ignorados restores later.
- The badge counts movements and proposed transfers, not unrecognized messages.
- "Ignorar todos" states how many messages it affects.
- Empty: "Nada pendiente."
- Metadata-only item: shows source, time and reason only; the user may create a manual
  entry from it. The original body is never shown because it was never stored.
- Reprocessing after a parser update must not resurrect ignored items.
- Tests: DED-01..05, REP-01, REP-02, UI-01.

## F07 - Confirm an own transfer (Phase 5)
The manual counter-leg path from F06 remains available. V6 also searches captured
pairs on new captures or via "Buscar transferencias" in Pendientes.
1. Mutually unique candidates appear under "Transferencias propuestas".
2. Each card links both details and shows accounts, amounts and time difference.
3. "Sí, es una transferencia" converts both legs atomically; "No son la misma operación" retains a
   permanent pair rejection. An individual proposed leg cannot confirm separately.
- Multiple candidates: no proposal; candidates remain Pending/NEEDS_CLASSIFICATION.
- Fee/refund: never part of the pair. Existing income/expense booking remains until
  explicit pair confirmation. Busy operations disable repeated taps.
- Tests: TRF-01/02, TRP-01..05; phone validation remains open.

## F08 - Monthly summary (Phase 3)
1. Resumen shows the selected month: confirmed income, expense and net.
2. A separate line shows the Pending count with money in and out apart, labeled
   "no incluido".
3. Tapping a chart category opens its subcategories or the filtered list.
4. "Hoy" comes first: the sum of active account balance estimates, spending limit,
   services, budgets and Nu. The month selector affects only "Por mes". The eye
   button hides all figures on Resumen for this UI session. A line chart shows daily gross confirmed expenses and a pie chart
   shows their category distribution, excluding Pending and refunds.
5. Banner "captura detenida" (last connection time, opens Captura) when notification
   access is granted and a notification source is enrolled but no listener is bound in
   this process. It waits 10 seconds for the normal bind and the automatic reconnection.
6. Banner for backup when none is recorded or the last one is 30 or more days old;
   it opens Respaldo. Both banners are informational and cannot be dismissed.
- Loading: skeleton; no zero totals while loading.
- Overflow: controlled error state with a diagnostics code (LED-02).
- Tests: UI-01, LED-01, LED-02, CAP-03, BAK-06.

## F09 - Plaintext export (CSV) (Phase 4)
1. Ajustes > Exportar > select range.
2. App warns that the file is unencrypted and leaves app control.
3. User picks a destination through the system picker (SAF).
4. App writes the file and reports rows written.
- Error: provider unavailable or write failure -> error with retry; no partial success claim.
- Tests: SEC-05.

## F10 - Encrypted backup (Phase 4)
1. Ajustes > Respaldo > Crear respaldo.
2. User enters and confirms the passphrase (length rule from docs/04).
3. App creates a consistent snapshot, encrypts it and writes through SAF.
4. App records the last successful backup time in diagnostics.
- Loading: progress with no cancel after the write begins (PROPOSED).
- Error: write or provider failure -> no "last backup" update.
- Tests: BAK-01.

## F11 - Restore (Phase 4)
1. Ajustes > Respaldo > Restaurar. App requires authentication.
2. User picks the file and enters the passphrase.
3. App decrypts and validates fully, then shows a summary: counts, date range and
   the warning that current data will be replaced.
4. User confirms with the danger button; the app replaces the database atomically.
5. App shows the result only after post-restore validation passes.
- Wrong passphrase or tampered file: controlled error; live ledger unchanged.
- Backup from a newer schema version: rejected with an explicit message.
- Interruption: on next launch the app reports the rollback or recovery state.
- After restore: historical reimport is off by default (docs/02).
- Tests: BAK-02..05, MIG-01.

## F12 - Capture diagnostics (Phase 3)
1. Ajustes > Diagnostico shows the fields listed in docs/03 "Local diagnostics".
2. Each field shows "never" or "not tested" instead of an empty or zero value.
3. User can copy a diagnostics summary containing only approved codes and counts.
- Tests: SEC-04, UI-03.

## F14 - Import historical SMS (owner-requested addition)
1. In Captura, grant READ_SMS and enroll the sender in Fuentes.
2. Tap "Vista previa de SMS antiguos". The app counts enrolled inbox SMS in the
   selected one-, three- or six-month window and shows count, range and cutoff.
3. Confirm explicitly. Text is read in memory and processed through the live SMS
   sanitizer/parser and fingerprint path. Valid `Transferiste`/`Pagaste` SMS with a
   resolved account and no similar movement become confirmed expenses immediately,
   with a note to assign a category. They appear in Movimientos, not Pendientes.
4. Recognized `recibiste` SMS with amount appears as INCOME in Pendientes until the
   owner confirms it, individually or in bulk. The international deposit notice
   lacks an amount and remains a Pending evidence item; its manual form opens as
   income. Possible duplicates and unresolved accounts stay Pending. Normalized Pagaste/Compraste
   merchant is stored separately; sender name and support phone are not retained.
- Empty: count 0, import action disabled.
- Failure: permission, provider, stale preview or more than 3,000 eligible SMS shows
  a code; no success claim. A partially processed provider failure can be retried
  safely within the same installation, subject to native metadata matching.
- Limits: no RCS, deleted SMS, Android notification history or guaranteed
  cross-install fingerprint match.
- Tests: HIST-01..04, DED-01/02, BAK-05.

## F13 - Background timeout and relock (Phase 3)
1. App goes to background. After five minutes, content is hidden.
2. On return, authentication is required before any data is shown.
3. Recents thumbnail shows no data (FLAG_SECURE).
- Tests: UI-02.

## Flow-to-roadmap summary
| Phase | Flows |
|---|---|
| 0 | F01 (minimal), F02, F03 |
| 2 | F04, F05 |
| 3 | F01 (lock), F06, F08, F12, F13 |
| 4 | F09, F10, F11 |
| 5 | F07 |

## F15 - Data foundation v5
- Movement forms edit merchant and tags; detail toggles report exclusion and edits split lines.
  Invalid sums disable saving and show the exact-total requirement. Empty lines clear splits.
- Movement chips filter by account, type, status, tag and excluded rows, for one
  month or all. Search ignores accents, case and separators. Bulk actions include/exclude or add/remove
  a tag while preserving other assignments. Detail always retains the balance movement.
- Categories pick fixed color/icon and one parent. Archiving a parent with children asks
  explicitly to archive those children; cancel permits reassigning them first.
- Capture > Completar destinatarios reports only the number filled, or the existing
  permission/provider/limit error. It never runs ingestion or creates movements.
- Ajustes > Etiquetas creates/renames/archives labels; duplicates cannot be saved.

## F16 - User rules (v6)
Ajustes > Reglas lists rules in priority order, with enable, edit, delete (second
step) and move-up/down actions. Add/edit offers ALL/ANY, literal conditions and
classification actions. Amounts are typed in pesos. Invalid/empty conditions or actions disable saving.
The movement detail shortcut and the offer after bulk category assignment prefill
the merchant and category. A missing merchant needs completing before save.
"Vista previa en movimientos anteriores" lists affected movements and count;
"Aplicar" commits only that unchanged preview. Empty lists disable apply, busy
operations disable repeated submissions, stale/failed changes show a retry message.
Tests: RUL-01..06.

F07 v6 update: Pendientes offers "Buscar transferencias" even when empty and shows
"Transferencias propuestas" above the regular queue. Each proposal links both
movement details, shows account/date/amount and time difference, and offers
"Sí, es una transferencia" / "No son la misma operación". Search also runs for each new capture.
Ambiguity produces no pair and leaves candidates for classification. Confirmation
is atomic; rejection is retained across restart/restore. Phone touch/accessibility
acceptance remains required. Tests: TRP-01..05.

## F17 - Export an unrecognized SMS fixture (D30)
1. Captura > unrecognized SMS review > "Exportar como ejemplo" on one item.
2. A preview shows only the export mask, an editable body and the exact JSON draft.
   It warns that names/references can remain and that the file is not encrypted.
3. Remove personal references and mark "Revisé el contenido". Every edit remasks
   digits/emails/links and clears the checkbox. Blank/unsafe input disables proceeding.
4. "Elegir destino" opens SAF for application/json. Only approved masked text is
   written; "Ejemplo guardado" appears after the stream closes successfully.
- Expected fields, ID and amount format require manual completion before corpus use.
- Busy/picker state blocks duplicate exports. Cancellation writes nothing and makes
  no success claim. A missing stream, denied provider, write/close failure or lost
  in-memory approval shows a retry message. A partial masked document may remain.
- Empty review list offers no item export. Nothing is logged or stored in Room or
  saved UI state. Phone SAF, cancellation, recreation and accessibility remain open.
- Tests: FIX-01/02, SEC-05.

## Control and planning v7

- In Ajustes → Conciliar extracto, select a ledger account, then a UTF-8 CSV in
  the system picker. Check the detected delimiter and choose the column and format
  settings. A saved mapping preselects the settings for the account. Optionally
  enter statement bounds to include dates with no statement rows.
- The review shows Coinciden, Faltan en la app and Faltan en el extracto, with
  Importes distintos and ambiguous cases separately. Missing app rows start
  unselected. To book movements, select rows and explicitly confirm the total
  count. Saving zero selected rows records the reconciliation only. On a stale
  comparison, re-review the updated lists. A repeated file and provider failure
  have distinct messages.
- Ajustes → Presupuestos lets the user set, edit or deactivate each limit.
  Resumen shows current-month spending and the remaining daily allowance.
  Spending status uses a label and the normal, warning or expense theme token.
- Ajustes → Pagos recurrentes lists suggested and active series. The user can
  activate a suggestion or confirm a durable dismissal. Resumen displays active
  estimates due from today through 30 days ahead. Its eye control hides the
  planning figures along with other summary figures.

## F18 - Import email JSON

Ajustes → Importar JSON opens the system file picker. Preview shows the new
confirmed and Pending counts, repeated Message-IDs, excluded notices and
invalid rows. Possible cross-source duplicates are unchecked; selecting one
includes it as a Pending review item. An explicit import commits the new items
and any checked cases. A ledger change refreshes the preview and requires
confirmation. Canceling the picker returns to the import screen. A successful
import reports committed counts.

## F19 - Payroll reminder

1. By default, on day 30 at 16:00 America/Bogota (last day of a shorter month) a high-importance
   notification says "Registra tu pago de nómina". It shows no amount, account or bank.
   Tapping it opens the app behind the normal lock.
2. From that day Resumen shows a notice at the top until the owner answers, for at most
   10 more days. "Registrar nómina" opens a new movement with type Ingreso; saving it closes
   the notice. "Ya lo registré" closes it without creating anything.
3. The notice points to Pendientes, where a captured payroll SMS waits, to avoid a duplicate.
- The app never creates or confirms payroll income by itself.
- Android 13+: notification permission is asked once after unlock. If denied, only the
  Resumen notice remains.
- The alarm is inexact and may arrive late. A phone that was off on day 30 notifies when
  the app process next starts within the window.
- Tests: NOM-01..03.

## F20 - Service reminders

The next dates for water (5), Wi-Fi (19) and electricity (25) are visible in
Resumen when figures are visible. By default, from 10:00 Bogotá on the due day, each has
one private, inexact notification per month. A disabled channel or permission
shows a warning. Reopening can recover missed notifications through the third
day after the due date. Each current-month row supports “Ya pagué” with a
confirmation, including early payment. This closes the reminder only. Old
months in the calendar are schedule dates, not a historical payment record.
Tests: BILL-01..03.

## F21 - Movement calendar

Movimientos keeps Lista for filters, search and bulk actions. Calendario
uses the unfiltered month, confirmed totals, one tile per day with brand or category,
separate service and CDT markers. A day shows its confirmed total and the original
rows, and opens their detail. Hoy
returns to the current Bogotá date. Empty days and months remain selectable.
A separate card estimates what is left to pay this month or the next and opens to its
list. Past and later months do not show it.
Tests: CAL-01..03, PLN-01.

## F22 - Nu

Open a Nu account from Resumen or Ajustes → Cuentas → Ver CDT y Cajitas.
Enter the principal and maturity of each CDT and the name and balance of
each Cajita. Edit, renew manually or remove with confirmation. Maturity
alone does not change an allocation. Reconcile the real deposit and interest
in Nu before editing. The optional goal panel shows hypothetical future
contributions and example terms by date. Adjust its amount and dates or
remove the goal independently. Check Nu's actual terms before reinvesting.
There is no automatic transfer, renewal, bank access or interest booking.
Tests: NU-01..03, MIG-04.

## F26 - Undo, ignored items and unsaved forms (0.0.12)

1. After confirming, ignoring or deleting, a message offers "Deshacer" for a few seconds.
2. Ajustes, Ignorados lists ignored movements and messages; each can be restored.
   Deleted movements are recoverable only with "Deshacer".
3. Leaving a changed form by back or a tab asks "¿Descartar cambios?". Locking and
   rotation keep the draft in process memory; it is never written to disk.
- Failure: the row changed after the action -> nothing is overwritten; the app says so.
- Tests: UND-01..03, UI-08.
