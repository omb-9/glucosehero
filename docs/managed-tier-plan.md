# Managed AI tier plan

Status: proposal, no code written yet. Prices and API facts were checked on 2026-12-12 and 2026-12-13 and will drift, so re-check them before launch.

## Summary

GlucoseHero gets a managed AI tier ("GlucoseHero AI") at $4.99 a month through Google Play, backed by OpenRouter. Bring-your-own-key (BYOK) stays exactly as it is today. The OpenRouter key never ships in the APK. A small relay service (the "proxy") holds the key, checks the Play subscription, enforces quotas, and streams the model's answer back without storing prompts or responses.

Recommendations in one paragraph: run the proxy on Cloudflare Workers under `ai.glucosehero.app`, keep the app talking the same OpenAI-compatible `/v1/chat/completions` dialect it already uses so `SseChatClient` and `AiApi` barely change, authenticate with a short-lived session token minted by the proxy after it checks either a Play purchase token (Pro) or a Play Integrity verdict (free), keep quota counters only on the server, force OpenRouter zero data retention on every managed request, and add a server-side daily spend circuit breaker for the free tier, which is the real cost risk.

## What exists today (and one bug)

Read before planning: `BillingRepository.kt`, `util/AiQuota.kt`, `ChatRepositoryImpl.kt`, `DynamicApiInterceptor.kt`, `AiEndpointGuard.kt`, `TrustedHosts.kt`, `ByokSettingsScreen.kt`, `AiSettingsScreen.kt`, `HeroAiSettingsCopy.kt`, the AI keys in `SettingsDataStore.kt`, `SseChatClient.kt`, `NetworkModule.kt`, and the README privacy section.

- "Managed" is currently implied, not modelled: `ChatRepositoryImpl.resolveTier()` and `HeroAiSettingsCopy.isManagedModel()` treat "provider is OPENROUTER and no key stored" as the managed tier. The same tier logic is duplicated in `ChatViewModel.resolveTier()` and `SettingsViewModel` (heroAiRemainingCalls).
- The managed path cannot work today. `streamReply()` calls `settingsRepository.resolveAiConfig()` before the tier check, and `SettingsRepositoryImpl.resolveAiConfig()` throws `ApiKeyMissingException` for any provider other than CUSTOM when no key is stored. So an OPENROUTER-without-key user gets "No API key configured" on every chat, even though the quota UI counts them as FREE or PRO.
- The default provider for a fresh install is GEMINI (`toAiConfig()` falls back to `AiProvider.GEMINI`), while `HeroAiSettingsCopy.CHAT_SETUP_BANNER` says "Hero AI uses GlucoseHero's model by default". These disagree today and should be reconciled by the explicit AI mode below.
- `BillingRepository` connects, queries `glucosehero_pro_monthly` and `glucosehero_pro_yearly`, acknowledges purchases on the client, and exposes `isPremium`. It does not expose the purchase token, which the proxy will need. It always takes the first offer token.
- `AiQuota` counts FREE 10, PRO 50, BYOK unlimited, locally in DataStore (`ai_quota_count`, `ai_quota_day`), and its own comment already says the real enforcement belongs at the proxy.
- Managed caps already exist client side: `MAX_MANAGED_REPLY_TOKENS = 200` with reasoning off (500, 800, 1200 for low, medium, high), `STRUCTURED_MANAGED_MAX_TOKENS = 700`, history capped at 20 turns, context of 14 days, 30 recent entries.
- `TrustedHosts.TRUSTED_SUFFIXES` already contains `glucosehero.app`, so any subdomain such as `ai.glucosehero.app` passes `AiEndpointGuard` with no acknowledgment.
- Chat uses tools (`buildPrefillTools()`), quick-log and meal photo use non-streaming structured calls, and meal photo sends an image (`ApiChatMessage.multimodal`).

## Model and price (verified on openrouter.ai)

