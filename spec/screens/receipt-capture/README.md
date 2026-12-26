# Receipt capture

## Content

- **Camera capture (`01`):** On-device `VisionKit` scanner with automatic edge lock, multi-page indicator, flash toggle, **Photos** import button, and **Manual** entry fallback (`REC-01`, `REC-02`).
- **Processing (`02`):** Progressive 3-stage local feedback (*Enhancing scan → Reading lines & prices → Verifying totals*) with a privacy note confirming images stay on-device and a **Cancel & Enter Manually** escape hatch.

## Actions leading here

- **Scan Receipt** on [Dashboard](../dashboard/README.md) or **+ Add → Scan Receipt** on [Group summary](../group-summary/README.md).

## Where each action leads

- Capturing/importing runs local processing (`02`) and opens [Review Extraction (`01`)](../receipt-flow/README.md).
- **Manual** / **Cancel & Enter Manually** skips OCR and opens manual entry.
