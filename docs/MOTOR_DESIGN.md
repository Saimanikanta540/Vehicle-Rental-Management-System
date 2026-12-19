# MOTOR design reference

Phase 6.3.3 approved on 18 December 2026. This is an implementation guide for [F1–F9](REQUIREMENTS.md) and the [React architecture](ARCHITECTURE.md#react-application). Readiness describes API coverage, not delivered UI.

## Evidence and preservation

Native Google Stitch MCP exposed 18 tools. Read-only get_project, list_screens, get_screen, list_design_systems and download_file established the inventory for MOTOR Vehicle Rental Platform, project `7296544925182092137`. All 59 unique screen IDs matched the 60 canvas instances after excluding the design system. Every HTML reference was accessible. The 29 desktop pairs matched in dimensions and compared text after theme-toggle normalization. The standalone marketplace has one version.

Individual screenshot resources were unavailable through MCP. Codex did not independently locate or inspect the original ZIP exports. Preserve those originals separately when located. Keep generated HTML, duplicate assets and embedded base64 out of Git. HTML exposed JPEG data for the editorial SUV hero, XUV700, Safari, Innova Hycross, Creta, Seltos and Grand Vitara. Verify redistribution rights before shipping local copies. Use a neutral fallback for unmatched vehicles. Verify final rendered equivalence in both themes against rendered references, including cropping, contrast, keyboard focus and responsive layouts.

The backend comparison used static source analysis only. See [closure and approval gates](IMPLEMENTATION_PLAN.md#phase-633-closure-and-next-approval).

## Visual baseline

MOTOR - Design System, manifest v1, contains Alert, Badge, Button, Card, Input Field, Modal, Table, Tabs and Typography. Use Manrope headings (48/56 px display, 32/38 mobile) and Inter body (16/24 or 14/20 px), tabular INR figures, 12 columns up to 1280 px, 24 px gutters, 8 px spacing with 4 px increments, 1 px borders and 6–8 px radii.

| Token | Light | Dark |
|---|---|---|
| Canvas | #F8F9FA | #101113 |
| Surface / elevated | #FFFFFF / #FFFFFF | #191B1F / #23262B |
| Text / secondary | #141518 / #62666D | #F5F5F5 / #A1A1AA |
| Border | #DFE2E6 | #303238 |
| Primary | #2347D9 | #7395FF |
| Success / warning / error | #15803D / #B45309 / #BA1A1A | #4ADE80 / #FBBF24 / #F87171 |

## React components

Phase 6.3.4.2 uses [tokens.css](../vehicle-rental-ui/src/styles/tokens.css) for both 24-color palettes, Tailwind v4 semantic utilities, 4 px spacing units, elevation, 4/6/8 px radii, motion and 12 typography classes with mobile display overrides. Use semantic headings independently of visual classes. ThemeProvider initializes from a valid `motor-theme` preference or the system preference and applies the document theme before React paints. Native controls follow CSS color-scheme. Blocked storage falls back to in-memory switching.

Local Latin variable WOFF2 files come from Fontsource CDN ([Inter](https://cdn.jsdelivr.net/fontsource/fonts/inter:vf@latest/latin-wght-normal.woff2), [Manrope](https://cdn.jsdelivr.net/fontsource/fonts/manrope:vf@latest/latin-wght-normal.woff2)). Preserve both Google Fonts SIL Open Font License notices in [assets/fonts](../vehicle-rental-ui/src/assets/fonts). Arial and generic sans-serif cover fallbacks.

The [shared UI](../vehicle-rental-ui/src/components/ui) includes primary, secondary, tertiary, destructive and icon buttons with disabled and busy states, numeric and dot badges, text statuses, four alert tones, plain and raised cards, labeled input states, native standard and confirmation dialogs, scrollable tables and controlled underline or segmented tabs. Use tabs for panels only. ThemeToggle, LoadingSpinner, Skeleton and EmptyState support the [temporary showcase](../README.md#react-frontend).

Information uses the primary tint. Hover follows Stitch's 90% opacity for primary actions. Pressed opacity is locally set to 85% for dark tertiary text contrast. The structural border is only 1.30:1 light and 1.35:1 dark against the surface. Inputs use secondary text color for stronger boundaries. Disabled buttons use full-strength text on the border fill for readability. Lucide replaces reference glyphs.

## Layout references

6.3.4.5 rechecked the native MOTOR system and both HTML variants of C01, C02, C04, C05, C10, A01, A02, A07, S01, S04 and S05 using the IDs below. Below 26rem, workspace account controls show a Lucide user icon with the account name retained for assistive technology. See [verification evidence](TESTING_STRATEGY.md#phase-6345-foundation-verification) for measured geometry and limits.

Phase 6.3.4.3 used native Stitch HTML in both themes for C01–C05, C09, C10, C13, C14, A01, A02, A04–A07 and S01–S06. See the exact IDs below.

- Public and authenticated headers use a sticky 64 px row, 1 px divider, Manrope 18 px wordmark and 1280 px container. The footer repeats the appropriate destinations. Customer navigation switches to a drawer below 768 px. Notifications and profile narrow to 896 and 768 px. Public Vehicles previews Sign In because live fleet access is protected.
- Authentication uses equal desktop columns, an optional visual and a 448 px content limit. Below 1024 px only the focused panel remains. The preview leaves the editorial panel unillustrated pending approved assets.
- Both workspaces use a 256 px desktop sidebar, 64 px top bar, 28 px page titles, 1280 px content limit and 16/24/32 px padding. Below 1024 px the brand and drawer trigger share the top bar. The native drawer replaces inline mobile navigation. Account and theme controls reuse 40 px targets where the reference uses 36 px. Active workspace destinations use the primary tint. Lucide replaces Material glyphs.
- Customer Lookup replaces Users and the account directory shortcut. Staff has Overview, Upcoming Pickups, Active Rentals and Vehicle Availability only. No invented identities, notification counts or live data. The 48 px selector is preview-only.

## Screen inventory

Append each exact ID as text to `projects/7296544925182092137/screens/`. C, A and S denote CUSTOMER, ADMIN and STAFF. Customer resources require ownership. Routes are proposed. API keys below refer to the operation index, with ? for optional enrichment.

R = ready (4), A = adaptation required (14), P = partially supported (8), B = blocked as designed (1), X = reference only (3). Replace prototype preview controls with real loading, empty, success and recoverable error states. Use actual IDs and server values.

| Screen | Light or single | Dark | React route | Access | API keys | Fit | Adaptation or rule |
|---|---|---|---|---|---|---|---|
|C01 MOTOR Landing|node_17412604243537045821|node_8788209028879322143|`/`|Public|V only after login|P|Editorial landing. Carry dates through login without promising live stock.|
|C02 Vehicle Listing|node_12375515994916836625|node_13579683945503952401|`/vehicles`|C|V|A|Use supported filters and paging. Pair dates for availability.|
|C03 Vehicle Details|node_8668157537551864903|node_9331993837147188083|`/vehicles/:vehicleId`|C|D Q|A|Check dated availability. A quote does not lock inventory.|
|C04 Login|node_14026328405867858667|node_10225593334654534752|`/login`|Public|L|A|Enforce password limits, generic failure, throttling and role redirect.|
|C05 Register|node_16336146231329407891|node_6602306497400153207|`/register`|Public|R|A|Customer only. Confirm password locally and handle PENDING provisioning.|
|C06 Booking Review|node_7381821018877218831|node_1797711804514532200|`/booking/:vehicleId`|C|D Q B|R|Review server price before creating hold. Requote after price change and reselect on overlap.|
|C07 Booking Payment|node_16513578073851329671|node_11126872414894881715|`/payment/:bookingId`|C|I Pay P|A|Countdown from expiresAt. Reconcile unknown outcomes. Rebook after decline.|
|C08 Booking Confirmation|node_14832227753892148119|node_12150128899499634131|`/booking-confirmation/:bookingId`|C|I P|R|Show pending confirmation until Booking returns CONFIRMED.|
|C09 My Bookings|node_9340177589412980801|node_8225902781646704521|`/my-bookings`|C|H D?|A|Use actual status filters, pagination and eligible resume links.|
|C10 Booking Details|node_10252547606725416622|node_9340177589412979122|`/my-bookings/:bookingId`|C|I D P Cancel|A|Show actual timestamps only. Omit creation date and staff details.|
|C11 Invoice|node_5114104780952150752|node_4203690908357610859|`/my-bookings/:bookingId/invoice`|C|Invoice I D? U?|P|Print receipt with refund status. Omit billing email, taxes and balance assumptions.|
|C12 Customer Feedback|node_5093345734826768266|node_7185187454473110061|`/my-bookings/:bookingId/feedback`|C|I Feedback|R|One private rating per returned rental. Reload existing feedback on duplicate.|
|C13 Notifications|node_1813745823453594829|node_507947836271655843|`/notifications`|C/A/S|N Read|A|Own inbox, unread filter and individual reads. No bulk read or external delivery.|
|C14 My Profile|node_5457132768281044840|node_2325940883991588057|`/profile`|C|U Edit|P|Name and phone only. Handle 202 Retry-After and stale version.|
|A01 Admin Overview|node_17017271555856468333|node_14855888216530818348|`/admin`|A|Summary Schedule|A|Show effective counts and pickup-ordered rows, without invented trends or creation order.|
|A02 Admin Vehicles|node_4959063669385989300|node_17014575487772208647|`/admin/vehicles`|A|V D Status Retire|A|One status at a time. Confirm irreversible retirement with current ETag.|
|A03 Admin Vehicle Form|node_16037354379492371948|node_16791347966591231303|`/admin/vehicles/new or /admin/vehicles/:vehicleId/edit`|A|D Add Update|A|Positive daily rate, free-text type, no upload or retirement field.|
|A04 Admin Bookings|node_7095661749441782789|node_10389537946324195431|`/admin/bookings`|A|Schedule I H|P|Use supported filters, exact booking ID or known customer history. No global text search.|
|A05 Admin Booking Details|node_7170289602373426125|node_5545295711673220319|`/admin/bookings/:bookingId`|A|I D U P Cancel Pickup Return|P|Omit email and feedback. Require cancellation reason and eligible transitions.|
|A06 Admin Users|node_17262492003479070454|node_861837879663229828|`/admin/users`|A|U Edit|B|Directory blocked. Approved replacement is known-ID customer profile lookup and editing only.|
|A07 Admin Reports|node_4959063669385987947|node_13973420044242457463|`/admin/reports`|A|Summary|R|All six counts including zeros. Accessible table and CSS bars only.|
|S01 Staff Overview|node_4600587677258754950|node_5008401842265984722|`/staff`|S|Schedule V|A|Use filtered totals. Operational availability alone cannot promise dispatch.|
|S02 Upcoming Pickups|node_3925150093605122415|node_5392006191399643072|`/staff/pickups`|S|Schedule I D?|P|CONFIRMED from today. Show customer IDs and omit unsupported search.|
|S03 Active Rentals|node_13204595198627969923|node_8812715825891744071|`/staff/rentals`|S|Schedule I D?|P|PICKED_UP only. No global search or customer names.|
|S04 Pickup Details|node_14803004578296340624|node_296190518790703388|`/staff/pickups/:bookingId`|S|I D Pickup|P|Verify scheduled date and payment reference. No customer phone or payment API.|
|S05 Return Details|node_7886602384367575957|node_12696461126895153254|`/staff/rentals/:bookingId/return`|S|I D Return|A|Show server pickup time and operator ID. Omit customer contact and operator name.|
|S06 Staff Vehicle Availability|node_16972658433119578347|node_3499755767548201169|`/staff/vehicles`|S|V D Status|A|Allow AVAILABLE or MAINTENANCE. Keep retired vehicles read-only.|
|X01 Staff Pickup Details (Invalid Transition)|node_13269978600158876800|node_12949202079789689058|`Reuse S04 or A05`|S/A|I Pickup|X|Blocked pickup from PENDING_PAYMENT. Explain conflict and refresh.|
|X02 Staff Return Details (Invalid Transition)|node_2491423101179498351|node_13256588986159857270|`Reuse S05 or A05`|S/A|I Return|X|Blocked return from CONFIRMED. Preserve notes and refresh.|
|X03 Customer Marketplace Home|node_1189704888933327083|—|`No route`|Public|None|X|Alternative editorial composition for C01.|

## Operation index

Paths are relative to Gateway `/api`. K requires a UUID Idempotency-Key. Reuse the key only for identical retries of the same logical action. See [REST contracts](API_CONTRACTS.md) for headers, request and response fields, permissions, pagination and errors.

| Keys | Methods and paths in key order |
|---|---|
| L, R | POST /auth/login, POST /auth/register (K) |
| U, Edit | GET /users/{id}, PUT /users/{id} (version) |
| V, D | GET /vehicles, GET /vehicles/{id} |
| Add, Update | POST /vehicles (K), PUT /vehicles/{id} (version) |
| Status, Retire | PUT /vehicles/{id}/status (K, version), DELETE /vehicles/{id} (quoted If-Match) |
| Q, B | POST /bookings/quote, POST /bookings (K) |
| I, H, Schedule | GET /bookings/{id}, GET /bookings/customer/{id}, GET /bookings |
| Cancel, Pickup, Return | PUT /bookings/{id}/cancel, PUT /bookings/{id}/pickup, PUT /bookings/{id}/return (all K) |
| Feedback, Summary | POST /bookings/{id}/feedback (K), GET /bookings/reports/summary |
| Pay, P, Invoice | POST /payments (K), GET /payments/{bookingId}, GET /payments/{bookingId}/invoice |
| N, Read | GET /notifications, PUT /notifications/{id}/read |

## Integration checks

- F1–F2. Use 12 or more password code points within 72 UTF-8 bytes and 7–15 phone digits. No reset, social login or OTP. See [deferred administration](REQUIREMENTS.md#submission-review).
- F3–F5. Keep Asia/Kolkata calendar dates and half-open intervals. Submit expectedDailyRate and currency from the quote. Refresh stale versions and preconditions. Cancel only live holds or confirmed bookings before pickup with a required reason of up to 80 characters.
- F6. SIMULATED only. Never collect payment credentials. Poll booking and payment by booking ID with backoff during Kafka propagation. Reconcile late success and paid cancellation via refundStatus. Stop on resolution or logout.
- F7. Poll the visible inbox, refresh on focus and preserve the first read timestamp on repeat reads.
- F8. Pickup requires a paid CONFIRMED booking today, operational availability and no conflicting possession. Return requires PICKED_UP. Both accept optional notes up to 500 characters. Use server actor and timestamps. Owner feedback accepts integer 1–5 and an optional 500-character comment. Keep it private.
- F2/F9. Report scheduled pickups in [from, to) with from strictly before to. Count elapsed holds as EXPIRED. No revenue, exports or growth estimates.

## Public screens (6.3.5.1)

Native MCP supplied both HTML variants for C01 (1440 × 2462) and C04/C05 (1440 × 1024). See the [screen inventory](#screen-inventory) for exact IDs. The landing hero keeps the 5/7 split and 16:10 media area. Pickup and return dates share a row above optional vehicle type and Find Vehicles, stacking on narrow screens. A fleet link replaces unsupported public prices and availability. Retain the three rental steps, handover and pricing information. Avoid unsupported coverage claims. Auth screens use a desktop visual half and a 448 px form, hiding the visual on small screens. Server constraints supersede prototype hints and preview controls.

The owner verified C01, C04 and C05 in both themes and reviewed mobile responsiveness. The temporary SVG is accepted for this checkpoint. Individual Stitch screenshot resources were unavailable. Photography licensing and final visual equivalence remain unresolved.

No approved local photographs were located. [VehicleVisual](../vehicle-rental-ui/src/pages/VehicleVisual.jsx) is original neutral inline SVG, without a model claim. Replace with a licensed dark metallic SUV outside a concrete pavilion for C01/C04 and a licensed Mahindra XUV700 AX7L architectural photo for C05. Provide original files and redistribution permission, with a landscape hero crop and portrait-safe auth crops. No embedded Stitch JPEG was copied. Verify final photography and rendered equivalence separately.

## Marketplace and vehicle details (6.3.5.2)

The owner confirmed that the live UI design review passed for the marketplace and details. The earlier Chrome and Edge review used mocked data across 48 combinations. Pixel-level comparison remains unverified.

Native Stitch MCP supplied both HTML variants for C02 (1440 × 1442) and C03 (1440 × 1024) using the exact IDs in the [inventory](#screen-inventory). No individual screenshot resources were available. Authenticated customer navigation replaces prototype sign-in controls. C02 keeps the date strip, display heading, 24 px grid gaps, 16:10 visuals and six results per page by default. Cards stack in one, two and three columns at mobile, md and lg. Free-text type, name or registration and price inputs replace fixed chips. Omit unsupported stock counts and preview toggles.

C03 keeps the 7/5 desktop split with vehicle facts and a date panel, stacking on smaller screens. Show an estimate and explicit availability check instead of claiming dates are locked. Only V and D reads are implemented here. C06 handles quotes and booking creation. Both pages reuse the neutral SVG above. No licensed vehicle-specific mapping was available. Verify photography and visual equivalence separately.

### C06 Booking Review (6.3.5.3)

Closed with [documented verification limitations](TESTING_STRATEGY.md#phase-6353-booking-review). The owner accepted the UI. All 24 mocked Chrome and Edge layout checks passed. Pixel-level equivalence remains unverified.

Native Stitch MCP returned the 1440 × 1024 HTML for light `node_7381821018877218831` and dark `node_1797711804514532200`. Individual screenshots remained unavailable. CustomerLayout retains MOTOR navigation, footer, Manrope headings, Inter text and themed surfaces. Review, Payment and Confirmation mark progress. Vehicle and rental schedule occupy seven desktop columns, pricing and confirmation five. The cards stack on smaller screens and the date grid collapses on phones.

Use the neutral VehicleVisual pending licensed photography and mapping. Show actual vehicle fields and quoted INR rate, days and total only. Omit unsupported extras and fixed hold promises. Change dates returns to Details. Confirmation starts creation and only the server can establish a hold.
