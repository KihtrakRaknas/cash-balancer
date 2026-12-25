# Engineering Design Document: Reliable On-Device Receipt Scanning

| Field | Value |
|---|---|
| **Component** | `ReceiptScannerKit` (On-Device Capture, OCR, Semantic Parsing & Reconciliation) |
| **Status** | Proposed Engineering Design v0.1 |
| **Covers Requirements** | `REC-01`, `REC-02`, `REC-05`, `REC-06`, `AT-01`, `AT-10` |
| **Hard Constraints** | 100% on-device execution; \$0 per-scan cloud AI cost; offline-capable; deterministic `Int64` minor-unit accounting; graceful fallback when on-device LLM is unavailable |

---

## 1. Executive Summary: How We Achieve High Reliability

Naive receipt scanners fail when they either rely purely on rigid regexes (which break on messy restaurant modifiers and varied layouts) **or** ask a small vision/language model to read an entire receipt end-to-end (which hallucinates digits, drifts on arithmetic, and hits on-device token ceilings).

To make on-device extraction **dependably accurate** across crumpled thermal paper, 50-item grocery runs, handwritten restaurant tips, and older non-AI phones, we separate concerns across **four invariant responsibilities**:

1. **Vision Owns Geometry & Digits:** `VisionKit` de-warps perspective and enhances contrast; Apple `Vision` (`RecognizeDocumentsRequest` on iOS 26+, falling back to `VNRecognizeTextRequest`) extracts high-resolution character tokens, bounding boxes, and top-3 character hypotheses.
2. **Deterministic Code Owns Coordinates & Cents:** A local spatial clustering and currency tokenizer aligns tilted rows, stitches multi-page scans, strips obvious trap zones, and parses prices into exact `Int64` minor units (cents) tagged with stable line IDs (`L01`, `L02`, …).
3. **On-Device LLM Owns Semantics (When Available):** Apple's `FoundationModels` (`SystemLanguageModel` with `@Generable` constrained decoding) classifies tagged lines (`item`, `modifier`, `tax`, `tip`, `discount`, `ignored`), merges multi-line descriptions, and cleans display names—**grounded strictly against Vision line IDs** so it cannot invent prices, and chunked so it never overflows the 4,096-token context window.
4. **Reconciliation Solver + Crop-Anchored UI Close the Last Mile:** An integer-cent accounting solver verifies $\text{Items} + \text{Adjustments} = \text{Total}$, auto-repairs single-fault errors (such as tip-suggestion tables or inclusive modifiers), and drives a **sub-5-second human review UI** that renders inline zoomed image crops directly beside any low-confidence or unreconciled row.

### Target Service-Level Objectives (SLOs)
| Metric | Target | Notes |
|---|---|---|
| **Zero-Edit Reconciliation Rate** | $\ge 85\%$ on clean thermal/digital receipts | $\text{Items} + \text{Tax/Tip/Fees} - \text{Discounts} == \text{Total}$ with 0 user edits |
| **Assisted Completion Time** | $< 8\text{ s}$ median (scan to saved items) | Including human review/fix on flagged rows |
| **End-to-End Pipeline Latency** | P50 $< 1.2\text{ s}$, P95 $< 2.8\text{ s}$ | Measured per single-page scan on iPhone 15 Pro or newer |
| **Peak Memory Footprint** | $< 120\text{ MB}$ transient | Sequential page processing; immediate `CGImage` release |
| **Bundled Binary Size Overhead** | $\approx 0\text{ MB}$ ML weights | Uses OS-resident `Vision` and `FoundationModels` weights |
| **External Network Egress** | $0\text{ bytes}$ | Satisfies `REC-02` privacy and zero marginal cloud cost |

---

## 2. Failure Mode Catalog (What Breaks in Production)

Every stage in our pipeline exists to neutralize a specific real-world failure mode:

