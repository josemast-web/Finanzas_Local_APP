# Design system
Revision 1.4 | 2026-11-04 | Status: Compose UI implemented locally; device
accessibility and layout acceptance remain open.
Applies to the Compose Material 3 UI in `:app`. Values marked CONFIRMED were approved
by the owner on 2026-10-28 (D13-D18 in docs/01); values marked PROPOSED may change.
Record any change here before changing code.

## 1. Design direction
Style: minimal, technical, calm. The app is a ledger, not a marketing surface.
Principles:
- Accuracy over decoration. A wrong or ambiguous number must look uncertain.
- Confirmed and unconfirmed money are never visually merged or summed together.
- Uncertainty, redaction and missing permissions are explicit states, not zeros.
- One primary action per screen. Destructive actions require a second step.
- Basic line and pie charts may summarize confirmed expenses. Numeric totals and
  category rows remain visible alongside them; Pending never enters a chart.

## 2. Brand and voice
Owner-selected brand (2026-12-30): Fin$Easy. The adaptive launcher icon pairs a white F
with an aqua check on navy. The same silhouette supports themed icons and notifications.
The home header and app lock use the brand. The application ID stays app.finanzas.
UI language: Spanish (Colombia) strings in `res/values/strings.xml` (CONFIRMED, D14).
Code, comments, logs and these documents stay in English.
Voice: short, neutral, factual. State what happened and what the user can do.
Never claim a capture, backup or restore succeeded without a verified result.

## 3. Color tokens (scheme CONFIRMED, D13; hex values PROPOSED)
Use a fixed app color scheme. Do not use Android dynamic color: semantic colors for
income, expense and Pending must stay stable across devices and wallpapers.
Contrast ratios were computed against the listed surface (WCAG 2.x formula).
The owner can choose system, light or dark in Personalización. Apply D16 across the lock screen, navigation and content. The default follows Android.

| Token | Light | Dark | Use |
|---|---|---|---|
| background | #F7F7F9 | #121316 | Screen background. |
| surface | #FFFFFF | #1C1D21 | Cards, sheets, dialogs. |
| onSurface (text) | #1B1B1F (17.2:1) | #E4E2E6 (13.1:1) | Primary text. |
| onSurfaceVariant (muted) | #5E5E66 (6.4:1) | #B9B8C0 (8.6:1) | Secondary text, labels. |
| outline (control border) | #85848C (3.7:1) | #77767F (3.8:1) | Input, chip and switch borders. At least 3:1 on surface and background. |
| outlineVariant (divider) | #C7C6CE | #46464F | Dividers only; never the sole edge of a control. |
| container (selected) | #D3E3F4 | #2C435B | Selected chips and rows, add button, active tab, badges. Must differ from background and surface. Text on it: onSurface 13.1:1 / 7.9:1, primary 5.2:1 / 5.9:1. |
| primary | #345D8A (6.8:1) | #A3C8F5 (9.7:1) | Primary actions, focus. |
| onPrimary | #FFFFFF | #0B2A4A | Text on primary. |
| income | #2E6B30 (6.4:1) | #8ED18F (9.4:1) | Income sign and icon. |
| expense | #B3261E (6.5:1) | #F2B8B5 (9.9:1) | Expense sign and icon. |
| pending / warning | #8A5300 (6.3:1) | #F0BE6E (9.9:1) | Pending badge, warnings. |
| heroStart | #E8F0F8 | #26384B | Subtle balance-card gradient into surface. |
| chart palette | #345D8A, #5B3F92, #0C7773, #B05A20, #67717C | #A3C8F5, #C9B5F8, #80D1C9, #F4B67A, #AAB8C5 | Category slices only; does not reuse income, expense or Pending status colors. |
| error | #B3261E | #F2B8B5 | Validation and failure text. |
| success | #2E6B30 | #8ED18F | Verified completion only. |

Rules:
- Every color carries a second signal: sign, icon or label (section 15).
- Transfers use primary blue plus a transfer icon; they are neither income nor expense.
- Do not hardcode hex values in composables. Read tokens from the app theme only.
- Map every Material container role to a token here. An unmapped role shows a baseline
  color; a role equal to the background hides the control or its selected state.

## 4. Typography
Font: system default (Roboto on most devices). Do not bundle or download fonts.
Use the Material 3 type scale; do not invent sizes.

