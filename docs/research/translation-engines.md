# Translation engines: research notes

Input for designing the translation plugin. The plugin reads balloon text from ACBF, translates it into the user's
language, and writes the result as a new ACBF text-layer. These notes report facts and trade-offs. They make no design
decisions.

- Researched on 2026-11-21. Prices, versions and terms are as published on that date.
- "Derived" means worked out from the cited sources but not tested. "Unverified" means no primary source confirmed
  the claim.
- App context: Kumiyomi is Apache-2.0, minSdk 26, and distributed as an APK. Proprietary Google dependencies
  (Firebase) are already switched on or off at build time through `Config.includeTelemetry`
  (`app/build.gradle.kts:24`, `telemetry/build.gradle.kts`).

## Summary

1. **ML Kit on-device Translation is the only official free Google path.** It supports ja, zh, ko, it and 53 other
   languages. Models are about 30 MB per language and run offline. The models are "the same models used by the Google
   Translate app's offline mode". Google calls it "intended for casual and simple translations". Every pair that does
   not include English goes through English (ja→it = ja→en→it). It is a closed-source SDK that pulls in
   `play-services-*` and Firebase components. It comes with attribution rules and a ban on reverse engineering.
2. **The Cloud Translation API cannot ship safely with a key inside the APK.** Only Basic v2 accepts API keys. Google
   says Android key restrictions are "straightforward" to bypass. Pricing: the first 500,000 characters a month are
   free (a monthly $10 credit), then $20 per million characters for NMT. The Translation LLM costs $10 per million
   characters in plus $10 per million out. The two workable patterns are the user's own key/project or a proxy server.
3. **Unofficial translate.google.com endpoints are prohibited.** `robots.txt` disallows `/translate_a` on both
   `translate.google.com` and `translate.googleapis.com`. The Google ToS (effective 2026-07-30) bans "using automated
   means to access content … in violation of the machine-readable instructions on our web pages (for example,
   robots.txt files…)".
4. **Gemini Nano (ML Kit GenAI) has no text-translation API.** The Prompt API (beta) lists "Short translations" as a
   use case. Its limits: fewer than 4,000 input tokens, foreground only, per-app quotas, no support on unlocked
   bootloaders, and only certain devices. Its terms forbid apps "directed towards or … likely to be accessed by
   individuals under the age of 18". That clause matters for a manga reader.
5. **The best-licensed on-device LLM stack is LiteRT-LM with Gemma 4 E2B.** Both are Apache-2.0. Gemma 4 E2B is about
   2.6 GB, with a peak of 0.7–1.7 GB RAM on an S26 Ultra. MediaPipe's LLM Inference Android page now redirects to
   LiteRT-LM. TranslateGemma (4B, 55 languages) and Gemma 3/3n fall under the *Gemma Terms of Use*, which carry
   pass-through use restrictions and remote-restriction rights. They are not OSI-approved.
6. **Dedicated MT models differ mainly in licence.** NLLB-200 is CC-BY-NC-4.0, and its model card says "not released
   for production deployment". The Opus-MT model cards on Hugging Face say Apache-2.0, but the OPUS-MT repo says
   CC-BY 4.0. **Mozilla's Firefox Translations models are MPL-2.0**, include a ja→en model marked "Release Android"
   (44 MB, COMET22 0.862 on FLORES), and have en↔it released. No manga-domain benchmark was found for any engine.
7. **"SIWC" is real.** *Sign in with ChatGPT* with "ChatGPT plan usage" was announced at DevDay on 2026-09-29.
   - Open-source, locally run apps register themselves through dynamic OAuth (`dynamic_agent_client`, PKCE S256)
     with no approval step, no client secret and no API key.
   - The user signs in only in the system browser on `auth.openai.com`. The app never sees the password; it receives
     OAuth tokens. The Terms forbid asking for "ChatGPT passwords or session cookies".
   - The access token lasts 1 hour. The refresh token lasts 30 days and rotates on every refresh.
   - Requests are billed to the user's plan through `POST https://api.openai.com/v1/responses`.
   - Plus has a 5-hour usage window shared across all apps plus a weekly limit. Pro has no 5-hour limit.
   - Sources disagree on which plans can use it: Go/Plus/Pro/Business, or only Plus/Pro.
8. **SIWC on Android: no official statement either way.**
   - The docs require an HTTP loopback redirect on `127.0.0.1` and never mention Android or mobile. OpenAI's DevKit
     is Node.js plus a macOS example, and is noncommercial-only.
   - Two merged third-party open-source PRs (AnythingLLM mobile, 2026-10-02; Freedom Browser Android, 2026-11-20)
     do this on Android with a `127.0.0.1` listener and a Custom Tab. That shows it is feasible, not that OpenAI
     supports it.
   - The Terms (effective 2026-11-04) require tokens stored locally under the user's control and plan usage free to
     the user. Use is limited to "the application they connected".
   - Whether a separate plugin APK counts as the connected application is not addressed anywhere (unverified).
9. **Other cheap paths have their own catches.** DeepL API Free gives 500,000 characters a month, but DeepL says "Do
   not use [the key] in client-side code". LibreTranslate is AGPL-3.0, self-hosted, and has ja/it Argos models.
   ACBF-inator has no server yet: its README says "planning and first proofs of concept". The Gemini API free tier
   cannot be offered to EEA/UK/CH users.
10. **Vision and OCR: SIWC accepts images, but OpenAI documents weak spots that matter for manga.**
    - The SIWC route accepts images "when the selected model accepts them". Uploads through the Files API are not
      supported, so images go inline.
    - OpenAI's vision guide says models "may not perform optimally" on "Japanese or Korean" text and struggle with
      "precise spatial localization". Balloon polygons and reading order from SIWC are therefore unverified quality.
    - On-device options for Japanese, including vertical text:
      - ML Kit Text Recognition v2: Japanese script, about 4 MB per script, proprietary. Vertical text is not
        documented.
      - PaddleOCR PP-OCRv5 mobile: Apache-2.0, 4.7 MB detector plus 16.5 MB recogniser, vertical-text score 0.81.
      - Tesseract `jpn_vert`: Apache-2.0, 14 MB.
      - manga-ocr: Apache-2.0, 444 MB. A recogniser only, built for manga balloons; it needs a separate detector.
      - Manga detectors: comic-text-detector and mokuro are GPL-3.0. The Surya weights are under a restricted
        OpenRAIL-M licence.