| # | Failure Mode | Real-World Trigger | Architectural Countermeasure |
|---|---|---|---|
| **FM-1** | **Row Misalignment ("Price Shift")** | Slight paper curl or $3^\circ$ camera tilt makes left-column item Y-coordinates drift from right-column price Y-coordinates, pairing Item $i$ with Item $i+1$'s price. | Perspective de-warp at capture + **RANSAC baseline slope estimation** before scanline row clustering (Stage 2). |
| **FM-2** | **Multi-Line Qty & Modifiers** | `2 @ $4.50` on line 1 and `Iced Matcha  $9.00` on line 2; or indented `+ Extra Shot  $1.50` / informational `Medium Rare`. | Spatial indentation signals + `@Generable` parent-line attachment + **inclusive-modifier subset-sum check** (Stages 3–5). |
| **FM-3** | **Tip-Suggestion & Savings Traps** | Footer prints `"18%: $7.20 | 20%: $8.00 | 22%: $8.80"` or `"YOU SAVED $11.40!"`, tricking parsers into adding fake charges/discounts. | Trap-zone lexical filter + post-parse reconciliation exclusion pass (Stages 3 & 5). |
| **FM-4** | **4,096-Token Context Overflow** | On-device `SystemLanguageModel` enforces a hard **4,096-token budget** (instructions + `@Generable` schema + prompt + output; Apple TN3193). A 55-item Costco receipt overflows if sent raw. | Compact `Lxx` line encoding (~12 tokens/line) + **25-line sliding-window sessions** for long receipts (Stage 4). |
| **FM-5** | **LLM Digit Hallucination** | ~3B on-device models occasionally mutate `$14.80` $\rightarrow$ `$14.00` or fabricate an item to make numbers look neat. | **Line-ID grounding check**: LLM references `sourceLineIds`; deterministic validator pulls `amountCents` from Vision tokens (Stage 4). |
| **FM-6** | **Handwritten or Missing Tip** | Restaurant customer copy has a handwritten tip/total or blank tip line (`Tip: ____`) settled later on card. | Detect blank/handwritten summary discrepancy, isolate suspect crop, and show one-tap `% / $ Tip` quick entry in Review UI (Stage 6). |
| **FM-7** | **Multi-Page Overlap Duplicates** | Tall receipts scanned in 2–3 overlapping frames repeat 3–6 items across page boundaries. | Longest-contiguous-shingle overlap stitcher across adjacent pages before parsing (Stage 1). |
| **FM-8** | **Model Unavailability (`REC-02`)** | Pre-A17 Pro hardware, Apple Intelligence disabled, `.modelNotReady` download state, regional holds (EU/China), or thermal throttling. | **Tier 2 Deterministic Grammar Parser** shares Stages 1–3 & 5, delivering full OCR + itemization without any LLM (Section 3.2). |

---

## 3. System Architecture & Graceful Fallback Ladder

### 3.1 End-to-End Pipeline

```mermaid
flowchart TD
    subgraph S1["Stage 1: Capture & Image Normalization"]
        A1["Camera Scan\n(VNDocumentCameraViewController)"] --> N1["De-warp, Contrast Normalize\n& Downscale (max 2560px long edge)"]
        A2["Photo Library / Screenshot\n(PhotosPicker)"] --> N2["VNDetectDocumentSegmentationRequest\n+ CIPerspectiveCorrection"]
        N2 --> N1
        N1 --> ST["Multi-Page Overlap Deduplicator\n(Shingle Sequence Stitcher)"]
    end

    subgraph S2["Stage 2: Spatial & Tabular Vision OCR"]
        ST --> V1{"iOS 26+ Available?"}
        V1 -- "Yes" --> V2["RecognizeDocumentsRequest\n(Tables, Lines, Polygons, Confidence)"]
        V1 -- "No" --> V3["VNRecognizeTextRequest (.accurate)\n(topCandidates(3), Bounding Boxes)"]
        V2 --> R1["RANSAC Skew Compensation &\nPhysical Scanline Row Clustering"]
        V3 --> R1
    end

    subgraph S3["Stage 3: Deterministic Pre-Parser"]
        R1 --> P1["Currency Minor-Unit Tokenizer (Int64 cents)\nQty/Weight Regex + Trap-Zone Tagging\nAssign Stable IDs (L01..Lnn)"]
    end

    subgraph S4["Stage 4: Semantic Structuring (Tiered)"]
        P1 --> M1{"SystemLanguageModel\n.default.availability == .available?"}
        M1 -- "Yes (Tier 1)" --> L1["Chunked LanguageModelSession\n(@Generable Guided Classification)\n+ Source-Line Grounding Validator"]
        M1 -- "No / Error (Tier 2)" --> L2["Deterministic Heuristic FSM Parser\n(Section Anchors + Price-Right Rule)"]
    end

    subgraph S5["Stage 5: Financial Reconciliation Solver"]
        L1 --> C1["Integer-Cent Identity Check &\n4 Self-Healing Repair Passes"]
        L2 --> C1
        C1 --> C2["Per-Field Confidence Scoring &\nCrop-Region Attachment"]
    end

    C2 --> UI["Extraction Review UI (REC-01)\nInline Zoomed Line Crops + Quick Fix"]
```

### 3.2 Three-Tier Capability & Fallback Ladder (`REC-02`)

> [!IMPORTANT]
> Under `REC-02`, the app must never block receipt creation or call a paid cloud API when the on-device LLM is unavailable. Every tier outputs the exact same `ExtractedReceiptDraft` struct.

| Tier | Runtime Condition | Active Engines | Expected Quality |
|---|---|---|---|
| **Tier 1: Hybrid Vision + On-Device LLM** | iOS 26+, Apple Intelligence eligible & enabled (`SystemLanguageModel.default.availability == .available`) | VisionKit + `RecognizeDocumentsRequest` + Deterministic Pre-Parser + `FoundationModels` (`@Generable`) + Reconciliation Solver | Highest semantic accuracy on messy abbreviations, multi-line modifiers, item-specific discounts, and unusual fee labels. |
| **Tier 2: Vision + Deterministic Heuristic Parser** | Older iPhones, Apple Intelligence off, `.modelNotReady`, unsupported region/language, or LLM timeout/context error | VisionKit + `RecognizeDocumentsRequest` (or `VNRecognizeTextRequest` on iOS <26) + Deterministic FSM Grammar + Reconciliation Solver | High accuracy on standard two-column receipts (grocery, retail, fast-casual); modifiers or cryptic fees may require 1–2 taps in Review UI. |
| **Tier 3: Crop-Assisted / Manual Quick Entry** | Extreme thermal fade (0 readable prices), camera denied, or no photo available | Manual item list editor (+ optional photo viewer if an image exists) | Always 100% functional; zero dependency on OCR or ML. |

