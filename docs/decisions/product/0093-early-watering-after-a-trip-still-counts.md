# Product ADR-0093: An early watering after a trip still counts when the plant needed it

**Status**: accepted

**Date**: 2026-12-29

## Context

Product ADR-0065 kept every watering gap that touched a trip out of learning. The reason was that trips make gaps
longer, which would teach YAPT that plants need water less often.

That only holds for late waterings. Being away can delay a watering, but it can't make a plant dry out early. In
practice a plant on a 17-day interval was dry well before its due date after a 4-day trip, and there was no way to
tell the app: the "Soil was already too dry" tick was hidden, "Why now?" wasn't asked and the interval stayed put.

Alternatives considered:

- **Let every early gap learn, without asking.** An early watering can also be the owner topping up before leaving,
  so the answer is needed.
- **Subtract the away days from the gap.** The plant keeps drying out while the owner is away, so this would give a
  wrong interval.
- **Ask on late gaps too ("Soil was still moist").** It would be valid evidence for a longer interval, but it would
  ask about every overdue plant after each trip. Out of scope.

## Decision

A gap that overlaps a trip is kept out of learning **unless** the owner says the plant needed it ("The plant needed
it" in "Why now?", or the "Soil was already too dry" tick) **and** the gap is not longer than the interval. Such a
watering then counts exactly as it would without a trip.

| Gap overlapping a trip | Asked? | Learning |
|---|---|---|
| Early, the plant needed it | yes | shortens, as without a trip |
| Early, just my timing | yes | none |
| On schedule but not late, ticked | tick offered | as without a trip |
| On schedule, not ticked | no | none |
| Late | no | none |
| Also spans dormancy | no | dormancy still wins |

- "Longer than the interval" is the same comparison the reason prompt uses: the plant's effective interval in the
  season of the watering date, with its own seasonal strength. The gates and the learning step share it, so the app
  never asks a question whose answer it then throws away.
- Waterings with no answer stay excluded: sitter visits, bulk logs and the notification's "Watered" action.
- The history bootstrap still drops every gap that overlaps a trip, because it only sees dates, not answers.
- Editing a log that already has this answer, without changing its day, keeps it. The interval may have shortened
  because of that very log, so judging it again could wrongly call the gap late.

## Consequences

- Early waterings around a trip ask "Why now?" again.
- A plant the owner watered early just before leaving can shorten its interval if the owner answers "The plant needed
  it". That is their call.
- Late waterings after a trip still teach nothing, even when the soil was still moist.
- Waterings logged before this change are not re-evaluated.
- No schema, migration or backup change.
