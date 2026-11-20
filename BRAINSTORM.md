## 1. Wet-Lab Calculation, Protocol & Bench-Execution Mechanics

**Stoichiometry, Solutions & Dynamic Scaling Engines**

* **Bidirectional Solution & Dilution Solver:** Move beyond one-way molarity and dilution calculators by letting users lock any subset of variables—mass, molarity, volume, molecular weight, purity %, hydration state, or stock dilution ($C_1V_1 = C_2V_2$)—to solve the unknown dynamically across normalized units (fmol to M, nL to L, % w/v, % v/v, and X-fold stocks).

* **Master Mix & Pipetting-Floor Engine:** Compute multi-reagent mixes (PCR, qPCR, Gibson Assembly, ligation, restriction digests) for $N$ reactions plus configurable pipetting overage (+10% or +$k$ reactions), automatically flagging sub-pipettable volumes (such as < 0.5 µL) and proposing an intermediate pre-dilution step.
* **Temperature-Compensated Buffer Solver:** Build Henderson-Hasselbalch recipes for common biological buffers (Tris, PBS, HEPES, MES, TAE/TBE) that adjust conjugate acid/base ratios for target pH, ionic strength, and temperature-dependent pKa shifts (critical for Tris prepared at room temperature and used at 4 °C or 37 °C).

* **Serial Dilution & Standard Curve Planner:** Generate multi-step dilution trees (1:2, 1:10, or custom geometric ratios) that calculate exact transfer volume, diluent volume, residual dead volume per tube/well, and cumulative concentration error bounds.

* **Centrifuge, Cell-Culture & Growth Converters:** Pair bidirectional RPM ↔ RCF ($g$-force) conversion using user-saved rotor-radius profiles with hemocytometer/cell-counter seeding math (target cells/well, split ratios, doubling-time forecasts) and bacterial OD600 growth-phase estimators.

**Temporal, Hands-Free & Lab-Floor Execution**

* **DAG-Based Synchronized Timers:** Model lab workflows as directed timelines with parallel tracks and sequential dependencies rather than isolated countdowns—for example, running a gel electrophoresis timer while firing a staggered "prepare blocking buffer" alert 10 minutes before transfer ends, backed by Android exact alarms and foreground services so OS battery optimization never drops an incubation alert.

* **Glove-Safe & Zero-Touch Controls:** Support hardware-key triggers (volume rockers to advance protocol steps, snooze timers, or increment a cell/colony tally counter), proximity-sensor wave gestures, and offline text-to-speech callouts so users wearing contaminated gloves never have to touch the glass.
* **Executable Protocol State Machine:** Bind custom protocol templates to live calculator outputs and timers so every checked step logs actual incubation duration, reagent lot numbers, and parameter deviations into a timestamped local run log (lightweight electronic lab notebook exportable to CSV or Markdown).

* **Virtual Plate & Cryo-Box Indexing:** Track 96/384-well plates and freezer box coordinates locally, mapping sample IDs, dilutions, and technical replicates to grid positions so users can step through row/column highlights during multichannel pipetting.

---

## 2. Offline Sequence, Molecular & Local Compute Mechanics

**Deterministic Nucleic Acid & Cloning Engines**

* **Multi-Format Sequence Parser & Transforms:** Process raw pasted strings, FASTA, FASTQ, and GenBank snippets locally for instant reverse complement, sliding-window GC% and GC-skew, 6-frame DNA→RNA→protein translation across selectable genetic code tables (Standard, Bacterial/Plastid, Vertebrate Mitochondrial), ORF detection, and degenerate IUPAC base expansion.

* **Nearest-Neighbor Primer & Oligo Thermodynamics:** Upgrade basic primer $T_m$ math to SantaLucia nearest-neighbor thermodynamics corrected for Na⁺, Mg²⁺, dNTP, and primer concentrations, paired with fast local checks for self-dimers, hetero-dimers, hairpin loops, and 3'-end GC clamp stability.

* **In-Silico Restriction Digest & Assembly Planner:** Ship an offline restriction-enzyme table (recognition motifs, overhang types, methylation sensitivity, heat-inactivation rules) to predict exact fragment sizes, simulate agarose gel banding against standard DNA ladders, and compute molar insert-to-vector ratios directly from ng/µL Nanodrop measurements.
* **CRISPR & Codon-Usage Utilities:** Scan pasted sequences locally for PAM motifs (e.g., SpCas9 NGG, Cas12a TTTV) with basic GC-window and poly-T terminator filters, plus organism-specific codon frequency tables (*E. coli*, yeast, human) to compute Codon Adaptation Index (CAI) and flag rare-codon translational bottlenecks.

**Protein Analysis & Lightweight Local Bio-Algorithms**

* **Physicochemical Protein Profiler:** Calculate molecular weight (kDa), theoretical isoelectric point (pI), molar extinction coefficient at A280 (reduced vs. oxidized cysteines for direct Nanodrop concentration math), net charge at user-specified pH, GRAVY hydropathy, and instability index completely offline.
* **Local Pairwise Alignment Engine:** Run native Kotlin Needleman-Wunsch (global) and Smith-Waterman (local) alignments with standard scoring matrices (BLOSUM62, PAM250, DNA match/mismatch) to sanity-check Sanger sequencing reads against a plasmid reference or compare short homologs with zero internet access.
* **On-Device Bio-File Inspection:** Register Android Share/Open intents to inspect lightweight `.fastq` Phred quality distributions, `.vcf` variant records, `.ab1` Sanger trace headers, or `.pdb`/`.cif` metadata summaries directly on the phone.
* **Chained Batch Pipelines:** Let power users run deterministic multi-step pipelines over multi-FASTA files via background `WorkManager` threads (e.g., trim adapters → extract longest ORF → compute MW/pI → export to CSV).