> [!NOTE]
> **Policy on Apple Private Cloud Compute (`PrivateCloudComputeLanguageModel`, iOS 27+):** WWDC26 added free PCC inference for qualifying small apps, but PCC requires network connectivity and sends prompt text off-device to Apple silicon servers. To uphold `REC-02` strictly (*local processing, zero external transmission, works offline in basement restaurants*), `ReceiptScannerKit` uses **strictly on-device `SystemLanguageModel.default`** and falls back directly to Tier 2—never routing receipt data off-device.

---

## 4. Stage-by-Stage Engineering Specification

### 4.1 Stage 1: Capture, Import & Multi-Page Stitching

1. **Camera Capture (`VNDocumentCameraViewController`):**
   - Automatically detects receipt edges in real time, applies perspective correction, removes shadows, and supports **multi-page scanning** in one session for long receipts.
   - Instruct users on long receipts (>30 cm) to capture 2–3 overlapping sections rather than backing up 1 meter (backing up drops text height below ~14 px per line, degrading decimal-point legibility).
2. **Photo Library / Digital Screenshot Import (`PhotosPicker`):**
   - Digital receipts (UberEats, DoorDash, Instacart, Target app screenshots) have aspect ratio $> 2.2$ and flat digital backgrounds (`skip de-warp`).
   - Physical camera-roll photos run `VNDetectDocumentSegmentationRequest` to find the 4 corner points; if confidence $\ge 0.65$, apply `CIPerspectiveCorrection`, followed by luminance normalization (`CIColorControls` contrast `1.15`, saturation `0.0`) to sharpen faded thermal ink.
3. **Resolution & Memory Guardrails:**
   - Cap image long edge at `2560 px` (or `4096 px` for ultra-tall screenshots split into vertical tiles with `15%` overlap). Process pages **sequentially** inside an `autoreleasepool`, retaining only compressed JPEG crops (`0.75` quality) in the app's temporary cache directory (`FileManager.default.temporaryDirectory`) and deleting them as soon as the draft is saved or discarded (unless optional photo attachment is later approved).
4. **Multi-Page Overlap Stitcher:**
   - After Stage 2 extracts ordered rows per page, compare the last $K = 12$ rows of Page $p$ against the first $K = 12$ rows of Page $p+1$.
   - Represent each row by a normalized fingerprint `(alphanumericSlug, priceCentsOption)`. Find the longest contiguous match (allowing edit distance $\le 2$ on text slugs when `priceCents` matches) of length $\ge 2$ (or $\ge 1$ unique item+price pair) and drop the duplicate prefix from Page $p+1$.

### 4.2 Stage 2: Spatial & Tabular OCR + Scanline Clustering

1. **Primary OCR (`RecognizeDocumentsRequest`, iOS 26+):**
   - Execute `RecognizeDocumentsRequest` on the normalized `CGImage`.
   - Extract `DocumentObservation.Container.Table` cells when Vision detects an item/price table, **and** retain line/word observations with bounding polygons and confidence scores.
2. **Fallback OCR (`VNRecognizeTextRequest`, iOS <26):**
   - Configure `recognitionLevel = .accurate`, `usesLanguageCorrection = false` (critical so Vision does not "autocorrect" SKU codes or prices like `14.50` into words), and `minimumTextHeight = 0.008`.
   - Request `observation.topCandidates(3)` for every numeric/price-like bounding box—storing runner-up candidates (e.g., `["18.99", "13.99"]`) for Stage 5's single-digit repair pass.
3. **RANSAC Baseline De-Skew & Scanline Clustering (Solving FM-1):**
   - Even after perspective correction, curled receipts exhibit local tilt angle $\theta \in [-5^\circ, +5^\circ]$.
   - Compute word-box baseline vectors from multi-word observations; take the median slope $\hat{\theta}$ across nearby vertical bands.
   - Project each observation's centroid $(x, y)$ onto skew-corrected vertical coordinate:
     $$y' = y \cos\hat{\theta} - x \sin\hat{\theta}$$
   - Group observations into the same **physical scanline** when their vertical intervals on $y'$ overlap by $\ge 55\%$ of the smaller box's height, then sort left-to-right by $x'$.
   - Store the union bounding box `CGRect` (normalized `[0, 1]` in dewarped page space + `pageIndex`) on every physical scanline.

### 4.3 Stage 3: Deterministic Pre-Parser & Currency Tokenizer

Before touching any LLM or heuristic classifier, deterministic Swift code annotates every physical scanline `L01..Lnn`:

1. **Exact Minor-Unit Currency Extraction (`Int64` cents):**
   - Match right-column monetary tokens (`xMax > 0.55` or right-most token on line):
     - Standard: `\$?\s*(\d{1,5})[.,](\d{2})`
     - Negative / Discount formats: `-\$?1.50`, `\$?1.50-`, `(\$?1.50)` $\rightarrow -150$ cents.
     - Tax-flag suffixes common on US retail/grocery receipts: `12.99 T`, `6.49 F`, `3.99 N`, `8.00 A`, `4.25 *` $\rightarrow$ capture `taxFlag: "T"` separately from `1299` cents.