| Role | M3 style | Use |
|---|---|---|
| Screen title | titleLarge | Top app bar. |
| Primary total | headlineMedium | Confirmed monthly total. |
| Section heading | titleMedium | Groups in lists and settings. |
| Row amount | titleMedium | Transaction row amount. |
| Body | bodyLarge / bodyMedium | Descriptions, detail fields. |
| Caption | bodySmall / labelSmall | Dates, sources, reason codes. |

All amounts use tabular figures (`fontFeatureSettings = "tnum"`) so columns align.
Text must reflow at system font scale up to 200%; never clip an amount.

## 5. Money and date display
- Amounts are formatted from the stored Long minor units by one shared formatter.
  Never convert to Float/Double for display.
- Format is fixed to es-CO conventions, independent of the device locale:
  `$ 1.234.567` (period grouping). Show `,50` minor digits only when nonzero (CONFIRMED, D15).
- The sign comes from movement type, not from the stored amount (always positive):
  expense `-$ 12.000`, income `+$ 12.000`, refund `+$ 12.000` with a refund label,
  confirmed transfer `$ 12.000` with a transfer icon and no sign.
- Pending candidate amounts are shown with the pending token and a "Sin confirmar"
  label. They never appear inside a confirmed total.
- Dates: `28 oct 2026, 16:56` in America/Bogota. If time basis is SOURCE_FALLBACK,
  show an "hora aproximada" caption. Never show device-zone time silently.

## 6. Spacing, shape and elevation
Base unit 4dp. Scale: 4 / 8 / 12 / 16 / 24 / 32 / 48. Screen side padding 16dp.
List rows: minimum 56dp height, 16dp horizontal padding.
Shapes: small 8dp (chips, inputs), medium 12dp (cards), large 16dp (sheets, dialogs).
Elevation: use M3 tonal surfaces; no custom drop shadows.

## 7. Buttons
- Primary (filled): one per screen; the main forward action.
- Secondary (outlined or text): cancel, back, optional actions.
- Danger (filled, error color): delete, purge, restore-replace. Always opens a
  confirmation dialog that names the consequence and the affected count.
- Disabled: visible but inert; a caption explains why when not obvious.
- Loading: the button shows a progress indicator and blocks double submission.
Minimum touch target 48x48dp.

## 8. Inputs
- Amount input: numeric keyboard; digits only; the same strict normalization rules
  as the parser (no rounding, no silent truncation, overflow rejected).
- Focus: primary outline. Error: error color plus a text message below the field.
- Placeholder text is never the only label; every field has a visible label.
- Required fields are marked in the label, not only by color.

## 9. Cards and rows
Transaction rows show the signed amount, merchant or description and the account
and date. Named expenses use a local brand mark or initials. Other rows retain
the type icon. The amount still has a spoken type and status. Selection uses a
checkbox. A Pending row adds a pending badge.