---

## 1. Google options on Android

### 1.1 ML Kit on-device Translation API

| Topic | Facts | Source |
|---|---|---|
| Languages | 58 BCP-47 codes, including `ja`, `zh` (no script or region variants), `ko` and `it`. | https://developers.google.com/ml-kit/language/translation/translation-language-support |
| Pivoting | "When you translate between non-English languages, English is used as an intermediate translation, which can affect quality." | https://developers.google.com/ml-kit/language/translation |
| Quality | "On-device translation is intended for casual and simple translations." Quality "depends on the source and target languages". For higher fidelity, Google points to Cloud Translation. The models are "the same models used by the Google Translate app's offline mode." | https://developers.google.com/ml-kit/language/translation |
| Model size | "Language models are around 30MB". Google says to download over Wi-Fi unless the user chooses otherwise, and to delete models that are not needed. | https://developers.google.com/ml-kit/language/translation/android |
| Delivery | "Dynamically downloaded" by the app into its own storage and managed with `RemoteModelManager`. Not delivered through Play services. | https://developers.google.com/ml-kit/tips/installation-paths |
| Offline | After download, text never leaves the device. ML Kit still contacts Google for model updates and sends usage and performance metrics, which the app must disclose to users. | https://developers.google.com/ml-kit/terms |
| SDK | `com.google.mlkit:translate:17.0.3`, minSdk 23. 17.0.3 is the latest version, and Maven metadata was last updated 2024-08-07. The POM depends on `play-services-base`, `play-services-basement`, `play-services-tasks`, `firebase-components`, `firebase-encoders*` and `datatransport`. | https://developers.google.com/ml-kit/language/translation/android, https://dl.google.com/dl/android/maven2/com/google/mlkit/translate/17.0.3/translate-17.0.3.pom |
| Cost | No price appears in the docs or terms. No key or billing account is needed (derived). | https://developers.google.com/ml-kit/terms |
| Licence/terms | The terms "incorporate and are subject to the Google APIs Terms of Service". You may not "reverse engineer or attempt to extract the source code or any related software", and models count as related software. No open-source licence is offered; the binary is proprietary (derived). | https://developers.google.com/ml-kit/terms |
| Attribution | The app must follow the Cloud Translation attribution requirements "as far as they apply to applications". Those require a "powered by Google Translate" mark next to results, a mobile button labelled "Translate with Google", a statement in the app description and help that Google Translate powers translation, and a disclaimer starting "THIS SERVICE MAY CONTAIN TRANSLATIONS POWERED BY GOOGLE". | https://developers.google.com/ml-kit/language/translation/translation-terms, https://docs.cloud.google.com/translate/attribution |
| Usage restrictions | Not allowed on embedded devices (cars, TVs, appliances, speakers) without written permission. Only "smartphones, tablets, and laptop and desktop computers" are allowed. Google may change the guidelines "without prior notice". | https://developers.google.com/ml-kit/language/translation/translation-terms |
| Unverified | Whether model download works on devices without Google Play services (for example, de-Googled ROMs). | — |

Trade-off notes:
- Storing a translation as a persistent ACBF layer means the output outlives the session. The attribution rules cover
  "unaltered translation results" shown to users. How they apply to a stored layer that is shown later is unverified.
- Because the SDK is proprietary, it would sit behind a build flag, as Firebase already does.

### 1.2 Cloud Translation API

| Topic | Facts | Source |
|---|---|---|
| NMT price | "First 500,000 characters per month Free (applied as $10 credit every month)". After that, $20 per million characters, with discount tiers of $18 and $16. Billed on input characters for each target language. | https://cloud.google.com/translate/pricing |
| LLM price | Translation LLM: "$10 per million characters input and $10 per million characters output". Adaptive translation: $25 in and $25 out per million. | https://cloud.google.com/translate/pricing |
| Billing | The free tier is applied as a credit, which implies a project with billing enabled (derived). | https://cloud.google.com/translate/pricing |
| Auth | "All methods for the Cloud Translation - Basic API (v2) support API keys". "The Cloud Translation - Advanced API (v3) does not support API keys". v3 uses ADC, service accounts or OAuth. | https://docs.cloud.google.com/translate/docs/authentication |
| Keys in APK | "API keys hardcoded in the source code … are open to interception or theft". "The client should pass requests to the server, which can add the credential". | https://docs.cloud.google.com/docs/authentication/api-keys-best-practices |
| Android key restriction | Works through the `X-Android-Package` and `X-Android-Cert` headers. "Bypassing this restriction is straightforward." A standard key "doesn't authenticate a principal." | https://docs.cloud.google.com/docs/authentication/api-keys |

Conclusion from those sources (derived): a project key inside a public APK lets anyone bill that project. The
documented alternatives are a backend proxy, or each user entering a key from their own Google Cloud project, which
moves both billing and ToS acceptance to the user. Attribution rules apply as in 1.1.

### 1.3 Unofficial translate.google.com endpoints

- `https://translate.google.com/robots.txt`: `Disallow: /translate`, `/translate_a`, `/translate_t`. Only
  `/translate_a/element.js` is allowed (fetched 2026-11-21).
- `https://translate.googleapis.com/robots.txt`: `Disallow: /translate_a/`, `/translate_c`, `/translate_f` (fetched
  2026-11-21).
- The Google ToS (effective 2026-07-30) forbids "using automated means to access content from any of our services in
  violation of the machine-readable instructions on our web pages (for example, robots.txt files that disallow
  crawling, training, or other activities)" and "reverse engineering our services or underlying technology":
  https://policies.google.com/terms
- So the `translate_a/single` endpoints that unofficial libraries use are not permitted.