2. **Quantity & Weight Expressions:**
   - Detect `(\d+)\s*[@xX]\s*\$?(\d+\.\d{2})` (e.g., `3 @ 2.50`) and `(\d+\.\d+)\s*(lb|kg|oz)\s*@\s*\$?(\d+\.\d{2})` so multi-line grocery items link cleanly to the adjacent extended-price line.
3. **Trap-Zone Pre-Tagging (Solving FM-3):**
   - Deterministically tag lines matching high-precision non-charge patterns as `trapCandidate = true`:
     - Percentage-to-dollar tip tables (lines containing $\ge 2$ `%` signs or matching `(15|18|20|22|25)\s*%.*\$?\d+\.\d{2}` under a `"Suggested"` / `"Gratuity Guide"` header).
     - Payment tender & metadata (`VISA`, `MASTERCARD`, `AMEX`, `AUTH CODE`, `AID:`, `APPROVAL`, `CHANGE DUE`, `CASH TENDERED`, `BALANCE DUE 0.00`).
     - Loyalty marketing (`YOU SAVED`, `TOTAL SAVINGS`, `POINTS EARNED`).
     - Dates, timestamps, phone numbers, store/register/cashier numbers (`REG #04`, `TRN 9981`).
4. **Coarse Zone Detection:**
   - Partition scanlines into `HEADER` (above first priced item), `BODY` (first priced item through last item above `SUBTOTAL`/`TAX`/`TOTAL`), `SUMMARY` (`SUBTOTAL` through final `TOTAL`), and `FOOTER` (below final `TOTAL`, unless a handwritten `TIP` / `TOTAL` block follows a merchant credit-card slip).

### 4.4 Stage 4: Semantic Structuring (Tier 1 `FoundationModels` & Tier 2 FSM)

#### Tier 1: Constrained Guided Generation with `FoundationModels`

1. **Availability Gate:**
   ```swift
   import FoundationModels

   enum SemanticEngineMode {
       case onDeviceLLM
       case deterministicFallback(reason: String)
   }

   func selectEngineMode() -> SemanticEngineMode {
       #if canImport(FoundationModels)
       if #available(iOS 26.0, *) {
           switch SystemLanguageModel.default.availability {
           case .available:
               return .onDeviceLLM
           case .unavailable(.deviceNotEligible):
               return .deterministicFallback(reason: "device_not_eligible")
           case .unavailable(.appleIntelligenceNotEnabled):
               return .deterministicFallback(reason: "ai_disabled")
           case .unavailable(.modelNotReady):
               return .deterministicFallback(reason: "model_not_ready")
           case .unavailable(let other):
               return .deterministicFallback(reason: "unavailable_\(other)")
           }
       }
       #endif
       return .deterministicFallback(reason: "os_below_26")
   }
   ```

2. **Token-Frugal `@Generable` Schema (Respecting the 4,096-Token Limit):**
   Per Apple TN3193, `@Generable` type definitions, `@Guide` descriptions, `Instructions`, input prompt, and output tokens **all share the 4,096-token session window**. Keep descriptions concise and reference `lineId` integers rather than repeating raw OCR strings:

   ```swift
   @available(iOS 26.0, *)
   @Generable
   enum ClassifiedKind: String {
       case item            // Purchasable line item
       case modifier        // Add-on/option belonging to previous item
       case itemDiscount    // Coupon/markdown tied to a specific item
       case orderDiscount   // Receipt-wide discount/promo
       case subtotal        // Pre-tax subtotal
       case tax             // Sales, meals, VAT, or alcohol tax
       case tip             // Gratuity / tip actually charged
       case fee             // Service charge, delivery, bag, or mandate fee
       case total           // Final receipt total
       case ignore          // Tender, card info, tip suggestions, loyalty blurbs, headers
   }

   @available(iOS 26.0, *)
   @Generable
   struct ParsedEntry {
       @Guide(description: "1-based line numbers from input that form this entry")
       var lineNumbers: [Int]

       var kind: ClassifiedKind

       @Guide(description: "Clean human-readable item or charge name, expanding obvious POS abbreviations")
       var cleanName: String

       @Guide(description: "Integer quantity if explicitly stated, default 1")
       var quantity: Int

       @Guide(description: "Signed integer cents for this entry; negative for discounts")
       var amountCents: Int

       @Guide(description: "If modifier or itemDiscount, first lineNumber of parent item; else nil")
       var parentLineNumber: Int?
   }

   @available(iOS 26.0, *)
   @Generable
   struct ReceiptHeaderAndSummary {
       var merchantName: String?
       @Guide(description: "ISO-8601 YYYY-MM-DD if present")
       var receiptDate: String?
       var entries: [ParsedEntry]
   }
   ```

