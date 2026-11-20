# BACKLOG — LabBench (the icebox)

> Rule: **nothing in this file gets coded until v1.0 is live on the Play Store.** Never delete ideas; just move them.
> The full original idea dump is in `BRAINSTORM.md`.

---

## V1.1 — Sequence toolkit (most likely next update)

- [ ] Paste / FASTA input → reverse complement, GC %, length, molecular weight of the DNA
- [ ] 6-frame translation (Standard code first; Bacterial and Vertebrate Mito tables later)
- [ ] Simple ORF finder (longest ORF per frame)
- [ ] Primer Tm — **SantaLucia 1998 nearest-neighbour**, with salt correction. Golden data: Biopython `Bio.SeqUtils.MeltingTemp.Tm_NN` + Primer3. *Note: results depend on the parameter table and salt-correction method, so state which ones tests use.*
- [ ] Basic self-dimer / 3'-end GC clamp check
- [ ] IUPAC degenerate base expansion

## V1.2 — More bench calculators

- [ ] Serial dilution & standard curve planner (transfer volumes, dead volume)
- [ ] Centrifuge RPM ↔ RCF with saved rotor radii (`RCF = 1.118e-5 × r[cm] × RPM²`)
- [ ] Cell seeding / hemocytometer / split-ratio math; OD600 growth estimate
- [ ] Buffer solver (Henderson–Hasselbalch) **with temperature-dependent pKa** (Tris ≈ −0.028 pKa/°C)
- [ ] Hydrate / anhydrous MW helper
- [ ] Molar insert:vector ratio for ligation (from ng/µL + lengths)

## V1.x — Bench execution depth

- [ ] **DAG timers** (parallel tracks + dependencies, "alert 10 min before X ends")
- [ ] Executable protocols: templates that link calculator outputs + timers, with step check-off
- [ ] Run log / mini-ELN (actual durations, lot numbers, deviations) → CSV / Markdown export
- [ ] 96/384-well plate & cryo-box maps with row/column highlighting
- [ ] Glove-friendly controls:
  - Volume keys to advance or snooze — ⚠️ **only works while the app is in the foreground** (background capture would need an Accessibility Service, which Play restricts heavily)
  - Text-to-speech callouts (offline TTS)
  - Proximity "wave" gesture (foreground only)

## V2 — Advanced molecular tools

- [ ] In-silico restriction digest + virtual gel (enzyme table: check the data licence of the source)
- [ ] CRISPR PAM scanner (SpCas9 NGG, Cas12a TTTV) + GC / poly-T filters
- [ ] Codon usage / CAI for E. coli, yeast, human
- [ ] Protein profiler: MW, pI, ε280, GRAVY, instability index. *Note: pI depends on the pKa set (EMBOSS vs. ExPASy/Bjellqvist), so pick one and document it.*
- [ ] Needleman–Wunsch / Smith–Waterman (BLOSUM62, PAM250) for Sanger read vs. reference
- [ ] File inspection via the Share intent: FASTQ Phred summary, VCF, AB1 header, PDB metadata
- [ ] Batch pipelines over multi-FASTA with WorkManager

## Monetisation (after real users exist)

- [ ] Google Play Billing: one-time **Pro unlock (€3–€5)** — custom protocols, batch pipelines, ELN export, plate maps, custom rotor/reagent libraries
- [ ] Core calculators, single-sequence tools and basic timers stay **free forever**

---

## 🅱️ Separate project candidate — Literature digest ("Option B")

Deliberately **removed from this app's scope**. It needs a backend, LLM costs, API terms compliance, and hallucination safeguards, and it dilutes the "offline bench tool" identity. If it's revisited, it becomes its own repo/app.

- PubMed (E-utilities) + bioRxiv/medRxiv + Europe PMC aggregator with preprint → journal de-duplication
- Watchlists: MeSH, gene symbols, organisms, ORCIDs, methods
- Retraction / expression-of-concern monitoring
- Schema-locked extractive summaries (Claim / Model / Assay / Result / Limitations) with sentence backlinks
- FSRS / SM-2 spaced-repetition flashcards; offline commute queue + TTS
- Europe PMC annotations → UniProt / ENA / GEO hopping
- Shared-fetch FastAPI cache (distil once per topic cluster, not per user)
- Optional monthly tier for server-cost features

### Cross-mode ideas (only if both apps exist)

- Paper-to-bench parameter extraction (Methods → master mix / Tm / timers)
- "Incubation-window" study cards sized to the running timer
- Gene / accession → sequence handoff into the sequence toolkit
- Citations attached to protocol templates