- `deepseek/deepseek-v4-flash` exists on OpenRouter. Its page labels it "DeepSeek V4 Flash 0423", released 2026-04-24, 1M context, reasoning supported.
- List price is $0.14 per million input tokens and $0.28 per million output tokens. Two providers (Baidu Qianfan, StreamLake) currently show a "68% off" promotion at about $0.045 input and $0.089 output. Do not plan around the promotion.
- Other endpoints for the same model: Cohere $0.07 and $0.14, DeepInfra $0.09 and $0.18, Parasail $0.14 and $0.28, Azure $0.21 and $0.56 (input and output per million). StreamLake and SiliconFlow are marked provisional (OpenRouter has not finished reviewing their security practices).
- The model page does not confirm image input, and OpenRouter lists a separate `deepseek/deepseek-v4-flash-vision-exp` (experimental, $0.44 and $1.32 list). So meal photo analysis needs a different model on the managed tier.
- Worth a look: `deepseek/deepseek-v4.1-flash` (released 2026-09-10) lists $0.05 input and $0.48 output, with native image understanding. For a prompt that is mostly input (our case), it is cheaper per call than v4-flash at list price and would cover meal photos with one model. See open decisions.
- The alias `deepseek/deepseek-v4-flash` points at the 0423 snapshot and dated variants exist (for example `deepseek-v4-flash-0731`). The proxy should pin an exact model id in config so behaviour does not change under us.
- OpenRouter does not log prompts or completions by default (only metadata such as timestamps, model and token counts). Per-request zero data retention is `"provider": { "zdr": true }`; it can only add enforcement. The app already sends `provider.data_collection = "deny"` for OpenRouter.
- OpenRouter charges 5.5% (minimum $0.80) on card credit purchases.

## 1. The proxy service

### Responsibilities

1. Hold the OpenRouter API key (a Worker secret, never in the APK, never in git).
2. Verify Play subscription purchase tokens with the Google Play Developer API, `purchases.subscriptionsv2.get`.
3. Verify Play Integrity tokens for the free tier (`playintegrity.googleapis.com/v1/com.omb9.glucosehero:decodeIntegrityToken`).
4. Mint short-lived session tokens and enforce daily quotas server side.
5. Sanitize and forward chat requests to OpenRouter, streaming SSE straight back.
6. Store no prompts and no responses, ever. Not in a database, not in logs, not in error reports.

### Endpoints

All JSON, HTTPS only, under `https://ai.glucosehero.app/v1/`.

- `POST /v1/session`: body `{ installId, tzOffsetMinutes, appVersion, purchaseToken?, productId?, integrityToken? }`. Returns `{ sessionToken, expiresAt, tier, quota: { limit, used, resetAt } }`.
- `POST /v1/chat/completions`: OpenAI-compatible, `Authorization: Bearer <sessionToken>`. Streaming when `stream: true`, plain JSON otherwise. This is the same path `AiApi` and `SseChatClient` already call, so the app only needs a different base URL and bearer value.
- `GET /v1/quota`: current `{ tier, limit, used, resetAt }`, for the settings screen.
- `POST /v1/rtdn` (phase 4): Pub/Sub push endpoint for Play real-time developer notifications.
- `GET /health`: liveness only.

Every chat response carries `X-GH-Quota-Limit`, `X-GH-Quota-Used` and `X-GH-Quota-Reset` (epoch seconds) so the app can overwrite its local counter with the server's truth.

### Request sanitation (the proxy decides, not the client)

The proxy must not be a general-purpose free LLM gateway. On each chat request it:

- Accepts only these fields: `messages`, `stream`, `tools`, `tool_choice`, `max_tokens`, `temperature`, `reasoning`. Everything else is dropped.
- Overrides `model` with the pinned chat model, or the pinned vision model when any message has an image part.
- Clamps `max_tokens` to the tier cap (start with the app's current values: 200 to 1200 for chat depending on reasoning, 700 for structured calls) and clamps `reasoning.effort`.
- Forces `provider: { zdr: true, data_collection: "deny", only: [<allowlisted providers>], allow_fallbacks: true }` with provisional providers excluded.
- Rejects bodies over about 64 KB of text (about 2 MB when an image is attached), more than 24 messages, or a system message missing the GlucoseHero prompt marker (a cheap check that the caller is our app's prompt shape, not a stolen session used for unrelated work).
- Sends `HTTP-Referer: https://glucosehero.app` and `X-Title: GlucoseHero`, as the app does today.

### Verifying a Pro subscription

Call `purchases.subscriptionsv2.get(packageName, token)` with a Google Cloud service account that is linked in Play Console with permission to view financial data. Treat the user as entitled when:

- `subscriptionState` is `SUBSCRIPTION_STATE_ACTIVE` or `SUBSCRIPTION_STATE_IN_GRACE_PERIOD`, or it is `SUBSCRIPTION_STATE_CANCELED` and the line item `expiryTime` is still in the future (cancelled users keep access until the period ends).
- A line item `productId` is `glucosehero_pro_monthly` or `glucosehero_pro_yearly`.
- `testPurchase` is absent in production (allowed in staging for license testers).
- `acknowledgementState` is acknowledged, or the proxy acknowledges it itself (unacknowledged purchases are refunded by Google after three days, so the server is a good backstop for the client's acknowledgement).

`ON_HOLD`, `PAUSED`, `EXPIRED` and `PENDING` are not entitled. When a response has `linkedPurchaseToken`, the old token's binding is retired so an upgrade or re-subscribe cannot be counted twice. The legacy `purchases.subscriptions.get` is deprecated (shutdown August 2027), so use v2 from the start.

The proxy caches a verification result keyed by `SHA-256(purchaseToken)` for 6 hours, capped at `expiryTime`. It does not need to keep the raw token, because the app resends it on every session refresh (it always has it from `queryPurchasesAsync`).

### Quota enforcement

- Quota subject: `SHA-256(purchaseToken)` for Pro (so reinstalling or adding a second phone does not reset the count), `SHA-256(installId)` for free.
- Count one unit per successful chat, quick-log or meal photo call, matching what the app does today.
- Reserve then commit: increment atomically when the request starts; refund if OpenRouter answers non-2xx or the connection fails before the first content token. A stream that delivered tokens and then broke counts, because tokens were billed.
- Day boundary: the user's local midnight, using `tzOffsetMinutes` sent at session creation, clamped to the real range (-720 to +840) and changeable at most once per 24 hours per subject so offset hopping cannot buy extra days. This keeps the app's existing "resets at midnight" copy true.
- Storage: one Durable Object per subject on Cloudflare (strongly consistent atomic counters). Workers KV is eventually consistent and is not suitable for counters.
- Stored data per subject: hashed id, tier, day key, count, timezone offset, last offset change, bound install id hashes, verification cache. Nothing else.

### Streaming

The Worker opens the upstream `fetch` to OpenRouter and returns its body as the response body (a pass-through `ReadableStream`), adding the quota headers. It does not parse or buffer the content except to watch for the first content delta (for the refund rule) and to read the final usage numbers if present. CPU time stays tiny because waiting on the network is not billed CPU on Workers. OpenRouter keep-alive comment lines pass through unchanged, which `SseChatClient` already tolerates since it talks to OpenRouter today.

### What the proxy logs

Allowed: timestamp, endpoint, HTTP status, tier, hashed subject (truncated), model id, prompt and completion token counts, latency, upstream error code. Not allowed: message bodies, tool arguments, images, the system prompt, raw purchase tokens, raw integrity tokens, IP addresses beyond the transient per-IP rate limiter. No `console.log` of request objects anywhere; add a unit test that fails if a body field reaches the logger.

## 2. App authentication without user accounts

### Options compared

| Option | What it proves | Weakness |
| --- | --- | --- |
| Purchase token only | Someone paid for this app's subscription | Token can be copied off a rooted phone and shared; says nothing about free users |
| Play Integrity per request | Genuine app from Play on a real device, request not tampered | 10,000 calls a day default quota per project, adds seconds of latency, fails on de-Googled phones (GrapheneOS without device integrity) |
| Install-scoped key only | Same install as last time | Free to mint unlimited installs, so no abuse limit by itself |

### Recommended hybrid

1. On first managed use the app creates a random 128-bit `installId` and keeps it in DataStore.
2. The app calls `POST /v1/session`.
   - Pro: sends the active purchase token and product id. The proxy verifies with `subscriptionsv2`. A Play Integrity token is attached when available, but for Pro it is a soft signal: payment is already strong proof, and privacy-minded users on GrapheneOS or similar often fail device integrity. Require only `appRecognitionVerdict = PLAY_RECOGNIZED` when a verdict is present (open decision).
   - Free: Play Integrity is required. The app uses a standard request with `requestHash = SHA-256(installId + tzOffset + timestamp)`. The proxy checks the hash matches, the package name and signing certificate match, `PLAY_RECOGNIZED`, `appLicensingVerdict = LICENSED`, `MEETS_DEVICE_INTEGRITY`, and that the verdict is less than 5 minutes old.
3. The proxy returns a session token: a compact signed token (HMAC or Ed25519, with a key id for rotation) carrying subject hash, tier, timezone offset and expiry. Lifetime 24 hours for free, and for Pro 24 hours capped at the subscription `expiryTime`.
4. Chat calls send only `Authorization: Bearer <sessionToken>`. On 401 the app refreshes the session once and retries.

Integrity is checked once per session, not per message, so the default 10,000 daily quota covers roughly 10,000 daily active free users before a quota increase (which needs the Cloud project linked in Play Console, already required for the decode call).

### What the free tier gets

Start with the app's current free number (10 calls a day) only if the budget allows; the cost section shows the free tier is the largest line item. A safer launch is 5 calls a day, chat and quick-log only, no meal photos, with the paywall offering Pro (50 a day plus photos) and BYOK (unlimited, your own bill).

### Abuse limits

- Pro sharing: at most 3 distinct install ids per purchase token in any 30 days (one Google account on a phone, a tablet and a reinstall is normal). Beyond that, new sessions get a 403 with a clear message.
- Free reinstall loops: each new install costs a real Play device and an integrity round trip, and earns only the small daily allowance. Add a per-IP limit on new free sessions (5 a day per IPv4 address or IPv6 /64).
- Global free-tier circuit breaker: a daily dollar budget for free traffic (start at $3 a day). When estimated spend crosses it, free chat returns 503 with "busy, try later, upgrade, or use your own key". Pro is never throttled by this.
- OpenRouter key spend limit and auto top-up alerts as the last line of defence.
- Later: Play Integrity device recall (beta, three bits per device that survive reinstall and factory reset). It needs an eligibility application with production Play Billing and Integrity usage, so it is a phase 4 item. Note that all apps in the same Play developer account share the same three bits.

## 3. App changes, file by file

No managed secret goes in the APK. `BuildConfig` gets only non-secret values: `MANAGED_AI_BASE_URL` (`https://ai.glucosehero.app/v1/`, a staging URL for debug builds) and `PLAY_CLOUD_PROJECT_NUMBER`, set in `app/build.gradle.kts`.

### Dependency to add (owner decision, not installed here)

`com.google.android.play:integrity` for `StandardIntegrityManager`. Billing is already on 9.1.0, which meets Play's Billing Library 8+ requirement.

### Explicit AI mode instead of "OpenRouter with no key"

- `domain/model/AiModels.kt`: add `enum class AiMode { MANAGED, BYOK }`. `AiProvider` stays the list of BYOK presets.
- `data/local/datastore/SettingsDataStore.kt`: add `AI_MODE`, `MANAGED_INSTALL_ID`, `MANAGED_SESSION_ENC` (Keystore-encrypted like `AI_API_KEY_ENC`), `MANAGED_SESSION_EXPIRES_AT`, `AI_QUOTA_LIMIT`, `AI_QUOTA_RESET_AT`. Keep `AI_QUOTA_COUNT` and `AI_QUOTA_DAY` but write them from server headers. Migration: OPENROUTER with no key becomes MANAGED; any stored key becomes BYOK; a fresh install defaults to MANAGED. BYOK settings survive switching back and forth.
- `data/repository/SettingsRepositoryImpl.kt`: `resolveAiConfig()` returns, in MANAGED mode, `ResolvedAiConfig(baseUrl = BuildConfig.MANAGED_AI_BASE_URL, model = "managed", apiKey = <session token>)`, fetching or refreshing the session first. In BYOK mode nothing changes. This is the trick that keeps the rest of the network stack untouched: `DynamicApiInterceptor` and `SseChatClient` already put `config.apiKey` in the bearer header and already accept `glucosehero.app` hosts.

### Session and entitlement

- New `data/remote/managed/ManagedSessionRepository.kt`: holds `installId`, prepares the `StandardIntegrityTokenProvider` at app start (re-prepare when it reports `INTEGRITY_TOKEN_PROVIDER_INVALID`), calls `/v1/session`, caches the encrypted token, exposes `tier: StateFlow<AiTier>` from the server's answer.
- New `data/remote/managed/ManagedApi.kt`: Retrofit interface for `/v1/session` and `/v1/quota`, on its own `@Named("managed")` OkHttp client in `di/NetworkModule.kt` that has `CleartextGuardInterceptor` but not `DynamicApiInterceptor`, so a BYOK key can never be attached to it.
- `data/billing/BillingRepository.kt`: expose `activeSubscription: StateFlow<ActiveSubscription?>` (purchase token, product id, auto-renewing) from `queryPurchasesAsync` and `onPurchasesUpdated`; trigger a session refresh after a purchase; pick the offer deliberately instead of `firstOrNull()` (base plan vs intro offer); expose `formattedPrice` and billing period for the paywall; optionally set `setObfuscatedAccountId(SHA-256(installId))` on the billing flow. `isPremium` stays as a UI hint only.
- New `domain/usecase/ResolveAiTier.kt` (or similar): one place for tier logic, replacing `ChatRepositoryImpl.resolveTier()`, `ChatViewModel.resolveTier()` and the copy in `SettingsViewModel`. MANAGED uses the server tier from the session; BYOK is BYOK.

### Routing and errors

- `data/repository/ChatRepositoryImpl.kt`:
  - Resolve the tier before resolving the config so the missing-key error is only raised in BYOK mode (fixes the bug above).
  - Keep the local quota pre-check as a fast UX gate, but treat the server as the authority: replace `incrementAiQuota()` with "apply server quota headers".
  - Map proxy statuses: 429 quota to `QuotaExhaustedException` (server message), 401 to one session refresh and retry, 402 or 403 entitlement to a new `EntitlementLapsedException` that opens the paywall, 503 to a "managed AI busy, try later or use your own key" message, 502 and timeouts to the existing retryable path.
  - Stop sending `openRouterDataCollectionDeny` and model names for managed calls (the proxy sets them); keep them for BYOK OpenRouter.
  - Leave `managedMaxTokens()` as hints; the proxy clamps regardless.
- `data/remote/sse/SseChatClient.kt`: surface response headers from `onOpen` (a new `StreamEvent.QuotaUpdate`) so quota headers reach the repository; no other change.
- `data/remote/DynamicApiInterceptor.kt`: no change for routing. Optionally read quota headers on the non-streaming path.
- `util/AiQuota.kt`: keep the enum and the shape; make `dailyLimit()` a fallback used until the first server answer; add `applyServerSnapshot(limit, used, resetAt)`. Update the comment to say the proxy is the authority.

### Host trust

- `data/remote/TrustedHosts.kt`: `glucosehero.app` is already a trusted suffix, so `ai.glucosehero.app` needs no change. Add an exact `MANAGED_AI_HOST` constant and a test in `TrustedHostsTest.kt`. If the proxy ever lives on `*.workers.dev` or `*.fly.dev`, add the exact host only, never the suffix, because anyone can register a subdomain there.
- `data/remote/AiEndpointGuard.kt`: add a `ReservedHost` status. In BYOK mode, a user-entered base URL whose host is the managed host is refused, so a user's own key is never sent to our proxy. Managed requests require HTTPS and the exact host, with no acknowledgment path.
- Certificate pinning: not recommended at launch, because Cloudflare rotates edge certificates and a bad pin would brick every managed user. HTTPS plus the session token is enough.

### Paywall and settings UI

- New `ui/settings/PaywallScreen.kt` and `Routes.PAYWALL` in `ui/navigation/GlucoseHeroNavHost.kt`. Content: monthly and yearly prices from `ProductDetails`, what Pro includes (50 calls a day, meal photos), the privacy line (prompts are not stored, zero data retention routing), "Use your own key instead" link, restore purchases (calls `refresh()`), manage subscription link to Play, terms and privacy links. Play requires clear price and renewal terms on subscription offers.
- Entry points: the quota-exhausted state in `ui/chat/ChatScreen.kt`, an "Upgrade" row and plan status in `ui/settings/AiSettingsScreen.kt`, and the remaining-calls text.
- `ui/settings/AiSettingsScreen.kt`: add an "AI source" choice, GlucoseHero AI (Free or Pro) or Your own key.
- `ui/settings/HeroAiSettingsCopy.kt`: rewrite `DATA_USE_DESCRIPTION` to name the relay, OpenRouter and zero retention; fix `CHAT_SETUP_BANNER`; base `isManagedModel` and `needsProviderSetup` on `AiMode`; move the quota-exhausted strings here from `ChatRepositoryImpl` so `HeroAiSettingsCopyTest` can pin them.
- `ui/settings/ByokSettingsScreen.kt`: saving a key offers to switch to BYOK mode; removing it offers to go back to GlucoseHero AI.
- Generative AI policy: Google Play requires apps that generate AI content to let users report or flag offensive output without leaving the app. Add a "Report this answer" action on assistant messages (an email intent with the user's consent is enough; nothing is sent automatically).

### Privacy policy, README and Data safety

- README: the intro says "There is no account, no backend server owned by this project". The account part stays true; the server part must change to describe the optional relay. Rewrite "Hero AI → your own provider" into two paths (GlucoseHero AI through the relay, or your own provider directly), and replace "Not included out of the box" under the Hero AI feature.
- Privacy policy (the page linked from the store listing): what the relay receives (the chat prompt including the health context snapshot, purchase token, install id, Play Integrity verdict, IP address), what it keeps (hashed ids, daily counters, token counts, no content), retention, sub-processors (Cloudflare, OpenRouter, the allowlisted model hosts), zero data retention, no training, how to ask for deletion.
- Data safety form: with the relay, health data leaves the device through a developer-operated server, so declare Health info (and App activity, other user-generated content, for chat text) as collected for App functionality, processed ephemerally, encrypted in transit, not shared (OpenRouter and model hosts act as service providers). Declare Device or other IDs for the install id. Re-check Google's current definitions when filling it in; when in doubt, declare.
- Play Console health apps declaration: confirm it still matches (the app already handles health data).

## 4. Hosting, cost and failure handling

### Hosting options

| Option | Pros | Cons | Rough cost |
| --- | --- | --- | --- |
| Cloudflare Workers + Durable Objects (recommended) | Runs at the edge near users, streaming is cheap because waiting is not billed CPU, Durable Objects give atomic counters, secrets built in, nothing to patch | TypeScript instead of Kotlin, Google service-account JWT signing done with WebCrypto, Cloudflare terminates TLS so it is a processor that technically sees plaintext | About $5 a month on the Workers paid plan at this scale (check current pricing) |
| Fly.io small machine | Any language (Ktor or Go), SQLite or Redis for counters, simple container | You patch and monitor it, single region adds latency far from it, volumes and restarts to manage | A few dollars a month |
| Home server (Willy) behind Cloudflare Tunnel or Tailscale Funnel | No hosting bill, full control, fits the existing Docker and Traefik setup; Funnel keeps TLS ending on your own box | Residential power, ISP and hardware outages take paying customers offline, home network exposed to public traffic, you are on call | Electricity |

Recommendation: Workers for production, the home server for a staging proxy (pointed at a separate OpenRouter key with a tiny spend limit) so you can test without touching production.

### Cost assumptions

Per managed chat call: about 6,000 input tokens (system prompt with 30 recent entries, 14 daily summaries, averages, food patterns and instructions, plus up to 20 history turns and the tool schema) and about 400 output tokens (the 200-token reply cap with reasoning off, sometimes more with reasoning). Input dominates. Add OpenRouter's 5.5% credit fee. These are estimates; measure real token counts from the proxy's metadata in the first week and replace them.

| Price case | Cost per call |
| --- | --- |
| A. Current promotion ($0.045 in, $0.089 out) | $0.00032 |
| B. List price ($0.14 in, $0.28 out), planning case | $0.00100 |
| C. Stress: Azure-priced ZDR endpoint ($0.21 in, $0.56 out), 8,000 in and 800 out | $0.00225 |

### Model cost per 100 Pro subscribers per month (30 days)

| Usage | Calls a month | Case A | Case B | Case C |
| --- | --- | --- | --- | --- |
| Light, 3 calls a day | 9,000 | $2.88 | $9.04 | $20.21 |
| Typical, 8 calls a day | 24,000 | $7.69 | $24.11 | $53.88 |
| Ceiling, all 50 calls every day | 150,000 | $48.06 | $150.66 | $336.75 |

Meal photos on a vision model add roughly $0.0014 each at `deepseek-v4-flash-vision-exp` list price (about 2,000 input tokens with the image, 300 output), so 3 photos a day per subscriber is about $12 a month per 100. On `deepseek-v4.1-flash` the same photo is about $0.00025.

### Revenue per 100 Pro subscribers

$4.99 times 100 is $499 a month gross. Google takes 15% on auto-renewing subscriptions through Play Billing (from 2026-06-30 in the US, UK and EEA this is split into a 10% service fee plus a 5% billing fee, still 15% in total; elsewhere 15%). That leaves about $424 before taxes; in regions where the price is tax-inclusive the net is lower. Hosting is about $5.

So at list price, a typical month costs about $24 in model spend against $424 net, and even the worst case (everyone maxing out every day on the expensive endpoint) stays under net revenue.

### The free tier is the real cost line

Free users outnumber subscribers. If 3% of free installs convert, 100 subscribers means about 3,300 free installs. If 30% of them use AI on a given day at 4 calls, that is 1.2 calls per install per day, about 119,000 calls a month, which is about $119 a month at list price, five times the Pro spend. At the 10-a-day ceiling for everyone it would be about $1,000. This is why the plan has the daily free budget breaker, a smaller free allowance, and no free meal photos.

### Failure handling

- OpenRouter error or timeout before the first token: refund the reservation, return 502, the app shows the retryable error.
- OpenRouter out of credits or key revoked: 503 for everyone, alert immediately. Turn on OpenRouter auto top-up and poll the credits endpoint every 15 minutes; alert (an n8n webhook or push notification) when the balance falls below a threshold or daily spend passes budget.
- Google Play Developer API down: honour a cached verification less than 72 hours old whose `expiryTime` is in the future; refuse tokens never seen before with a "try again shortly" message.
- Play Integrity down: Pro continues on the purchase token; free sessions get a "try again later" message.
- Proxy down: the app says GlucoseHero AI is unavailable and offers BYOK. The local quota counter is never used to unlock anything.
- Kill switch: a `MANAGED_ENABLED` flag in proxy config returns 503 with a message, so you can stop spend instantly without an app release.
- Refunds and revocations: `subscriptionsv2` reports revoked purchases as expired at the next verification (at most 6 hours with the cache); real-time developer notifications in phase 4 shorten that to seconds.

### Quota reset

Server side at the user's local midnight (see Quota enforcement), reported to the app as `X-GH-Quota-Reset`. The app stops computing its own reset day for MANAGED mode and shows the server's time. BYOK stays uncounted.

## 5. Phased rollout

1. Phase 0, setup. Decide the open items below. Create the OpenRouter account with ZDR on and a production key with a spend limit; a separate staging key. Create the Google Cloud service account, link it in Play Console with financial-data access, enable the Play Integrity API and link the Cloud project. Point `ai.glucosehero.app` at Cloudflare.
2. Phase 1, proxy MVP for Pro only. Session endpoint with `subscriptionsv2`, chat pass-through with sanitation and ZDR, Durable Object quotas, metadata-only logging, kill switch, staging on the home server. Test with license testers on the internal testing track (`testPurchase` allowed only in staging).
3. Phase 2, app changes. AI mode and migration, session repository, managed routing through `resolveAiConfig()`, error mapping, quota headers, host guard changes, paywall, settings copy, report-answer action. Ship to internal then closed testing.
4. Phase 3, free tier and public launch. Play Integrity on the free path, per-IP and global budget limits, privacy policy, README and Data safety updates, store listing copy. Production staged rollout 10%, 50%, 100% while watching spend per day and error rates.
5. Phase 4, hardening. Real-time developer notifications over Pub/Sub, device recall if eligible, a vision model for Pro meal photos, prompt-caching tuning, yearly plan pricing review, publishing the proxy source.

## Open decisions

1. Model: `deepseek/deepseek-v4-flash` as planned, or `deepseek/deepseek-v4.1-flash` (cheaper for our input-heavy prompt, native images, newer). Either way pin an exact id.
2. Provider allowlist under ZDR: which endpoints (DeepInfra, Parasail, Cohere, Azure, the promotional Baidu Qianfan) are acceptable for health data. This changes the price per call between the A and C cases.
3. Free tier size: 10 a day (current code), 5 a day, or a monthly trial allowance. And whether the free tier launches at all on day one.
4. Pro allowance and reply length: 50 a day is generous on cost; the 200-token reply cap fights the recent long-answer chat redesign. Raising output to 800 tokens adds only about 12% per call at list price, because input dominates.
5. Whether quick-log and meal photo count against the same daily allowance or get their own.
6. Day boundary: local midnight (recommended, matches current copy) or UTC.
7. Integrity strictness for Pro: purchase token alone, or also require a passing verdict (affects GrapheneOS and other de-Googled users).
8. Hosting: Workers (recommended), Fly.io, or the home server.
9. Yearly price for `glucosehero_pro_yearly`.
10. Confirm ownership of `glucosehero.app` for the proxy host and the privacy policy URL.
11. Whether to keep purchase acknowledgement in the app, move it to the proxy, or do both.
12. Whether to open-source the proxy in this repo (for example a `proxy/` folder), which fits the README's "read the code before trusting" promise.

## Sources

- OpenRouter model and pricing pages for `deepseek/deepseek-v4-flash`, `deepseek/deepseek-v4.1-flash` and `deepseek/deepseek-v4-flash-vision-exp` (openrouter.ai), retrieved 2026-12-12 and 2026-12-13.
- OpenRouter docs: zero data retention, FAQ (logging), platform fee announcement.
- Google Play Developer API: `purchases.subscriptionsv2` reference and the Play Developer API deprecations page.
- Play Integrity API: standard requests, quota limits, device recall (beta).
- Google Play service fee changes for subscriptions (2026), as summarized by Adapty's write-up of Google's announcement.