3. **Compact Prompt Serialization & Sliding-Window Chunking (Solving FM-4):**
   - Each pre-parsed scanline serializes to one compact line (~10–14 tokens):
     ```text
     [1|H] TRADER JOE'S #114
     [2|B] 2 @ 3.49
     [3|B|698c|F] ORG HASS AVOCADOS 6.98 F
     [4|B|-100c] MFR COUPON -1.00
     ...
     [28|S|4250c] SUBTOTAL 42.50
     [29|S|340c] TAX 8.0% 3.40
     [30|S|4590c] TOTAL 45.90
     [31|F|TRAP] SUGGESTED TIP 18%=7.65 20%=8.50
     ```
   - **Short/Medium Receipts ($\le 35$ lines):** Single `LanguageModelSession` (~600 input tokens + ~400 schema/instruction tokens + ~900 output tokens $\approx 1,900 \ll 4,096$).
   - **Long Receipts ($> 35$ lines):**
     - **Session A (Header + Summary + Footer):** Classifies merchant, date, and all summary/footer charges (`subtotal`, `tax`, `tip`, `fee`, `orderDiscount`, `total`).
     - **Sessions B1..Bk (Body Chunks):** Slices `BODY` lines into **25-line windows** with a 2-line read-only context prefix from the prior chunk (so split `2 @ 3.49` + `ITEM 6.98` across a boundary never orphans). Each chunk runs in a **fresh `LanguageModelSession`** so KV-cache tokens reset cleanly.
   - Catch `LanguageModelSession.GenerationError.exceededContextWindowSize` (and any refusal/guardrail error) per chunk and seamlessly fall back to Tier 2 for that chunk.

4. **Source-Line Grounding Validator (Solving FM-5):**
   - Every `ParsedEntry` returned by the LLM is checked against the deterministic Stage 3 line table:
     - `lineNumbers` must exist and each `BODY` priced line must be accounted for at most once.
     - If `entry.amountCents` differs from the Vision-extracted `amountCents` on `entry.lineNumbers`, **override** `entry.amountCents` with Vision's integer cents (unless `lineNumbers` spans a multi-line `qty @ unitPrice` expression whose product equals `entry.amountCents`) and mark `confidence = .needsReview`.
     - If the LLM omitted any priced `BODY` line that was neither classified as `.ignore` nor `.subtotal`/`.tax`/`.tip`/`.total`, re-insert it from Stage 3 as a `.needsReview` item so no purchase silently disappears!

#### Tier 2: Deterministic Heuristic FSM Parser (Zero-LLM Fallback)

When `SystemLanguageModel` is unavailable:
1. **Merchant & Date:** `NSDataDetector` extracts dates/addresses in `HEADER`; top-most large-bounding-box non-address line in `HEADER` becomes `merchantName`.
2. **Summary Keyword Lattice:** Regex/fuzzy-Levenshtein ($d \le 1$) match in `SUMMARY`/`FOOTER` against ranked keyword dictionary (`SUBTOTAL`, `SUB TTL`, `SALES TAX`, `HST`, `GST`, `VAT`, `TIP`, `GRATUITY`, `SERVICE CHARGE`, `SURCHARGE`, `DISCOUNT`, `PROMO`, `TOTAL`, `AMOUNT DUE`, `GRAND TOTAL`), ignoring `TRAP`-flagged lines (`CHANGE`, `TENDERED`, `SAVINGS`, tip grids).
3. **Body Line State Machine:**
   - Lines in `BODY` with a positive right-column price $\rightarrow$ `.item` (attaching an immediately preceding `qty @ unitPrice` unpriced line if `qty * unit == price`).
   - Lines in `BODY` with a negative price $\rightarrow$ `.itemDiscount` attached to the preceding `.item` (or `.orderDiscount` if unattached).
   - Indented unpriced lines below an item (`xMin` shifted right by $\ge 4\%$ of receipt width) $\rightarrow$ appended to parent item's notes/subtitle.

### 4.5 Stage 5: Financial Reconciliation Solver & Auto-Repair

All amounts enter Stage 5 as signed `Int64` cents. Define:
$$\Delta_{\text{sub}} = \left(\sum_{i \in \text{Items}} c_i + \sum_{m \in \text{AdditiveMods}} c_m + \sum_{d \in \text{ItemDisc}} c_d\right) - C_{\text{subtotal}}$$
$$\Delta_{\text{tot}} = \left(\text{EffectiveSubtotal} + C_{\text{orderDisc}} + \sum C_{\text{tax}} + \sum C_{\text{fee}} + C_{\text{tip}}\right) - C_{\text{total}}$$
*(where discounts carry negative cent values $c_d < 0, C_{\text{orderDisc}} < 0$, and $\text{EffectiveSubtotal}$ uses the sum of items when no explicit `SUBTOTAL` line was printed).*

#### Four Deterministic Self-Healing Passes (Executed Only When $\Delta_{\text{sub}} \neq 0$ or $\Delta_{\text{tot}} \neq 0$)