### 1.4 Other Android-platform hooks (not Google Translate as such)

- `Intent.ACTION_TRANSLATE` (API 29): "Input: getCharSequence(EXTRA_TEXT) is the text to translate. Output: nothing."
  It hands the text to an installed translator app but returns no text, so nothing can be written back into ACBF:
  https://developer.android.com/reference/android/content/Intent
- `android.view.translation.TranslationManager.createOnDeviceTranslator` (API 31): "Creates an on-device Translator
  for natural language translation" through a system translation service. Which devices ship a service, and which
  language pairs they offer, is unverified:
  https://developer.android.com/reference/android/view/translation/TranslationManager

---

## 2. Local on-device AI translation

### 2.1 Gemini Nano via AICore / ML Kit GenAI

| Topic | Facts | Source |
|---|---|---|
| APIs | Prompt API ("Direct model access", Beta), Agentic workflows (Preview), Summarization, Proofreading and Rewriting (Beta), Speech translation (Alpha, audio→text). **No text-translation API.** | https://developers.google.com/ml-kit/genai, https://developers.google.com/ml-kit/genai/prompt/android/get-started |
| Translation | The Prompt API lists "Short translations" as a use case, for example "Translating short messages between a delivery driver and customer". | https://developers.google.com/ml-kit/genai/prompt/android |
| Status | "offered in beta, and is not subject to any SLA or deprecation policy". The docs show `com.google.mlkit:genai-prompt:1.0.0-beta4`. Maven's latest is `1.0.0-beta5` (2026-10-26). | https://developers.google.com/ml-kit/genai/prompt/android, https://dl.google.com/dl/android/maven2/com/google/mlkit/genai-prompt/maven-metadata.xml |
| Requirements | minSdk 26. Input "under 4000 tokens". "not supported on devices with an unlocked bootloader". Inference is foreground only: a foreground service gets `BACKGROUND_USE_BLOCKED`. Per-app `BUSY` quota and a battery quota apply. | https://developers.google.com/ml-kit/genai/prompt/android/get-started, https://developers.google.com/ml-kit/genai |
| Devices | Nano 2/3/4 tiers on named devices (Pixel 9–11, Galaxy S25/S26, some Xiaomi, OPPO, vivo, Honor, Motorola and others). Availability varies with "RAM configuration, OS version, and AICore update status". | https://developers.google.com/ml-kit/genai |
| Size/RAM | AICore manages the model. Google says there is no impact on "your app's disk and runtime memory budget". No size or RAM figures are published. | https://developer.android.com/ai/gemini-nano |
| Languages | Not listed on the current pages. A search snippet of an older beta listed only English and Korean as validated (unverified). Japanese and Italian are unverified. | https://developers.google.com/ml-kit/genai/prompt/android/get-started |
| Terms | "You must be 18 years of age or older". Not allowed in a client "directed towards or is likely to be accessed by individuals under the age of 18". No "Preview"/"Experimental Access" services in production. The Prohibited Use Policy applies. Last updated 2025-05-14. | https://developers.google.com/ml-kit/genai-terms |

### 2.2 On-device LLM runtimes

| Runtime | Licence | Facts | Source |
|---|---|---|---|
| LiteRT-LM | Apache-2.0 | Kotlin API "Stable". CPU, GPU and NPU on Android. Maven `com.google.ai.edge.litertlm:litertlm-android` 0.19.1 (2026-11-05). | https://developers.google.com/edge/litert-lm/overview, https://github.com/google-ai-edge/LiteRT-LM, https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml |
| MediaPipe LLM Inference | — | The Android guide URL now redirects to LiteRT-LM. `com.google.mediapipe:tasks-genai` last released 0.10.35. | https://developers.google.com/edge/mediapipe/solutions/genai/llm_inference/android |
| llama.cpp | MIT | An official Android Kotlin binding example (`examples/llama.android`) loads GGUF from app storage. | https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md |