Brand marks come from the public site icons of [Aportes en Línea](https://www.aportesenlinea.com/),
[Gases del Caribe](https://gascaribe.com/), [Fiduciaria Bancolombia](https://fiduciaria.bancolombia.com/),
[D1](https://d1.com.co/), [Dollarcity](https://dollarcity.com/), [IMUSA](https://www.imusa.com.co/),
[Mercado Pago](https://www.mercadopago.com.co/), [Movistar](https://www.movistar.co/),
[Rappi](https://www.rappi.com.co/), [Bold](https://bold.co/), [Uber](https://www.uber.com/co/es/),
[Temu](https://www.temu.com/co/), [Tigo](https://www.tigo.com.co/),
[Air-e](https://www.air-e.com/) and [Triple A](https://www.aaa.com.co/).
The Dollarcity, Uber, Temu and Tigo site icons were obtained via the Google
favicon cache during development. Keep the merchant label visible. A processor
name does not establish the final seller's identity.
A list row shows category, time, account and any "Sin confirmar" or "Fuera de
informes" mark. Movimientos groups rows under day headings, so rows omit the date.
Resumen has two sections. "Hoy" holds the balance card with the eye control, the
spending limit, services, budgets, recurring payments and Nu. "Por mes" holds the
month selector, Pending, income and net expense pills, net and charts. Pending shows
money in and money out separately, labeled as not included; never add them together.
Expense figures outside the charts are net of refunds ("Gastos menos reembolsos").
A line chart shows daily gross confirmed expenses without future days; a pie chart
shows their category shares, including uncategorized expenses. When the month has
refunds, a note gives the difference. The pie legend is the only category list: a
parent opens its subcategories, "Otras" expands and any other row opens its movements. If arithmetic overflows, show a chart-unavailable state.
Pending rows use a subtle amber container, always with a text status and icon.
Swiping right confirms only eligible Pending rows with a resolved account and no
duplicate/transfer review; swiping left requests an explicit Ignore confirmation.
Manual movements have no ignore swipe. Detail buttons remain available.
Confirm, ignore and delete offer "Deshacer". Gesture help sits behind a button.
A checkbox and its label form one 48 dp control.

## 10. Navigation (aligned with the `ui/` packages in the design document)
Bottom navigation, four destinations:
1. Resumen (`ui/home`): confirmed monthly totals.
2. Movimientos (`ui/ledger`): list, detail, edit, manual entry FAB.
3. Pendientes (`ui/ledger`): review queue; badge shows the count.
4. Ajustes (`ui/settings`): accounts, sources, categories, capture diagnostics,
   export, backup/restore, app lock.
Categories are managed from Ajustes in the MVP. Back navigation follows the system.

## 11. States
Every screen defines these states (see docs/12_UX_FLOWS.md):

| State | Rule |
|---|---|
| Loading | Skeleton or progress indicator; no fake zeros. |
| Empty | Explain why it is empty and offer the next action (for example manual entry). |
| Error | Plain message, a reason code in diagnostics, and a retry or safe exit. |
| Pending | Pending token, badge and "Sin confirmar"; excluded from totals. |
| Redacted / unavailable | "Contenido no disponible" with the cause; never invented content. |
| Permission missing | Banner with the affected capture route; manual entry still available. |
| Success | Only after the operation is verified (for example restore validation passed). |
| Disabled | Explained when the reason is not obvious. |

## 12. Icons
Use Material icons from the default Compose icon set (Outlined style, 24dp).
If an icon is missing, add a local vector drawable. Do not add the extended icon
artifact or any icon font without an explicit dependency decision.

## 13. Privacy in the UI
- FLAG_SECURE on all windows by default (docs/03).
- The lock screen shows no amounts, names or counts.
- Do not show full identifiers anywhere; show only stored suffixes (for example `*1234`).
- Notifications posted by this app, if any, contain no amounts or merchants.

## 14. Screen sizes
Target phones in portrait first. Support landscape and large fonts without
clipping. Tablets and foldables are not MVP targets; layouts must not break there.

## 15. Accessibility
- Contrast: text tokens at least 4.5:1 against their surface (verified above).
- Do not rely on color alone: sign, icon and label accompany every semantic color.
- TalkBack: amounts read as words with type, for example "Gasto, doce mil pesos".
- Every icon-only control has a content description.
- Visible focus for keyboard and switch access; logical focus order.
- Respect font scale and system animation settings.

## 16. Monthly calendar and bills
Movimientos offers Lista and Calendario. The Monday-first grid uses a selected
day, movement counts and a separate service indicator. Each day has a spoken
date and status. Opening a day shows scheduled services separately from the
actual movements. A reminder is never a monetary estimate.
Resumen shows service dates in chronological order behind the eye control.
The lock screen and notification shade never show providers or amounts.

## 17. Nu breakdown
The total of a Nu account already includes all its deposits and pockets. Show a
per-account breakdown behind the Resumen eye, with a link to individual entries.
Show the next maturity separately. Never assume an unconfigured balance is
available to spend. Flag inconsistent allocations and keep their edit controls.
Use "Cajitas" in Spanish. Show the liquidity goal and hypothetical reinvestment
dates separately from the ledger. Never present projected contributions as received.

## Data foundation v5 classification controls
Stable category color keys map in order to the existing chart palette: blue,
purple, teal, orange, gray. Icon keys map to Outlined ShoppingCart, Home, Favorite,
Star and Build in material-icons-core. Pickers show a Spanish label and selected
state alongside color/icon; no dynamic colors or extended icon dependency.
Category legend rows are tappable for parent-to-child drill-down, with a return
button. Detail exposes report exclusion, tags and a split editor. Movements exposes
excluded/tag chips and bulk include/exclude/tag actions. Ajustes manages tags.

Budget progress uses the primary token below 80%, warning at 80% and expense at
100% or more. Each bar has a visible status label and the spent amount and limit.
The Resumen eye control also hides budgets and upcoming payments.

The email JSON preview keeps confirmed and Pending counts separate. A possible
cross-source duplicate uses an unchecked checkbox next to its amount and date.
The final import button includes the number of movements selected for booking.