| Pass | Condition Detected | Automated Repair |
|---|---|---|
| **1. Subtotal Double-Count** | No `SUBTOTAL` was tagged, or $\Delta_{\text{sub}} == C_{\text{subtotal}}$, and the last `.item` equals the sum of all prior items. | Reclassify that final `.item` as `.subtotal`. |
| **2. Tip-Grid / Tender Leak** | $\Delta_{\text{tot}} > 0$ and a subset of lines near `FOOTER` / `TRAP` zone sums to $\Delta_{\text{tot}}$ (e.g., an 18% suggested tip or `CASH $50.00` leaked into items/fees). | Demote matching line(s) to `.ignore` and annotate audit trace. |
| **3. Inclusive-Modifier Disambiguation** | POS printed an entree at `$16.00` **already including** an indented `+ Add Bacon $2.00`, causing $\Delta_{\text{sub}} > 0$ equal to the sum of candidate indented modifier lines. | Mark matching modifier(s) as `isPriceIncludedInParent = true` ($0\text{¢}$ additive cost, preserved in parent item label `"Burger (+ Add Bacon)"`). |
| **4. Vision Top-3 OCR Digit Repair** | Exactly one low-confidence price token ($\text{conf} < 0.82$) has an alternate candidate in Vision's `topCandidates(3)` (e.g., `$18.99` vs `$13.99`, diff `500¢`) that reduces $|\Delta_{\text{sub}}|$ or $|\Delta_{\text{tot}}|$ to `0¢`. | Substitute the reconciling candidate **and** flag that row `.needsReview` so the user sees the inline crop confirmation. |

#### Confidence State Assignment
- **`.verified` (Green):** $\Delta_{\text{tot}} == 0$, ($\Delta_{\text{sub}} == 0$ or no subtotal printed), no self-healing digit substitution used, all active price tokens have Vision confidence $\ge 0.85$.
- **`.needsReview` (Amber — Targeted Row Highlights):** Reconciled via Pass 3/4, or $\ge 1$ active price has Vision confidence $< 0.85$, or a handwritten/blank tip region was detected. Only the specific suspect row(s) are highlighted.
- **`.unreconciled(deltaCents: Int64)` (Red/Amber Banner):** $\Delta_{\text{tot}} \neq 0$ after all passes (e.g., cropped photo missing an item, torn paper, or tax-inclusive pricing mismatch). Shows exact discrepancy (`"Items + charges are $2.50 less than scanned total $48.00"`) with one-tap actions: **Add Missing Item ($2.50)** or **Use Sum of Items as Total**.

---

## 5. Canonical Data Contract & Handoff to `REC-06` Allocation

### 5.1 Extraction Output Schema (`Int64` Minor Units)

```swift
public struct BoundingRegion: Codable, Sendable {
    public let pageIndex: Int
    /// Normalized [0, 1] coordinates in top-left origin of the de-warped page image
    public let x: Double
    public let y: Double
    public let width: Double
    public let height: Double
}

public enum ReviewConfidence: String, Codable, Sendable {
    case verified
    case needsReview
    case manualEdit
}

public struct ExtractedLineItem: Identifiable, Codable, Sendable {
    public let id: UUID
    public var title: String
    public var quantity: Int                  // Metadata for display (e.g., "2x Tacos"); split unit is the line item unless split-by-qty is chosen
    public var amountCents: Int64             // Net line item price in integer cents (>= 0)
    public var taxFlag: String?               // Optional retail tax code ("T", "F", "N")
    public var confidence: ReviewConfidence
    public var cropRegion: BoundingRegion?    // Ephemeral local-only pointer for Extraction Review UI
}

public enum AdjustmentKind: String, Codable, Sendable {
    case tax
    case tip
    case fee
    case discount                             // Stored as negative amountCents
}

public struct ExtractedAdjustment: Identifiable, Codable, Sendable {
    public let id: UUID
    public var kind: AdjustmentKind
    public var label: String                  // e.g., "Sales Tax", "Auto Gratuity 18%", "Promo"
    public var amountCents: Int64             // Signed cents (negative for discount)
    public var confidence: ReviewConfidence
    public var cropRegion: BoundingRegion?
}

public struct ExtractedReceiptDraft: Codable, Sendable {
    public var merchantName: String?
    public var transactionDateISO: String?
    public var currencyCode: String           // Default "USD"
    public var items: [ExtractedLineItem]
    public var adjustments: [ExtractedAdjustment]
    public var scannedSubtotalCents: Int64?
    public var scannedTotalCents: Int64?
    public var computedTotalCents: Int64      // sum(items) + sum(adjustments)
    public var reconciliationDeltaCents: Int64 // computedTotalCents - (scannedTotalCents ?? computedTotalCents)
    public var extractionTierUsed: Int        // 1 = Vision+LLM, 2 = Vision+FSM, 3 = Manual
}
```

### 5.2 Deterministic Cent-Exact Proportional Allocation (`REC-06` & `AT-10`)

Once the user confirms extraction and assigns participants (with unassigned items routed to provisional pools per `ALLOC-01..03`), shared adjustments (`tax`, `tip`, `fee`, `discount`) must allocate proportionally to each participant's pre-adjustment item subtotal $s_p$ (in cents) while summing **exactly** to the receipt total:

1. **Item-Level Fractional Cent Split (`ALLOC-01..03`):**
   - When an item of $C$ cents is split equally among $k$ participants (explicit or provisional), each receives $\lfloor C / k \rfloor$ cents, and the remainder $r = C \bmod k$ single-cent units (`1¢` each) are distributed using a **deterministic hash/order tie-breaker**: sort assignees by `SHA256(receiptId + ":" + itemId + ":" + participantId)` so no person (e.g., alphabetically first "Alice") systematically absorbs every odd penny across items!
2. **Proportional Shared Charge Allocation (`REC-06` — Largest Remainder Method):**
   - Let $S = \sum_{p} s_p$ be the sum of allocated item subtotals across participants, and $A = \sum \text{adjustmentsCents}$ be the net shared adjustments (or computed per adjustment bucket).
   - If $S > 0$:
     - Exact quota for participant $p$: $q_p = \frac{A \cdot s_p}{S}$
     - Base integer allocation (toward $-\infty$): $b_p = \lfloor q_p \rfloor$, remainder $f_p = q_p - b_p \in [0, 1)$
     - Leftover cents $R = A - \sum_p b_p$ (guaranteed $0 \le R < N_{\text{participants}}$)
     - Award `+1¢` to the $R$ participants with the largest fractional remainders $f_p$, breaking exact ties deterministically via `SHA256(receiptId + ":adj:" + participantId)`.
   - **Edge Case Fallback ($S \le 0$, e.g., 100% comped items with a service fee/tip):** Split $A$ equally across all receipt participants using the same deterministic remainder tie-breaker.
   - **Invariant Guarantee:** $\sum_p (s_p + a_p) \equiv \sum_{\text{items}} c_i + A \equiv \text{ReceiptTotalCents}$.

---

## 6. UX Engineering: Making Human Verification Effortless (`REC-01`)

Even a 98%-accurate OCR system encounters smudged ink, torn corners, or handwritten tips. Reliability as experienced by the user comes from making the remaining 2% **obvious and fixable in one tap**:

1. **Inline Crop-Strip Verification (No Pinch-Zoom Hunting):**
   - Tapping any item or adjustment row—or automatically expanding any `.needsReview` row—renders a high-contrast horizontal slice cropped directly from `cropRegion` (padded by `15%` vertically, full width horizontally) right above the numeric keypad.
   - Users immediately compare the printed thermal line (`"CHKN TIKKA MSL   17.50"`) with the parsed row (`"Chicken Tikka Masala" | $17.50`) in `< 1 second`.
2. **Progressive Stage Feedback:**
   - Display real stages during the `1–2.5 s` pipeline:
     1. *Enhancing scan…* (Stage 1)
     2. *Reading lines & prices…* (Stages 2–3 — items appear immediately with raw names!)
     3. *Cleaning names & verifying math…* (Stages 4–5 — names polish in-place and reconciliation badge locks green).
   - Showing Stage 3's raw items after `~450 ms` while Stage 4's LLM cleans labels makes the scanner feel near-instant.
3. **One-Tap Quantity Unrolling:**
   - If a row has `quantity > 1` (e.g., `"3x Draft Beer — $24.00"`) and three people didn't split all three equally (Alice had 2, Bob had 1), offer a one-tap **"Split into 3 × $8.00 items"** action on the row during Extraction Review or Item Assignment—avoiding premature complexity while handling real bar tabs cleanly.
4. **Handwritten Restaurant Tip Helper:**
   - When `SUMMARY` shows a credit-card slip (`Tip: ______ / Total: ______`) or an unreconciled handwritten total, surface a compact `[No Tip] [18%] [20%] [Custom $]` bar on Extraction Review that recalculates `computedTotalCents` live.

---

## 7. Packaging, App Architecture & Cross-Platform Strategy

Because Cash Balancer 2.0 has not yet finalized its client UI framework (SwiftUI native vs. modern Expo / React Native), `ReceiptScannerKit` should be built with a **strict native module boundary**:

| Client Stack Choice | Integration Pattern | Impact on Scanner Code |
|---|---|---|
| **Option A: Native SwiftUI App + App Clip** | Import `ReceiptScannerKit` Swift Package directly into main app target (App Clip target does **not** even need `ReceiptScannerKit`, since guests only claim/review saved receipts!). | Zero bridging overhead; direct SwiftUI `VNDocumentCameraViewController` wrapper + crop views. |
| **Option B: Expo / React Native (New Architecture)** | Wrap `ReceiptScannerKit` in a thin local **Expo Module** (`modules/receipt-scanner/ios/ReceiptScannerModule.swift`) returning `ExtractedReceiptDraft` JSON + file URIs for pre-sliced row crop JPEGs. | **100% identical Swift extraction, `@Generable` LLM, and solver code.** UI renders crop URIs via standard `<Image>`. |

### Android Parity Blueprint (If Native Android Scanning Is Scoped Later)
*(Note: Guest participation on Android is already covered by the proposed responsive web fallback, which needs no scanner. If full receipt *creation* on Android is added later:)*
- **Stage 1 (Capture):** Google **ML Kit Document Scanner API** (Play-services-hosted de-warp, shadow removal, multi-page scan; `0 MB` app size impact).
- **Stage 2 (OCR):** **ML Kit Text Recognition v2** (on-device bounding boxes, lines, elements, confidence).
- **Stage 4 (Tier 1 LLM):** **Google AICore / ML Kit GenAI (`Gemini Nano`)** on supported Pixel/flagship devices, falling back to the **exact same Stage 3 + Tier 2 FSM + Stage 5 Reconciliation Solver** (shared in TypeScript/Kotlin/Rust).