LiteRT-LM published Android benchmarks (https://developers.google.com/edge/litert-lm/overview):

| Model | File | Device / backend | Decode tok/s | Peak RAM | Model licence |
|---|---|---|---|---|---|
| Gemma 4 E2B | 2.58 GB | S26 Ultra CPU / GPU | 47 / 52 | 1,733 MB / 676 MB | Apache-2.0 (https://gemma.ai/models/gemma-4/model-card/) |
| Gemma 4 E4B | 3.65 GB | S26 Ultra CPU / GPU | 18 / 22 | — | Apache-2.0 |
| Gemma 3 1B | 1.0 GB | S24 Ultra CPU | 33 | — | Gemma Terms |
| Qwen2.5-1.5B | 1.6 GB | S25 Ultra CPU | 34 | — | Apache-2.0 (https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct) |
| Qwen3-0.6B | 0.59 GB | Vivo X300 Pro GPU | 21 | — | Apache-2.0 (https://huggingface.co/Qwen/Qwen3-0.6B) |

- Gemma 4 is "the first in the Gemmaverse to be released under the OSI-approved Apache 2.0 license" (2026-04-02):
  https://opensource.googleblog.com/2026/03/gemma-4-expanding-the-gemmaverse-with-apache-20.html. The model card
  reports "multilingual support in over 140 languages" and "Out-of-the-box support for 35+ languages". It gives no
  text-MT benchmark. E2B has 2.3B effective parameters (5.1B with embeddings) and a 128K context:
  https://gemma.ai/models/gemma-4/model-card/. A llama.cpp GGUF Q4_0 of E2B is 2.84 GB:
  https://huggingface.co/ggml-org/gemma-4-E2B-it-GGUF
- **TranslateGemma** (2026-01-15) was fine-tuned from Gemma 3 in 4B, 12B and 27B sizes and covers 55 languages. The 4B
  model is "Optimized for mobile and edge deployment". On WMT24++, the 12B model beats Gemma 3 27B (MetricX):
  https://blog.google/innovation-and-ai/technology/developers-tools/translategemma/. The 4B bf16 weights are about
  8.6 GB, gated, and licensed `gemma`: https://huggingface.co/google/translategemma-4b-it. A mobile-quantised size was
  not found (unverified).
- **Gemma Terms of Use** (last modified 2026-04-01) cover Gemma 1–3, 3n and TranslateGemma. Gemma 4 has its own
  licence. Redistributors must include the use restrictions "as an enforceable provision in any agreement", ship a
  copy of the terms, and ship a Notice file. "Google reserves the right to restrict (remotely or otherwise) usage":
  https://gemma.ai/resources/terms/. These terms cannot be relicensed as Apache-2.0. Shipping such a model inside the
  APK would bring these obligations along (derived).

### 2.3 Dedicated MT models

| Model | Licence | Size | Quality evidence | Source |
|---|---|---|---|---|
| NLLB-200 distilled 600M | **CC-BY-NC-4.0** | 2.46 GB (fp32 checkpoint) | "a research model and is not released for production deployment". "not intended to be used for document translation". Trained on inputs of ≤512 tokens. | https://huggingface.co/facebook/nllb-200-distilled-600M |
| Opus-MT ja-en (Marian) | The HF card says apache-2.0. The OPUS-MT repo says models are "distributed with a CC-BY 4.0 license" (**conflict**). | ~303 MB (fp32) | Tatoeba BLEU 41.7 (2019 model). | https://huggingface.co/Helsinki-NLP/opus-mt-ja-en, https://github.com/Helsinki-NLP/OPUS-MT-train |
| Opus-MT ja-it | Same conflict. | ~312 MB (fp32) | Tatoeba BLEU 22.8 (2020). | https://huggingface.co/Helsinki-NLP/opus-mt-ja-it |
| Mozilla Firefox Translations (Bergamot/Marian) | **MPL-2.0** ("The model files are distributed under the MPL 2.0 license") | ja→en "Release Android": 44M params, 44 MB. en→it and it→en "Release": 32 MB each. en→ja "Release": 44 MB. | FLORES-200+ COMET22: ja→en 0.862, en→it 0.866, it→en 0.869, en→ja 0.900. zh→en and ko→en are also "Release Android". The registry has no ja→it model, so ja→it would pivot through en (derived). | https://github.com/mozilla/translations, https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/db/models.json |

- Runtimes: Marian is MIT (https://github.com/marian-nmt/marian-dev). ONNX Runtime is MIT
  (https://github.com/microsoft/onnxruntime). bergamot-translator is MPL-2.0 C++
  (https://github.com/mozilla/bergamot-translator). The Opus-MT HF repos ship PyTorch and TF weights only, so ONNX or
  TFLite would need a conversion step (derived from the file lists). No official standalone Android library for
  Bergamot was found (unverified).
- Licence compatibility with an Apache-2.0 app (derived, not legal advice):
  - MIT, Apache-2.0 and CC-BY-4.0 can be distributed alongside the app with attribution.
  - MPL-2.0 is file-level copyleft, so model files stay MPL and the rest of the app is unaffected.
  - CC-BY-NC-4.0 forbids commercial use, so anyone (including forks) could not redistribute it commercially.
  - Gemma Terms add pass-through restrictions.
- **Manga-specific evidence:** none of these engines publishes manga-domain results. The one primary source found,
  Hinami et al., "Towards Fully Automated Manga Translation" (AAAI 2021), frames manga MT as context-aware and
  multimodal. It notes that some balloons "cannot be translated without using context information":
  https://arxiv.org/abs/2012.14271. Sentence-level NMT (ML Kit, Opus-MT, Bergamot) translates each balloon in
  isolation. LLMs can take a whole page as context, and with Gemma 4 or SIWC also the image (derived).

---

## 3. OpenAI "Sign in with ChatGPT" (SIWC)

### 3.1 Existence and announcement

- **It exists.** The DevDay 2026 recap (2026-09-29) says: "Use your allowance across 16 partners including Cognition's
  Devin, Notion, Vercel, T3, OpenClaw, and Dactyl… Eligible OpenAI usage counts toward your plan limits… Plan usage is
  available to Plus and Pro users in participating tools." https://openai.com/index/devday-2026-recap/
- Developer docs: https://developers.openai.com/siwc. Terms: https://openai.com/policies/sign-in-with-chatgpt-terms/
  (effective 2026-11-04). User help:
  https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites
- There are three integration types: website sign-in, ChatGPT-plugin sign-in, and "ChatGPT plan usage in your
  open-source app": https://developers.openai.com/siwc/quickstart

### 3.2 Who can use it

- "Sign in with ChatGPT is currently available to selected commercial partners through a limited trial. ChatGPT plan
  usage is available to all open-source partners and selected private clients."
  https://developers.openai.com/siwc/quickstart
- Open source: no approval step is documented. First sign-in uses `client_id=dynamic_agent_client`, and OpenAI issues
  a per-user `oaiapp_…` client ID. "This direct flow needs neither a client secret nor a partner API key."
  https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- Paid or hosted apps: "If you're interested in offering it in a paid or remotely hosted app, complete the interest
  form." https://developers.openai.com/siwc/token-sharing-open-source. Client-ID requests for commercial partners use
  a waitlist: https://developers.openai.com/siwc/request-client-id
- "Open-source" is not defined in the docs or terms. The DevKit says it is "for developers building open-source apps
  that run on a user's own machine": https://github.com/openai/sign-in-with-chatgpt-devkit
- Eligible end users differ by source:
  - The help centre says "ChatGPT Go, Plus, Pro, and Business".
  - The developer quickstart and DevDay recap say "Plus and Pro".
  - Sources: https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites and
    https://developers.openai.com/siwc/quickstart

### 3.3 Billing to the ChatGPT plan

- Requests "use the included ChatGPT Work and Codex allowance or applicable credits". Users can set a weekly cap per
  app, and "An app limit is a cap - not a separate pool of usage." Credits after the allowance runs out are off by
  default. Nothing falls back to other billing.
  https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites
- On Plus, "the five-hour usage limit is shared across all apps where they use their ChatGPT plan". It does not apply
  to Pro. https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- Inference: `POST https://api.openai.com/v1/responses` with the OAuth access token as Bearer. The model catalogue
  comes from `GET /v1/models`, and the docs' examples use `gpt-6.1-sol` and `gpt-6.2-sol`. "do not point it at
  ChatGPT's backend-api endpoints." https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference
- Preview limits:
  - `store: false` and `stream: true` are required.
  - `temperature`, `top_p`, `max_output_tokens`, `previous_response_id` and others are unsupported.
  - Text, images and files are accepted when the model supports them.
  - Hosted tools (file search, Code Interpreter, image generation) are unsupported.
  - Source: https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations
- Tokens: the access token lasts 1 hour. The refresh token lasts 30 days and rotates on each refresh.
  https://developers.openai.com/siwc/token-sharing-open-source/token-reference

### 3.4 Platforms and flows

- OAuth 2.0 / OIDC with PKCE S256, opened in the system browser at `https://auth.openai.com/api/accounts/authorize`.
  The token endpoint is `https://auth.openai.com/api/accounts/oauth/token`. Scopes: `openid profile email
  offline_access resource.invoke chatgpt.tokens.use.direct`. Resource: `https://api.openai.com/v1`.
  https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- **Redirect: "Use an HTTP loopback callback on 127.0.0.1 … Do not substitute with localhost."** Only the port may
  vary. No custom URI scheme, App Link or device-code option is documented for SIWC.
  https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- Every host needs a stable, opaque `ext_agent_host_id` (`urn:uuid:` or a JWK thumbprint).
  https://developers.openai.com/siwc/token-sharing-open-source
- **No SIWC page mentions Android, iOS or mobile.** The DevKit is a Node.js SDK plus React components, with a macOS
  example app: https://github.com/openai/sign-in-with-chatgpt-devkit. RFC 8252 §7.3 says loopback redirects suit apps
  that can open a loopback port "without needing special permissions (typically, those on desktop operating
  systems)": https://www.rfc-editor.org/rfc/rfc8252#section-7.3
- On Android, see 3.9.
- **DevKit licence:** "Sign-in with ChatGPT DevKit Noncommercial License v1.0". The grant covers use "solely for
  Noncommercial Purposes". It also states: "Independently authored software does not become a Modified Work merely by
  calling, linking to, or communicating with the Work through an interface."
  https://github.com/openai/sign-in-with-chatgpt-devkit/blob/main/LICENSE. Copying DevKit code into an Apache-2.0
  project would conflict with that licence (derived). A Kotlin client written independently against the documented
  HTTP flow would not copy it.

### 3.5 Terms relevant to translation in a third-party app

From https://openai.com/policies/sign-in-with-chatgpt-terms/ (effective 2026-11-04):
- §2.2: "You may only use SIWC to provide the relevant functionality within your app." Translation is not
  restricted by name. OpenAI's own DevKit example (Paste Perfect) offers a "Translate" action:
  https://github.com/openai/sign-in-with-chatgpt-devkit
- §1: "Any persistent storage of Authentication Tokens must be local and under the user's control, not in a remote or
  managed environment."
- §3.1: requests "must originate from the user's local runtime or a remote runtime only that user controls". "Use the
  user's plan only for the application they connected. Do not provide general-purpose API access for other tools".
  "Users must be able to use their ChatGPT plan through SIWC without paying you". You must not enable "Using one
  user's subscription to fulfill another user's requests". Background use needs "express consent".
- §4: no "personal information of children under 13". No altering or reverse engineering of "the SIWC software".
  The Usage Policies apply (effective 2026-11-20), and they bar "attempts to infringe on intellectual property rights
  of others": https://openai.com/policies/usage-policies/
- The Terms of Use incorporated by SIWC give users ownership of Output and forbid sharing account credentials:
  https://openai.com/policies/row-terms-of-use/. EEA users fall under the EU version (not checked).
- UI/UX duties: a "Continue with ChatGPT" button with approved branding, a first-run "You're using your ChatGPT plan"
  modal, a "Using ChatGPT plan" indicator, and a "Manage usage" link:
  https://developers.openai.com/siwc/ui-ux-guidelines

### 3.6 Open-source app without secrets

- Yes for the OSS flow: "No client secret is required" at token exchange, and no partner key either. Tokens are per
  user and live on the user's device. https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- OpenAI does not notify apps when a user disconnects. Apps detect it through refresh or request errors.
  https://developers.openai.com/siwc/token-sharing-open-source/errors-and-recovery

### 3.7 Credentials: what the app holds

- The user authenticates and consents in the system browser on `auth.openai.com`. The app receives an authorization
  code at its loopback callback and exchanges it for `access_token`, `refresh_token` and `id_token`:
  https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- SIWC Terms §1: "Do not ask users for their ChatGPT passwords or session cookies".
  https://openai.com/policies/sign-in-with-chatgpt-terms/
- Plan usage "doesn't give the app access to your conversations or memories, and doesn't share an API key".
  https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites
- The tokens are bearer credentials for the user's plan. OpenAI's guidance:
  - Keep them out of "browser storage, source control, logs, analytics, and support transcripts".
  - "Never put access or refresh tokens in URLs".
  - Sign-out revokes the refresh token at the `revocation_endpoint`.
  - Source: https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- Lifetimes: the access token lasts 3,600 s. The refresh token lasts 30 days and rotates, with "no fixed limit" on
  successive replacements. The token response also carries `earliest_refresh_at`.
  https://developers.openai.com/siwc/token-sharing-open-source/token-reference

### 3.8 Models and limits per plan

- The model list is per account, from `GET /v1/models`. The docs give no fixed list for SIWC:
  https://developers.openai.com/siwc/token-sharing-open-source/models-and-inference
- SIWC draws on "the included ChatGPT Work and Codex allowance":
  https://help.openai.com/en/articles/20001542-using-your-chatgpt-plan-in-other-apps-and-sites
- The published Work/Codex allowances by plan (https://learn.chatgpt.com/codex/pricing):

  | Plan | Price | Models (Work/Codex) | Limits |
  |---|---|---|---|
  | Free, Go | $0, $8 | "GPT-6 Luna at Standard speed in the desktop app, subject to rollout" | Not published |
  | Plus | $20 | GPT-6.2 Astra/Sol, GPT-6.1 Sol/Terra, GPT-6 Luna and others | Per 5 h: GPT-6.1 Sol 15–160 and GPT-6 Luna 350–3,000 "local messages", plus a weekly limit |
  | Pro | $100 / $200 / $500 | Plus models; Ultrafast only on $500 | "no five-hour usage limit"; weekly allowance applies |
  | Business | $20/user | GPT-6.2 and GPT-6.1 Terra | Same 5-hour table as Plus for Standard seats |

- Other plan sources: https://help.openai.com/en/articles/20001516-managing-usage-with-gpt-6-astra-in-work-and-codex.
  On Plus the 5-hour window is shared across all SIWC apps:
  https://developers.openai.com/siwc/token-sharing-open-source/profiles-and-sessions
- How a "message" maps to a short translation request is not documented (unverified).
- Eligibility conflict: the help centre lists Go, Plus, Pro and Business for plan usage, while the quickstart and
  DevDay recap say Plus and Pro (see 3.2). A Free user would get `subscription_sharing_user_not_eligible` (403)
  (derived from https://developers.openai.com/siwc/token-sharing-open-source/errors-and-recovery).

### 3.9 SIWC from native Android

- **No official statement either way.** No SIWC page, the SIWC Terms, nor the DevKit mentions Android, iOS or mobile.
  The only documented redirect is `http://127.0.0.1:<port>/auth/callback`: "Do not substitute with localhost". No
  custom scheme, App Link or device-code flow is documented for SIWC:
  https://developers.openai.com/siwc/token-sharing-open-source/sign-in
- Codex has a device-code login (`codex login --device-auth`, beta), but that is Codex's own client, not a
  documented SIWC flow: https://learn.chatgpt.com/docs/auth
- RFC 8252 §7.3 describes loopback redirects for apps that can open a loopback port "without needing special
  permissions (typically, those on desktop operating systems)": https://www.rfc-editor.org/rfc/rfc8252#section-7.3
- Third-party evidence that it works on Android (secondary, not OpenAI):
  - **AnythingLLM mobile** (open source, merged 2026-10-02): a native `LoopbackAuthModule` "listens on 127.0.0.1
    with an OS-assigned port for the length of one sign-in, opens a Custom Tab (Android)". It reports: "Android 15+
    won't let us bring the app forward, so the callback page has a 'Return to AnythingLLM' link".
    https://github.com/Mintplex-Labs/anythingllm-mobile/pull/121
  - **Freedom Browser Android** (merged 2026-11-20): binds `127.0.0.1:1455` and opens the authorize page in a Custom
    Tab with `dynamic_agent_client`, `ext_agent_host_id=urn:uuid:<installation id>` and the
    `chatgpt.tokens.use.direct` scope, then calls the Responses API (`gpt-6.1-sol`).
    https://github.com/solardev-xyz/freedom-browser-android/pull/607
- Derived from the above, not tested here:
  - The listener must stay alive while the user is in the Custom Tab.
  - A browser on the same device reaches the app's `127.0.0.1` socket.
  - Returning to the app after the callback needs a separate mechanism.
- Unverified: whether OpenAI will treat Android clients as eligible "open-source and locally hosted apps", and
  whether it may block them.
- **Separate plugin APK and "the application they connected":**
  - The Terms do not define "application" or address plugins or extensions. The relevant clauses: §1 "Use your
    app's own name during sign-in"; §3.1 "Use the user's plan only for the application they connected. Do not
    provide general-purpose API access for other tools or unrelated requests"; §2.2 "only … to provide the relevant
    functionality within your app".
  - In the dynamic flow, the user names the agent (`agent_name_hint` is "display metadata, not identity"). Each
    issued `client_id` is bound to the user and workspace, not to an Android package (derived from
    https://developers.openai.com/siwc/token-sharing-open-source).
  - Whether a translation or OCR plugin APK sharing Kumiyomi's tokens, or registering its own client, is "the
    connected application" is **unverified**. That needs OpenAI's confirmation.

### 3.10 Nearby options

| Option | What it allows | Source |
|---|---|---|
| OpenAI API (user's own key) | Pay per token. Examples per 1M tokens: `gpt-6-luna` $0.10 in / $0.50 out, `gpt-5.4-nano` $0.20 / $1.25, `gpt-6.1-sol` $2 / $10. No free API tier was found. OpenAI: "Never deploy your key in client-side environments like browsers or mobile apps". That warning covers a developer's own key. No official guidance was found on users entering their own key (unverified). | https://developers.openai.com/api/docs/pricing, https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety |
| Codex "Sign in with ChatGPT" | Covers Codex clients only (CLI, IDE, desktop, cloud). Credentials sit in `~/.codex/auth.json` or the keyring. The docs state no reuse by third parties. SIWC Terms §1 require tokens "only through OpenAI's supported sign-in flow". | https://learn.chatgpt.com/docs/auth |
| Codex app-server | A local process that can run SIWC tokens through stdio. Desktop-oriented. | https://developers.openai.com/siwc/token-sharing-open-source/codex-app-server |
| Apps SDK / ChatGPT plugins | Builds apps that run *inside ChatGPT* (MCP servers). Does not put inference inside Kumiyomi. | https://developers.openai.com/plugins |

---

## 4. Other free or low-cost paths

| Path | Facts | Source |
|---|---|---|
| DeepL API Free | 500,000 characters a month (support centre, via search snippet; the page refused automated fetch). Uses the `DeepL-Auth-Key` header, `api-free.deepl.com`, and keys ending `:fx`. "You should not use an API key in publicly-distributed code… Do not use it in client-side code." A request is capped at 128 KiB. Whether texts sent to API Free are used for training is unverified. DeepL's *Free Services* terms (Translator, not the API) allow training use. | https://support.deepl.com/hc/en-us/articles/360021200939-DeepL-API-Free, https://developers.deepl.com/docs/getting-started/auth, https://developers.deepl.com/docs/resources/usage-limits, https://www.deepl.com/en/terms-of-use |
| LibreTranslate (self-hosted) | AGPL-3.0 server, "entirely self-hosted", engine is Argos Translate (MIT). Argos has ja↔en, en↔it, zh↔en and ko↔en packages, so ja→it would pivot (derived). The Argos model licences and quality are unverified. The AGPL binds the server, not an HTTP client (derived). | https://github.com/LibreTranslate/LibreTranslate, https://github.com/argosopentech/argos-translate, https://github.com/argosopentech/argospm-index |
| ACBF-inator server | The README says "Status: planning and first proofs of concept… no production build yet". A server (queue, publishing ACBF, adapters for Komga, Kavita and others) is listed under "Long-term architecture". Optional SIWC for "locally run OSS" is planned. Its SIWC notes say desktop, Android and server are "distinct hosts" and tokens should not be copied between them. SIWC Terms §3.1 limit a server to "a remote runtime only that user controls" and forbid serving other users from one subscription. | https://github.com/francescodifilippo/ACBF-inator, https://github.com/francescodifilippo/ACBF-inator/blob/main/docs/SIWC_INTEGRATION.md |
| Gemini API (user's own key) | Free tier on Flash and Flash-Lite models, but free-tier content is "Used to improve our products". Paid Flash-Lite starts at $0.10 / $0.40 per 1M tokens. The terms forbid apps "likely to be accessed by individuals under the age of 18". "You may use only Paid Services when making API Clients available to users in the European Economic Area, Switzerland, or the United Kingdom". | https://aistudio.google.com/docs/pricing, https://aistudio.google.com/docs/terms |
| Cloud Translation (user's own key/project) | See 1.2. The free 500,000 characters a month apply per user project. | https://cloud.google.com/translate/pricing |

---

## 5. SIWC vision and on-device OCR

Target task for a future OCR plugin: take a comic page image, return each balloon's text, its polygon in image pixels
(ACBF `points`), and the reading order.

### 5.1 Images through the SIWC route

- Inputs: "Text, images, and files are supported when the selected model accepts them. Audio/video input, the Files
  upload API, and the transcription API are not supported by this flow."
  https://developers.openai.com/siwc/token-sharing-open-source/preview-limitations. Images therefore go inline,
  base64 or URL (derived).
- Structured output (`text.format` JSON schema) is not on the list of unsupported fields. Whether it works on the
  SIWC route is unverified.
- Image limits (https://developers.openai.com/api/docs/guides/images-vision):
  - `detail` can be `low`, `high`, `original` or `auto`. For "optical character recognition (OCR) … or computer use,
    use `"detail": "original"` when supported".
  - For `gpt-6-astra` and `gpt-5.6-*`, `original` keeps the image's dimensions up to 65,535 px. More than 30,000
    patches per image is rejected.
  - "For coordinate-sensitive tasks, resize images to fit those limits before sending them and map returned
    coordinates back to the original image."
  - The `gpt-6.1-sol` / `gpt-6.2-sol` models used in the SIWC examples are not in the sizing table, so their
    behaviour is unverified.
- Documented limitations relevant to manga (same page):
  - "may not perform optimally when handling images with text of non-Latin alphabets, such as Japanese or Korean"
  - "struggles with tasks requiring precise spatial localization"
  - "may misinterpret rotated or upside-down text"
  - "Enlarge text within the image to improve readability"
- **Polygons and reading order:** the API returns only what the model writes. No OCR or layout endpoint exists on
  this route; hosted tools are unsupported (3.3). The guide gives no accuracy figures for coordinates, Japanese
  vertical text or reading order. Quality for balloon polygons and order is **unverified** and would need a benchmark
  on real pages.
- Cost and limits: images count as input tokens ("images count as tokens"). Under SIWC they draw on the plan
  allowance in 3.8. How many page images fit in a Plus 5-hour window is not published (unverified).
- Terms: the Usage Policies bar "attempts to infringe on intellectual property rights of others":
  https://openai.com/policies/usage-policies/. The SIWC Terms forbid fulfilling other users' requests (3.5). This
  matters if OCR results are shared.

### 5.2 On-device OCR on Android

| Option | Japanese / vertical | Output | Size | Licence | Manga evidence | Source |
|---|---|---|---|---|---|---|
| ML Kit Text Recognition v2 | Japanese script listed (also Chinese, Korean, Latin, Devanagari). Vertical text is not mentioned. | Blocks, lines, elements, symbols, with bounding boxes, corner points, rotation and confidence | Bundled: "About 4 MB size increase per script per architecture". Unbundled (Play services): about 260 KB. `com.google.mlkit:text-recognition-japanese:16.0.1`, last updated 2024-08-07. minSdk 23. | Proprietary, under the ML Kit / Google APIs terms (see 1.1) | None published. "Ideally, each character should be at least 16x16 pixels." | https://developers.google.com/ml-kit/vision/text-recognition/v2, https://developers.google.com/ml-kit/vision/text-recognition/v2/android |
| PaddleOCR PP-OCRv5 mobile | Supports "Simplified Chinese, Chinese Pinyin, Traditional Chinese, English, and Japanese". Vertical-text score 0.8089 for mobile rec (0.9314 for server). | Detection boxes plus text | det 4.7 MB, rec 16.5 MB (server rec 84.4 MB) | Apache-2.0 | Japanese benchmark: det 0.727, rec 0.7577 (mobile). Not manga-specific. | https://www.paddleocr.ai/latest/en/version3.x/algorithm/PP-OCRv5/PP-OCRv5.html, https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det, https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_rec |
| — Android path | Official Paddle Lite demo (`PaddleX-Lite-Deploy/ocr/android`), NDK build, PP-OCRv5_mobile on CPU | | | | | https://paddlepaddle.github.io/PaddleOCR/main/en/version3.x/deployment/on_device_deployment.html |
| Tesseract | `jpn_vert`, `chi_*_vert` and `kor_vert` models exist | Boxes plus text | `jpn_vert` 14.3 MB (tessdata_best) | Apache-2.0 | None found | https://github.com/tesseract-ocr/tessdata_best, https://github.com/tesseract-ocr/tesseract |
| manga-ocr | Built for manga: "both vertical and horizontal text", "text with furigana", "text overlaid on images". Japanese only. | Text only, for one cropped balloon ("multi-line text in a single forward pass"). **No detection or polygons.** | 444 MB (PyTorch checkpoint). An Android port is not official (unverified). | Apache-2.0 (code and weights) | Author's claims only. "it might even 'dream up' some realistically looking sentences" when there is no text. | https://github.com/kha-white/manga-ocr, https://huggingface.co/kha-white/manga-ocr-base |
| comic-text-detector (used by mokuro) | Manga text-block detection | Text masks and boxes | Not checked | **GPL-3.0** (mokuro also GPL-3.0) | Used in mokuro's manga pipeline | https://github.com/dmMaze/comic-text-detector, https://github.com/kha-white/mokuro |
| Surya | OCR plus layout with `polygon`, `bbox` and `reading_order`. A Japanese form example is shown. | Structured blocks | 689M-parameter VLM; impractical on a phone (derived) | Code Apache-2.0. Weights under a "modified AI Pubs Open Rail-M license (free for research, personal use, and startups under $5M funding/revenue)" | Documents, not manga | https://github.com/datalab-to/surya |
| On-device VLM (Gemini Nano Prompt API, Gemma 4 E2B via LiteRT-LM) | Image input supported (Prompt API: "up to 10 images"). Gemma 4 is multimodal. | Whatever the model writes | See 2.1 and 2.2 | See 2.1 and 2.2 | No OCR or localisation benchmark found | https://developers.google.com/ml-kit/genai/prompt/android/get-started, https://gemma.ai/models/gemma-4/model-card/ |

Notes (derived):
- None of these returns balloon polygons and reading order in one step. ACBF `text-area` output needs three parts:
  balloon detection, text recognition, and an ordering rule. ACBF has no order attribute, so order is document order
  (see `reader-plugin-foundations.md`).
- ML Kit and PaddleOCR return line or block boxes, not balloon shapes. manga-ocr needs crops from a detector.
- No primary source benchmarks any of these on manga pages. ACBF-inator's README plans that benchmark:
  https://github.com/francescodifilippo/ACBF-inator

---

## Open questions for design

1. **Who is the end user?** A manga reader is plausibly "likely to be accessed by individuals under the age of 18".
   That would rule out ML Kit GenAI and the Gemini API under their terms. Does that eliminate Gemini Nano outright?
2. **Proprietary SDKs:** should ML Kit Translation (closed binary, Play-services dependencies, attribution and
   disclaimer duties) live behind a build flavour, as Firebase does, or in a separate plugin APK?
3. **Attribution for stored output:** how would "powered by Google Translate" and the disclaimer travel with a
   persisted ACBF layer, including when the file is shared outside Kumiyomi?
4. **ja→it quality:** every sentence-level engine found (ML Kit, Bergamot, Argos) pivots ja→it through English. Is
   that acceptable, or does Italian output require an LLM engine?
5. **Context:** should the plugin translate balloon by balloon (NMT) or a whole page per request (LLM, optionally with
   the page image)? This affects prompt size (<4,000 tokens on Gemini Nano) and how ACBF reading order is used.
6. **Model delivery:** ship weights in the APK, or download them on demand (ML Kit style)? Who hosts them (Hugging
   Face, Mozilla GCS, own server), and how are licence and NOTICE files shown for MPL-2.0, CC-BY or Apache-2.0
   weights?
7. **Excluded licences:** are CC-BY-NC weights (NLLB) and Gemma-Terms weights (TranslateGemma, Gemma 3/3n) out of
   bounds, even as optional user downloads?
8. **SIWC on Android:** third-party apps already do loopback plus Custom Tab, but OpenAI has made no statement.
   Should Kumiyomi ask OpenAI to confirm before building on it? How should the app handle the Android 15+ "return to
   app" problem and the listener's lifetime?
9. **SIWC and plugins:** if translation and OCR are separate plugin APKs, are they still "the application they
   connected"? Should there be one SIWC client owned by the host app, with plugins calling through it, or one client
   per plugin? Which component holds the tokens, given SIWC Terms §1 and §3.1 and the in-process extension model in
   `reader-plugin-foundations.md`?
10. **Sharing outputs:** if a SIWC-translated ACBF layer is later shared or served by an ACBF-inator server to other
    people, could that count as "using one user's subscription to fulfill another user's requests"? Needs reading
    beyond the terms text.
11. **Bring-your-own-key engines** (Cloud Translation v2, DeepL, OpenAI API, Gemini): is a user-entered key stored on
    the device acceptable, given that each vendor's warnings are worded for developer keys?
12. **Engine abstraction:** which features differ per engine and need to be part of the plugin contract? Candidates:
    language-pair discovery, offline status, quotas and usage-limit errors, and streaming.
13. **SIWC eligibility:** the help centre lists Go/Plus/Pro/Business, but the docs say Plus/Pro. What does the plugin
    show to Free users, or to users who hit `subscription_sharing_usage_limit_exceeded`?
14. **SIWC for OCR:** OpenAI documents weak Japanese text reading and weak spatial localisation. Is a benchmark on
    real manga pages (text, polygons, order) a prerequisite? Which `detail` level, and how many images per Plus
    window?
15. **Hybrid OCR:** should detection and polygons come from on-device code (PaddleOCR, ML Kit), with SIWC doing only
    recognition, correction or ordering of crops? Or should SIWC do everything from the full page?
16. **OCR licences:** are GPL-3.0 manga detectors (comic-text-detector) and restricted-weight models (Surya) out of
    bounds for an Apache-2.0 plugin? That would leave ML Kit (proprietary), PaddleOCR and Tesseract (Apache-2.0)
    plus manga-ocr (Apache-2.0, recogniser only).