---

## 3. Research Digest, Literature Mining & Active-Recall Mechanics

**Multi-Source Ingestion & Smart Triage**

* **Deduplicated Multi-API Aggregator:** Pull papers from PubMed (NCBI E-utilities), bioRxiv/medRxiv (handling both legacy `10.1101` and newer openRxiv `10.64898` DOI prefixes), and Europe PMC, automatically linking preprint versions to their eventual peer-reviewed journal DOIs so feeds never duplicate the same study.

* **Granular Watchlist & Signal Triggers:** Filter beyond broad topic tags by MeSH headings, specific gene symbols, model organisms, author ORCIDs, and "method watchlists" (e.g., alerting whenever a new spatial transcriptomics assay or basecaller benchmark lands).

* **Integrity & Lifecycle Monitoring:** Cross-check saved or digested papers against retraction notices, expression-of-concern flags, and citation-velocity spikes so users catch invalidated methods or breakout protocols early.

**Structured Distillation & Retention Mechanics**

* **Schema-Locked Extractive Summaries:** Instead of loose prose summaries, distill abstracts (and Europe PMC open-access full-text XML) into fixed scientific fields—**Core Claim**, **Model/Dataset**, **Primary Assay or Algorithm**, **Quantitative Result**, and **Stated Limitations**—with direct sentence-level backlinks to curb hallucination.

* **Spaced-Repetition Flashcard Engine (FSRS / SM-2):** Convert digested findings, pathway interactions, assay principles, and statistical caveats into active-recall flashcards scheduled by an offline spaced-repetition engine tuned for short commute sessions.

* **Pre-Cached Commute & Audio Queue:** Prefetch daily topic digests over Wi-Fi into local storage alongside offline TTS playback queues so students can review literature hands-free on transit or during repetitive benchwork.
* **Annotation & Database Hopping:** Use Europe PMC's text-mined Annotations and Database Links APIs so tapping a gene, chemical, species, or accession ID inside a digest resolves its UniProt, ENA, or GEO metadata and surfaces related papers immediately.

---

## 4. Cross-Mode Synergy (A ↔ B), Architecture & Product Mechanics

Because wet-lab benchwork, local sequence sanity checks, and literature reading happen in the same weekly loop, Option A and Option B can feed directly into each other rather than living as two disconnected tabs:

| Cross-Mode Mechanism | Direction | How It Connects Option A and Option B |
| --- | --- | --- |
| **Paper-to-Bench Parameter Extraction** | B → A | Parses primers, buffer molarities, or thermocycler step times from an open-access Methods section and pre-fills Option A's $T_m$ checker, Master Mix calculator, or DAG timer in one tap. |
| **Incubation-Window Study Pairing** | A → B | Starting a 10–30 minute spin, gel run, or incubation timer in Option A surfaces a matching Option B flashcard deck or 2-minute paper digest sized to the exact countdown window. |
| **Entity-to-Sequence Handoff** | B → A | Tapping a gene symbol, UniProt/RefSeq ID, or pasted oligo inside a digest fetches its sequence (when online) and drops it straight into Option A's offline ORF, digest, or protein profiler. |
| **Protocol-Linked Literature Vault** | A ↔ B | Attaches saved paper digests directly to custom Protocol Templates or Run Logs so researchers retain the exact citation justifying a reagent ratio, temperature, or bioinformatics cutoff. |
| **Interactive Concept Backlinks** | B → A | Tapping technical terms inside a digest (e.g., primer-dimer artifacts, Tris temperature drift, codon bias) jumps directly to the corresponding Option A calculator or simulator preloaded with an example. |

**Offline-First Architecture, Verification & Cost Mechanics**

* **Local-First Room/SQLite + Delta Sync:** Store 100% of Option A's chemical/enzyme/codon reference tables, protocol logs, and Option B's prefetched digests and spaced-repetition queues in local SQLite/Room so basement labs with zero reception never block execution, syncing deltas silently via `WorkManager` once connectivity returns.

* **Shared-Fetch FastAPI Caching Layer:** Avoid burning LLM tokens per user by having the Python/FastAPI backend ingest and distill trending PubMed/bioRxiv topic clusters *once* on a cron schedule, caching structured JSON digests for all subscribers and reserving on-demand AI calls strictly for custom user-submitted DOIs or PDFs.

* **Golden-Dataset Scientific Testing:** Isolate every stoichiometry formula, thermodynamic equation, and sequence transform inside a pure, UI-free domain engine backed by comprehensive unit tests (`JUnit` / `pytest`) validated against Biopython, Primer3, and textbook edge cases so calculation bugs are caught at compile time.

* **Dual-Rail Monetization & Play Store Launch Loop:** Keep core offline calculators, single-sequence tools, basic timers, and standard topic feeds free to maximize organic student installs. Pair a **one-time Pro unlock (€3–€5)** for zero-server-cost power mechanics (custom protocol templates, batch sequence pipelines, CSV/Markdown ELN exports, Sanger/FASTQ inspection, custom reagent/rotor libraries) with an optional **low-cost monthly tier** strictly for server-cost features (custom DOI/PDF extraction, private cloud sync, personalized AI digests). Factor in the $25 Google Play fee and the mandatory 12-tester, 14-continuous-day closed test—crucially recruiting ~18–20 active classmates who actually open and test features repeatedly, since Play Console reviews evaluate real tester engagement rather than silent opt-ins.