---

## 8. Verification Harness & 2-Week Technical Spike Plan

Because Apple's on-device `SystemLanguageModel` weights are updated by the OS across iOS releases (e.g., iOS 26 $\rightarrow$ iOS 27), prompt and parser regressions **must** be tested deterministically like compiler passes.

### 8.1 Golden Receipt Corpus (Offline Test Suite)
Assemble **80 anonymized real-world photos** (never committed with real PII/card numbers) spanning 8 mandatory archetypes (10 each):
1. **Standard Grocery** (Trader Joe's / Whole Foods: 15–35 items, `qty @ price`, `lb @ price`, tax flags `F`/`T`, coupons).
2. **Warehouse Multi-Page** (Costco: 40–60 items across 2–3 overlapping photos, instant-rebate negative lines).
3. **Full-Service Restaurant** (itemized check + separate credit-card slip with handwritten tip & total).
4. **Fast-Casual / Coffee with Modifiers** (Toast / Square / Clover POS with `$0.00` and `+$1.50` indented modifiers + suggested-tip footer grid).
5. **Bar Tab / Multi-Quantity** (`4 Guinness $32.00`, auto-gratuity `18%`, liquor tax + sales tax).
6. **Degraded Physical Condition** (crumpled in pocket, $5^\circ$ curl, shadow across right price column, faded thermal paper).
7. **Digital Screenshots** (UberEats, DoorDash, Instacart tall scroll captures with service fees, delivery fees, regulatory fees, promos).
8. **Edge Cases** (100% discount / gift card tender reducing `AMOUNT DUE` to `$0.00` while real expense total was `$45.00`—critical trap!).

### 8.2 Automated CI & Device Matrix Gates
- **Unit Tests (macOS / iOS Simulator):** Stages 3, Tier 2 FSM, Stage 5 Reconciliation Solver, and `REC-06` Largest Remainder allocator run in `< 1 second` in `swift test` against cached Vision JSON fixtures (`100%` deterministic cent-sum invariant via fuzz/property testing).
- **On-Device Benchmark Runner (Physical Device Harness):** Runs Stages 1–5 across all 80 golden images on two physical targets:
  1. **Tier 1 Target:** Apple Intelligence-enabled iPhone (iOS 26 / iOS 27) verifying latency P95 $< 2.8\text{ s}$, zero context-window crashes, and F1 improvement over Tier 2.
  2. **Tier 2 Target:** Apple Intelligence toggled **OFF** (or iPhone 13/14) verifying seamless fallback and SLO compliance.

### 8.3 Recommended Pre-Implementation Spike (Before Locking Architecture)
1. **Day 1–3:** Build standalone `ReceiptScannerKit` Swift prototype implementing Stages 1–3 + Tier 2 FSM + Stage 5 Solver on 20 golden receipts.
2. **Day 4–6:** Layer Stage 4 `FoundationModels` (`@Generable` + 25-line chunker + grounding validator); measure Tier 1 vs. Tier 2 Zero-Edit Reconciliation Rate, token counts, and thermal/latency profile.
3. **Day 7–8:** Prototype the Crop-Anchored Extraction Review screen and time 5 human testers fixing deliberately degraded receipts.
4. **Day 9–10:** Lock open product hooks below based on empirical error modes.

---

## 9. Open Decisions Specific to Receipt Scanning

These targeted decisions tie directly back to the PRD's open tracker and should be resolved right after the spike:

1. **Unreconciled Save Policy (`REC-05` + `AT-09`):** Since `REC-05` lets creators save incomplete receipts without a blocking confirmation step, if a creator saves while `computedTotalCents != scannedTotalCents` (say, a `$2.00` discrepancy they didn't fix), should the saved receipt's authoritative total be **`computedTotalCents` (sum of saved items + adjustments)**, or should we auto-append an explicit **`"Unreconciled Difference ($2.00)"`** unassigned item so the card charge matches? *(Recommendation: default authoritative total to sum of items + adjustments, or offer a one-tap `"Add $2.00 adjustment item"` banner—never let item shares + adjustments silently disagree with the receipt total.)*
2. **Gift Card / Split Tender vs. Expense Total:** If a `$60.00` dinner was paid with a `$20.00` promo gift card + `$40.00` Visa (`AMOUNT DUE: $40.00`), tender lines must be classified `.ignore` so the split expense remains `$60.00` (unless it was a store-wide promo discount). Confirm this accounting convention.
3. **Multi-Quantity Line Default:** Keep `"3x Tacos $15.00"` as a single `$15.00` line item by default with an optional **"Unroll into 3 × $5.00 items"** tap (recommended for v1 simplicity), or auto-unroll all `quantity > 1` items during extraction?
4. **Ephemeral vs. Optional Persisted Receipt Image:** Confirm v1 default is **ephemeral local-only image** (deleted once extraction review completes, preserving Firebase free-tier Storage quota and privacy), with persisted photo sharing deferred out of v1.
